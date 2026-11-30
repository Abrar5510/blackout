import "leaflet/dist/leaflet.css";
import L from "leaflet";
import {
  GoogleAuthProvider, connectAuthEmulator, getAuth, onAuthStateChanged, signInWithEmailAndPassword, signInWithPopup, signOut,
} from "firebase/auth";
import {
  addDoc, collection, connectFirestoreEmulator, doc, getDoc, initializeFirestore, onSnapshot, persistentLocalCache, writeBatch,
} from "firebase/firestore";
import { app, emulator, configReady, conf, mergeGroups, situationBrief, type MergedIncident } from "./ai.ts";
import { cluster } from "./cluster.ts";
import { seed, SEED_CENTER } from "./seed.ts";

// Persistent cache: the map and incidents stay visible if the command post loses its link.
const db = initializeFirestore(app, { localCache: persistentLocalCache() });
const auth = getAuth(app);
if (emulator) {
  connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
  connectFirestoreEmulator(db, "127.0.0.1", 8080);
}

const $ = <T extends HTMLElement = HTMLElement>(id: string) => document.getElementById(id) as T;
const esc = (s: unknown) => String(s ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const setStatus = (s: string) => ($("status").textContent = s);
const errMsg = (e: unknown) => String((e as Error)?.message ?? e).split(" [{")[0].slice(0, 200); // full error stays in the devtools console

interface Report {
  id: string; ownerUid: string; createdAt: number; channel?: string; relayedBy?: string;
  location: { lat: number; lng: number; accuracyM: number };
  people: number; injured: number; critical: number; trapped: number;
  hazards: string[]; needs: string[]; note: string; sos?: string; triageSummary?: string; photoTags?: string[];
  inferenceSources?: Record<string, string>; status?: string; incidentId?: string;
}
interface Incident {
  id: string; reportIds: string[]; title: string; priority: number; priorityReason: string;
  needs: string[]; peopleEstimate: number; centroid: { lat: number; lng: number }; status: string; updatedAt: number;
}

let reports: Report[] = [];
// The phone sends 0,0 with accuracy 9999 m when it had no GPS fix: never plot or cluster those by position.
const hasFix = (r: Report) => r.location.accuracyM < 9999;
let incidents: Incident[] = [];

// ---------- connectivity pill ----------
const net = () => {
  $("net").textContent = navigator.onLine ? "Online" : "Offline";
  $("net").className = `pill ${navigator.onLine ? "online" : "offline"}`;
};
addEventListener("online", net);
addEventListener("offline", net);
net();

// ---------- auth: Google or email/password, then the coordinators/{uid} allow-list ----------
$("google").onclick = () => signInWithPopup(auth, new GoogleAuthProvider()).catch((e) => ($("loginMsg").textContent = e.message));
$("pw").onsubmit = (e) => {
  e.preventDefault();
  signInWithEmailAndPassword(auth, $<HTMLInputElement>("email").value, $<HTMLInputElement>("password").value)
    .catch((err) => ($("loginMsg").textContent = err.message));
};
$("signout").onclick = () => signOut(auth).then(() => location.reload());

let started = false;
onAuthStateChanged(auth, async (user) => {
  $("login").hidden = !!user;
  $("signout").hidden = !user;
  $("who").textContent = user?.email ?? "";
  if (!user || started) return;
  const allowed = await getDoc(doc(db, "coordinators", user.uid)).then((d) => d.exists()).catch(() => false);
  if (!allowed) {
    $("login").hidden = false;
    $("loginMsg").textContent = `Not authorized. Add a document coordinators/${user.uid} in Firestore to grant access.`;
    return;
  }
  started = true;
  $("console").hidden = false;
  start(user.uid);
});

// ---------- map ----------
let map: L.Map;
const reportLayer = L.layerGroup();
const incidentLayer = L.layerGroup();

function color(r: Report) {
  if (r.status === "resolved") return "#777";
  if (r.critical > 0 || r.trapped > 0) return "#ff1744";
  if (r.injured > 0 || r.hazards.length) return "#ff9100";
  return "#ffd600";
}

function render() {
  reportLayer.clearLayers();
  for (const r of reports.filter(hasFix)) {
    L.circleMarker([r.location.lat, r.location.lng], { radius: 7, color: color(r), fillOpacity: 0.8 })
      .bindPopup(
        `<b>${esc(r.sos ?? r.note)}</b><br>${esc(r.note)}<br>` +
          `channel: ${esc(r.channel)}${r.relayedBy ? " (relayed)" : ""} · status: ${esc(r.status ?? "received")}<br>` +
          `AI: ${esc(Object.entries(r.inferenceSources ?? {}).map(([k, v]) => `${k}=${v}`).join(", "))}`,
      )
      .addTo(reportLayer);
  }
  incidentLayer.clearLayers();
  const open = incidents.filter((i) => i.status !== "resolved");
  for (const i of open.filter((i) => i.centroid.lat || i.centroid.lng)) {
    L.circleMarker([i.centroid.lat, i.centroid.lng], { radius: 18, color: "#fff", weight: 2, fillOpacity: 0 })
      .bindTooltip(`P${i.priority} ${i.title}`, { permanent: true, direction: "right" })
      .addTo(incidentLayer);
  }

  const noGps = reports.filter((r) => !hasFix(r)).length;
  $("reportCount").textContent = `(${reports.length}, ${reports.filter((r) => !r.incidentId).length} unmerged` +
    (noGps ? `, ${noGps} without GPS` : "") + ")";
  const sorted = [...incidents].sort((a, b) =>
    Number(a.status === "resolved") - Number(b.status === "resolved") || a.priority - b.priority || b.peopleEstimate - a.peopleEstimate);
  $("incidents").innerHTML = sorted.map((i) => `
    <li class="p${i.priority} ${i.status === "resolved" ? "resolved" : ""}">
      <b>P${i.priority} · ${esc(i.title)}</b>
      <div class="meta">${esc(i.priorityReason)}<br>
        ${i.reportIds.length} reports · ~${i.peopleEstimate} people · needs: ${esc(i.needs.join(", "))} · <b>${esc(i.status)}</b></div>
      <div class="row">
        <button data-id="${esc(i.id)}" data-s="assigned">Assign</button>
        <button data-id="${esc(i.id)}" data-s="resolved">Resolve</button>
      </div>
    </li>`).join("");
}

// Assign / Resolve: status flows back to the survivors' phones through their report docs.
$("incidents").onclick = async (e) => {
  const b = (e.target as HTMLElement).closest("button");
  const inc = incidents.find((i) => i.id === b?.dataset.id);
  if (!b || !inc) return;
  const batch = writeBatch(db);
  batch.update(doc(db, "incidents", inc.id), { status: b.dataset.s, updatedAt: Date.now() });
  for (const id of inc.reportIds) batch.update(doc(db, "reports", id), { status: b.dataset.s });
  await batch.commit().catch((err) => setStatus(`Update failed: ${errMsg(err)}`));
};

// ---------- F9 merge + rank (ONLY_IN_CLOUD) ----------
let merging = false;
async function merge() {
  if (merging) return;
  const open = reports.filter((r) => r.status !== "resolved");
  if (!open.length) return setStatus("No open reports.");
  merging = true;
  $<HTMLButtonElement>("merge").disabled = true;
  try {
    await configReady;
    // Step 1, plain code: group by distance/time so each prompt only sees candidate duplicates.
    const pts = open.map((r) => ({ ...r, lat: r.location.lat, lng: r.location.lng }));
    // No-GPS reports can't be matched by distance, so each stays its own group (the model still ranks it).
    const groups = [...cluster(pts.filter(hasFix), conf.radiusM(), conf.windowMin()), ...pts.filter((r) => !hasFix(r)).map((r) => [r])];
    const batch = writeBatch(db);
    const written = new Set<string>();
    let made = 0, fellBack = 0;
    // Step 2, cloud model: ONE request for all groups (the free tier allows 5 requests/minute per model);
    // validate in code and never let a report go missing. If the cloud is unreachable (offline, quota,
    // timeout), each group becomes one incident ranked by code.
    setStatus(`Merging ${open.length} reports (${groups.length} area groups) in the cloud…`);
    const cloud = await mergeGroups(JSON.stringify(groups.map((g, n) => ({ group: n + 1, reports: g.map((r) => ({
      id: r.id, minutes_ago: Math.round((Date.now() - r.createdAt) / 60_000), people: r.people, injured: r.injured,
      critical: r.critical, trapped: r.trapped, hazards: r.hazards, needs: r.needs, note: r.note,
      triage: r.triageSummary, photo_tags: r.photoTags,
    })) })))).catch((e) => (console.warn("Cloud merge failed:", e), null));
    for (const g of groups) {
      const ids = new Set(g.map((r) => r.id));
      const fromCloud = cloud?.filter((m) => m.report_ids.some((id) => ids.has(id)));
      if (!fromCloud) fellBack++;
      const merged: MergedIncident[] = (fromCloud ?? [fallbackGroup(g)])
        .map((m) => ({ ...m, report_ids: [...new Set(m.report_ids.filter((id) => ids.has(id)))] }))
        .filter((m) => m.report_ids.length);
      const seen = new Set(merged.flatMap((m) => m.report_ids));
      for (const r of g) if (!seen.has(r.id)) { seen.add(r.id); merged.push(fallbackIncident(r)); }
      for (const m of merged) {
        const rs = g.filter((r) => m.report_ids.includes(r.id));
        const id = [...m.report_ids].sort()[0]; // stable-ish id: re-merging updates the same doc
        const prev = incidents.find((i) => i.id === id);
        batch.set(doc(db, "incidents", id), {
          reportIds: m.report_ids, title: m.title, priority: Math.min(5, Math.max(1, Math.round(m.priority) || 3)),
          priorityReason: m.priority_reason, needs: m.needs, peopleEstimate: m.people_estimate || 0,
          centroid: { lat: avg(rs.map((r) => r.lat)), lng: avg(rs.map((r) => r.lng)) },
          status: prev?.status ?? "open", updatedAt: Date.now(),
        });
        for (const r of rs) if (r.incidentId !== id) batch.update(doc(db, "reports", r.id), { incidentId: id });
        written.add(id);
        made++;
      }
    }
    // ponytail: full recompute; an open incident whose report set changed gets a new id and the old doc
    // (with its status) is dropped. Fine for a demo; incremental merging if incidents must keep status.
    for (const i of incidents) if (i.status !== "resolved" && !written.has(i.id)) batch.delete(doc(db, "incidents", i.id));
    await batch.commit();
    setStatus(`${open.length} reports → ${made} incidents.` +
      (fellBack ? ` Cloud unavailable for ${fellBack} group(s): grouped by distance/time and ranked by rules.` : ""));
  } catch (e) {
    console.error(e);
    setStatus(`Merge failed: ${errMsg(e)}`);
  } finally {
    merging = false;
    $<HTMLButtonElement>("merge").disabled = false;
  }
}
const avg = (xs: number[]) => xs.reduce((a, b) => a + b, 0) / xs.length;
const rulePriority = (rs: Report[]) =>
  rs.some((r) => r.trapped || r.critical) ? 1 : rs.some((r) => r.injured || r.hazards.some((h) => h === "GAS" || h === "FIR")) ? 2 : 4;
const fallbackIncident = (r: Report): MergedIncident => ({
  report_ids: [r.id], title: r.note || r.hazards.join(", ") || "Report", priority: rulePriority([r]),
  priority_reason: "Not merged by the model; ranked by code", needs: r.needs, people_estimate: r.people,
});
const fallbackGroup = (g: Report[]): MergedIncident => ({
  report_ids: g.map((r) => r.id),
  title: `${g.length} report${g.length > 1 ? "s" : ""}: ${[...new Set(g.flatMap((r) => r.hazards))].join(", ") || g[0].note || "Report"}`,
  priority: rulePriority(g),
  priority_reason: "Cloud merge unavailable; grouped by distance/time and ranked by rules (trapped/critical first)",
  needs: [...new Set(g.flatMap((r) => r.needs))],
  people_estimate: Math.max(...g.map((r) => r.people)),
});

// ---------- F10 situation brief (PREFER_IN_CLOUD, Chrome on-device fallback) ----------
async function brief() {
  const top = incidents.filter((i) => i.status !== "resolved").sort((a, b) => a.priority - b.priority).slice(0, 5);
  if (!top.length) return setStatus("Merge reports first.");
  $<HTMLButtonElement>("briefBtn").disabled = true;
  setStatus("Writing brief…");
  try {
    await configReady;
    const text = top.map((i) => `P${i.priority} ${i.title} (${i.reportIds.length} reports, ~${i.peopleEstimate} people). ` +
      `Why: ${i.priorityReason}. Needs: ${i.needs.join(", ")}. Status: ${i.status}.`).join("\n");
    const res = await situationBrief(text);
    $("briefBox").hidden = false;
    $("brief").textContent = res.text;
    $("briefBadge").textContent = res.source === "ON_DEVICE" ? "On-device (Chrome)" : "Cloud";
    $("briefBadge").className = `pill ${res.source}`;
    setStatus("");
    addDoc(collection(db, "briefs"), { text: res.text, createdAt: Date.now(), inferenceSource: res.source }); // queued if offline
  } catch (e) {
    console.error(e);
    setStatus(`Brief failed: ${errMsg(e)}`);
  } finally {
    $<HTMLButtonElement>("briefBtn").disabled = false;
  }
}

// ---------- start ----------
function start(uid: string) {
  map = L.map("map").setView(SEED_CENTER, 14);
  L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
    maxZoom: 19, attribution: "&copy; OpenStreetMap contributors",
  }).addTo(map);
  reportLayer.addTo(map);
  incidentLayer.addTo(map);

  $("merge").onclick = merge;
  $("briefBtn").onclick = brief;
  if (new URLSearchParams(location.search).get("demo") === "seed") {
    $("seed").hidden = false;
    $("seed").onclick = () => seed(db, uid).then(() => setStatus("Seeded 9 demo reports."));
  }

  let fitted = false;
  let settle: ReturnType<typeof setTimeout> | undefined;
  onSnapshot(collection(db, "reports"), (snap) => {
    reports = snap.docs.map((d) => ({ id: d.id, ...d.data() }) as Report).filter((r) => r.location);
    const fixed = reports.filter(hasFix);
    render();
    // Reports arrive in bursts (phones re-syncing after an outage): let the burst settle, then fit the map
    // once and merge on its own when 5+ reports are unmerged, so one burst isn't split across merges.
    clearTimeout(settle);
    settle = setTimeout(() => {
      if (!fitted && fixed.length) {
        map.fitBounds(L.latLngBounds(fixed.map((r) => [r.location.lat, r.location.lng] as [number, number])).pad(0.3));
        fitted = true;
      }
      if (navigator.onLine && reports.filter((r) => !r.incidentId && r.status !== "resolved").length >= 5) merge();
    }, 2000);
  }, (e) => setStatus(`Reports: ${e.message}`));
  onSnapshot(collection(db, "incidents"), (snap) => {
    incidents = snap.docs.map((d) => ({ id: d.id, ...d.data() }) as Incident);
    render();
  }, (e) => setStatus(`Incidents: ${e.message}`));
}
