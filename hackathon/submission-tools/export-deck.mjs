import { chromium } from "playwright";
import { readFileSync, mkdirSync, writeFileSync, rmSync } from "node:fs";
const P = "/private/tmp/claude-501/-Volumes-Transend-Projects-Blackout/1693846f-f4f9-4778-953b-678262a6398b/scratchpad/deck/project", SS = "/Volumes/Transend/Projects/Blackout/blackout/docs/screenshots", OUT = "/Volumes/Transend/Projects/Blackout/submission/deck";
mkdirSync(OUT + "/png", { recursive: true });
const deck = JSON.parse(readFileSync(P + "/deck.json"));
const blobs = { "6164914f67f902818ce245e9ce0d28a3": "android-triage.jpg", "8aa2de17051aad39c9af4b5b4a81cf08": "android-card.jpg", "f8c267cc351e49c66187d9ef523b2206": "android-sos.jpg", "2221da21b795440e843ff0e1631a3538": "console-merged.jpg" };
const fix = (h) => h.replace(/\/_blob\/(\w+)/g, (_, id) => "file://" + SS + "/" + blobs[id]).replace(/<aside>[\s\S]*?<\/aside>/, "");
const css = readFileSync(P + "/deck.css", "utf8");
const html = (slides) => `<!doctype html><html><head><link rel="stylesheet" href="${Object.values(deck.faces)[0].href}"><style>@page{size:1920px 1080px;margin:0}html,body{margin:0}section{width:1920px;height:1080px;overflow:hidden;page-break-after:always;position:relative}.in{animation:none!important}${css}</style></head><body>${slides.join("")}</body></html>`;
const slides = deck.order.map((id) => fix(readFileSync(`${P}/slides/${id}.html`, "utf8")));
const b = await chromium.launch(); const pg = await b.newPage({ viewport: { width: 1920, height: 1080 } });
for (const [i, s] of slides.entries()) {
  writeFileSync(OUT + "/_tmp.html", html([s])); await pg.goto("file://" + OUT + "/_tmp.html", { waitUntil: "networkidle" }); await pg.evaluate(() => document.fonts.ready);
  await pg.screenshot({ path: `${OUT}/png/${String(i + 1).padStart(2, "0")}-${deck.order[i]}.png` });
}
writeFileSync(OUT + "/_tmp.html", html(slides)); await pg.goto("file://" + OUT + "/_tmp.html", { waitUntil: "networkidle" }); await pg.evaluate(() => document.fonts.ready);
await pg.pdf({ path: OUT + "/Blackout-pitch-deck.pdf", width: "1920px", height: "1080px", printBackground: true });
await b.close(); rmSync(OUT + "/_tmp.html"); console.log("ok");
