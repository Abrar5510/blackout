import { doc, setDoc, type Firestore } from "firebase/firestore";

/** `?demo=seed`: writes demo reports so the merge can be shown on camera. 6 describe one collapse, 3 are elsewhere. */
export const SEED_CENTER: [number, number] = [28.6139, 77.209];

export async function seed(db: Firestore, uid: string) {
  const [lat, lng] = SEED_CENTER;
  const now = Date.now();
  const r = (i: number, dLat: number, dLng: number, f: Record<string, unknown>) =>
    setDoc(doc(db, "reports", `demo-${now}-${i}`), {
      ownerUid: uid, channel: "app", createdAt: now - i * 60_000,
      location: { lat: lat + dLat, lng: lng + dLng, accuracyM: 15 },
      people: 1, injured: 0, critical: 0, trapped: 0, hazards: [], needs: [], note: "", photoTags: [],
      triageSummary: "", inferenceSources: { triage: "ON_DEVICE", sos: "ON_DEVICE" }, ...f,
    });
  await Promise.all([
    // One building collapse near the school: six overlapping reports in three languages.
    r(1, 0.0002, 0.0001, { people: 4, injured: 2, critical: 1, trapped: 1, hazards: ["COL", "GAS"], needs: ["MED", "EXT"], note: "2F stairs blocked, child w/ leg wound" }),
    r(2, 0.0004, -0.0002, { people: 2, trapped: 2, hazards: ["COL"], needs: ["EXT"], note: "سکول کے پاس عمارت گر گئی، دو لوگ پھنسے ہوئے ہیں" }),
    r(3, -0.0003, 0.0003, { people: 3, injured: 1, hazards: ["COL", "GAS"], needs: ["MED"], note: "Edificio derrumbado cerca de la escuela, huele a gas" }),
    r(4, 0.0001, -0.0004, { people: 1, hazards: ["GAS"], note: "strong gas smell elm st", channel: "qr", relayedBy: uid }),
    r(5, -0.0002, -0.0001, { people: 5, injured: 1, needs: ["MED"], note: "building down near the school help" }),
    r(6, 0.0005, 0.0004, { people: 2, trapped: 1, hazards: ["COL"], needs: ["EXT"], note: "hear knocking under rubble" }),
    // Elsewhere.
    r(7, 0.012, 0.015, { people: 6, hazards: ["FLD"], needs: ["H2O", "SHL"], note: "street flooded, family on roof" }),
    r(8, -0.015, 0.009, { people: 1, injured: 1, needs: ["MED"], note: "elderly man fell, hip pain" }),
    r(9, 0.004, -0.018, { people: 3, hazards: ["FIR"], needs: ["EVA"], note: "smoke from market roof" }),
  ]);
}
