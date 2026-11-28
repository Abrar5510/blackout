// Firestore security rules, run against the emulator: `npm run test:rules` (needs firebase-tools + Java 21+).
import { after, before, beforeEach, test } from "node:test";
import { readFileSync } from "node:fs";
import { assertFails, assertSucceeds, initializeTestEnvironment, type RulesTestEnvironment } from "@firebase/rules-unit-testing";
import { doc, getDoc, setDoc, updateDoc } from "firebase/firestore";

let env: RulesTestEnvironment;
const report = (owner: string, extra: Record<string, unknown> = {}) => ({
  ownerUid: owner, location: { lat: 28.6, lng: 77.2, accuracyM: 10 }, note: "help", createdAt: 1, ...extra,
});

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "blackout-rules-test",
    firestore: { rules: readFileSync(new URL("../../firestore.rules", import.meta.url), "utf8") },
  });
});
after(() => env.cleanup());
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "coordinators/coord"), { name: "Test coordinator" });
    await setDoc(doc(db, "reports/r1"), report("alice"));
    await setDoc(doc(db, "incidents/i1"), { title: "Collapse", priority: 1 });
  });
});

const as = (uid: string) => env.authenticatedContext(uid).firestore();

test("survivor creates their own report but not one for someone else", async () => {
  await assertSucceeds(setDoc(doc(as("bob"), "reports/r2"), report("bob")));
  await assertFails(setDoc(doc(as("bob"), "reports/r3"), report("alice")));
  await assertFails(setDoc(doc(env.unauthenticatedContext().firestore(), "reports/r4"), report("bob")));
});

test("survivor reads only their own report", async () => {
  await assertSucceeds(getDoc(doc(as("alice"), "reports/r1")));
  await assertFails(getDoc(doc(as("bob"), "reports/r1")));
});

test("relayer can create someone else's report only with relayedBy = self", async () => {
  await assertSucceeds(setDoc(doc(as("bob"), "reports/r5"), report("carol", { relayedBy: "bob", channel: "qr" })));
  await assertFails(setDoc(doc(as("bob"), "reports/r6"), report("carol", { relayedBy: "dave" })));
});

test("owner re-syncs after a relay (merge) but can't touch status or incidentId", async () => {
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), "reports/r7"), report("carol", { relayedBy: "bob" })));
  await assertSucceeds(setDoc(doc(as("carol"), "reports/r7"), { note: "updated", sos: "BLK1 ..." }, { merge: true }));
  await assertFails(updateDoc(doc(as("carol"), "reports/r7"), { status: "resolved" }));
  await assertFails(updateDoc(doc(as("carol"), "reports/r7"), { incidentId: "x" }));
});

test("coordinator reads everything and changes only status / incidentId", async () => {
  await assertSucceeds(getDoc(doc(as("coord"), "reports/r1")));
  await assertSucceeds(updateDoc(doc(as("coord"), "reports/r1"), { status: "assigned", incidentId: "i1" }));
  await assertFails(updateDoc(doc(as("coord"), "reports/r1"), { note: "edited" }));
});

test("incidents and briefs are coordinator-only", async () => {
  await assertSucceeds(getDoc(doc(as("coord"), "incidents/i1")));
  await assertFails(getDoc(doc(as("alice"), "incidents/i1")));
  await assertFails(setDoc(doc(as("alice"), "briefs/b1"), { text: "x" }));
  await assertSucceeds(setDoc(doc(as("coord"), "briefs/b1"), { text: "x" }));
});

test("the coordinator allow-list is readable only by its own entry", async () => {
  await assertSucceeds(getDoc(doc(as("coord"), "coordinators/coord")));
  await assertFails(getDoc(doc(as("alice"), "coordinators/coord")));
  await assertFails(setDoc(doc(as("alice"), "coordinators/alice"), {}));
});
