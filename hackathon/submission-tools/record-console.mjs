// Records the live console at 1920x1080 via a CDP screencast.
// usage: node record-console.mjs login            (opens a window; you sign in once, profile is kept)
//        node record-console.mjs flow out.mp4     (seed -> merge -> brief, recorded)
//        node record-console.mjs assign out.mp4 "<incident text>"
import { chromium } from "playwright";
import { mkdirSync, writeFileSync, rmSync } from "node:fs";
import { execFileSync } from "node:child_process";

const [mode, out, arg] = process.argv.slice(2);
const CONSOLE = "https://blackout-a0bf5.web.app/?demo=seed";
const ctx = await chromium.launchPersistentContext(new URL("./profile", import.meta.url).pathname, {
  headless: false, viewport: { width: 1280, height: 720 }, deviceScaleFactor: 1.5,
  ignoreDefaultArgs: ["--enable-automation"], args: ["--disable-blink-features=AutomationControlled", "--disable-renderer-backgrounding", "--disable-backgrounding-occluded-windows", "--disable-background-timer-throttling"],
});
const page = ctx.pages()[0] ?? (await ctx.newPage());
await page.goto(CONSOLE);
const signedIn = () => page.locator("#merge").isVisible().catch(() => false);

if (mode === "login") {
  console.log("Sign in in the window (Sign in with Google). Waiting up to 10 min…");
  await page.locator("#merge").waitFor({ state: "visible", timeout: 600_000 });
  console.log("Signed in.");
  await ctx.close();
  process.exit(0);
}
if (!(await signedIn())) {
  await page.waitForTimeout(4000);
  if (!(await signedIn())) { console.error("Not signed in: run `node record-console.mjs login` first."); await ctx.close(); process.exit(1); }
}

// A visible cursor (the screencast has none).
await page.addStyleTag({ content: `#rec-cursor{position:fixed;z-index:99999;width:34px;height:34px;margin:-6px 0 0 -6px;pointer-events:none;
  background:url('data:image/svg+xml;utf8,<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M3 2l7 19 2.6-7.6L20 11z" fill="white" stroke="black" stroke-width="1.5" stroke-linejoin="round"/></svg>') no-repeat;
  left:640px;top:470px;transition:transform .12s}#rec-cursor.down{transform:scale(.8)}` });
await page.evaluate(() => {
  const c = document.createElement("div"); c.id = "rec-cursor"; document.body.appendChild(c);
  addEventListener("mousemove", (e) => { c.style.left = e.clientX + "px"; c.style.top = e.clientY + "px"; });
  addEventListener("mousedown", () => c.classList.add("down")); addEventListener("mouseup", () => c.classList.remove("down"));
});
let mx = 640, my = 470;
await page.mouse.move(mx, my);
async function click(locator) {
  const b = await locator.boundingBox();
  const x = b.x + b.width / 2, y = b.y + b.height / 2;
  await page.mouse.move(x, y, { steps: 25 }); mx = x; my = y;
  await page.waitForTimeout(250);
  await page.mouse.down(); await page.waitForTimeout(90); await page.mouse.up();
}

// Screencast frames with timestamps -> constant 30 fps video.
const dir = new URL("./frames", import.meta.url).pathname;
rmSync(dir, { recursive: true, force: true }); mkdirSync(dir);
const cdp = await ctx.newCDPSession(page);
const frames = [];
// Forced screenshots instead of a screencast: they keep coming when the window is covered.
let capturing = true;
const loop = (async () => {
  while (capturing) {
    const t = performance.now() / 1000;
    const r = await cdp.send("Page.captureScreenshot", { format: "jpeg", quality: 90 }).catch(() => null);
    if (!r) continue;
    const name = `${dir}/${String(frames.length).padStart(5, "0")}.jpg`;
    writeFileSync(name, Buffer.from(r.data, "base64"));
    frames.push({ name, t });
  }
})();
const status = () => page.locator("#status").innerText().catch(() => "");
await page.waitForTimeout(2000);

if (mode === "flow") {
  const seedBtn = page.getByRole("button", { name: "Seed demo reports" });
  await click(seedBtn);
  // Seeding 5+ reports triggers the console's own auto-merge; click Merge only if it didn't start.
  const t0 = Date.now();
  await page.waitForTimeout(3000);
  if (!/Merging/.test(await status())) await click(page.locator("#merge"));
  while (Date.now() - t0 < 90_000 && !/→/.test(await status())) await page.waitForTimeout(250);
  console.log("merge:", await status(), `${Date.now() - t0} ms`);
  await page.waitForTimeout(3500);
  await click(page.getByRole("button", { name: "Situation brief" }));
  const t1 = Date.now();
  while (Date.now() - t1 < 60_000 && (await page.locator("#brief").innerText().catch(() => "")).length < 60) await page.waitForTimeout(250);
  console.log("brief:", `${Date.now() - t1} ms`);
  await page.waitForTimeout(6000);
} else if (mode === "brief") {
  await click(page.getByRole("button", { name: "Situation brief" }));
  const t1 = Date.now();
  while (Date.now() - t1 < 60_000 && (await page.locator("#brief").innerText().catch(() => "")).length < 60 && !/failed/i.test(await status())) await page.waitForTimeout(250);
  console.log("brief:", `${Date.now() - t1} ms`, await status());
  await page.waitForTimeout(7000);
} else if (mode === "assign") {
  const card = page.locator("li, .incident, article").filter({ hasText: arg }).first();
  await card.scrollIntoViewIfNeeded();
  await page.waitForTimeout(1500);
  await click(card.getByRole("button", { name: "Assign" }));
  await page.waitForTimeout(5000);
}
capturing = false; await loop;
await page.waitForTimeout(300);
frames.push({ name: frames.at(-1).name, t: frames.at(-1).t + 0.5 });
const list = frames.slice(0, -1).map((f, i) => `file '${f.name}'\nduration ${(frames[i + 1].t - f.t).toFixed(4)}`).join("\n") + `\nfile '${frames.at(-1).name}'\n`;
writeFileSync(`${dir}/list.txt`, list);
execFileSync("ffmpeg", ["-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", `${dir}/list.txt`, "-vf", "fps=30,scale=1920:1080:force_original_aspect_ratio=decrease,pad=1920:1080:(ow-iw)/2:(oh-ih)/2,format=yuv420p", "-c:v", "libx264", "-crf", "16", out]);
console.log("wrote", out, frames.length, "frames");
await ctx.close();
