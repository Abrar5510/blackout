export interface Pt { id: string; lat: number; lng: number; createdAt: number }

const R = 6_371_000;
const rad = (d: number) => (d * Math.PI) / 180;

export function distanceM(a: Pt, b: Pt): number {
  const dLat = rad(b.lat - a.lat), dLng = rad(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(h));
}

/**
 * Groups reports that are within radiusM metres and windowMin minutes of each other (single linkage),
 * so each cloud prompt only sees candidate duplicates. Groups are sorted by size, largest first.
 */
// ponytail: O(n²) pairwise scan; fine for demo scale, use a spatial index (geohash buckets) past a few thousand reports
export function cluster<T extends Pt>(reports: T[], radiusM: number, windowMin: number): T[][] {
  const parent = reports.map((_, i) => i);
  const find = (i: number): number => (parent[i] === i ? i : (parent[i] = find(parent[i])));
  for (let i = 0; i < reports.length; i++)
    for (let j = i + 1; j < reports.length; j++)
      if (Math.abs(reports[i].createdAt - reports[j].createdAt) <= windowMin * 60_000 &&
          distanceM(reports[i], reports[j]) <= radiusM)
        parent[find(i)] = find(j);
  const groups = new Map<number, T[]>();
  reports.forEach((r, i) => groups.set(find(i), [...(groups.get(find(i)) ?? []), r]));
  return [...groups.values()].sort((a, b) => b.length - a.length);
}
