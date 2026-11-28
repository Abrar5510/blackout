import { test } from "node:test";
import assert from "node:assert/strict";
import { cluster, distanceM } from "./cluster.ts";

const t0 = Date.UTC(2026, 10, 28, 12);
const at = (id: string, lat: number, lng: number, min = 0) => ({ id, lat, lng, createdAt: t0 + min * 60_000 });

test("distance is about right", () => {
  // 0.001 deg latitude ≈ 111 m
  assert.ok(Math.abs(distanceM(at("a", 28.6, 77.2), at("b", 28.601, 77.2)) - 111) < 2);
});

test("near reports group, far and old ones don't", () => {
  const groups = cluster(
    [
      at("near1", 28.6139, 77.209),
      at("near2", 28.6145, 77.2095, 10), // ~80 m, 10 min later
      at("near3", 28.6150, 77.2100, 20), // chained through near2
      at("far", 28.7, 77.3),             // ~13 km away
      at("old", 28.6140, 77.209, -120),  // same place, 2 h earlier
    ],
    150,
    30,
  );
  assert.deepEqual(groups.map((g) => g.map((r) => r.id).sort()), [["near1", "near2", "near3"], ["far"], ["old"]]);
});

test("empty input", () => assert.deepEqual(cluster([], 150, 30), []));
