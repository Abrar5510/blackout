import { initializeApp } from "firebase/app";
import { initializeAppCheck, ReCaptchaEnterpriseProvider } from "firebase/app-check";
import { getAI, getGenerativeModel, GoogleAIBackend, InferenceMode, InferenceSource, Schema, ThinkingLevel, type GenerativeModel } from "firebase/ai";
import { fetchAndActivate, getRemoteConfig, getValue } from "firebase/remote-config";
import { firebaseConfig, recaptchaSiteKey } from "./firebase-config.ts";

/** `npm run dev` + `/?emulator`: local Auth/Firestore emulators, no Firebase project needed (AI calls then fail over to code). */
export const emulator = import.meta.env.DEV && new URLSearchParams(location.search).has("emulator");
export const app = initializeApp(emulator ? { ...firebaseConfig, projectId: "demo-blackout", apiKey: "demo" } : firebaseConfig);

// App Check is required for AI Logic. Localhost uses a debug token (printed to the console on first
// run: register it in Firebase console > App Check, never commit it). The hosted build uses reCAPTCHA Enterprise.
if (import.meta.env.DEV) (self as unknown as { FIREBASE_APPCHECK_DEBUG_TOKEN: boolean }).FIREBASE_APPCHECK_DEBUG_TOKEN = true;
if (!emulator) initializeAppCheck(app, { provider: new ReCaptchaEnterpriseProvider(recaptchaSiteKey), isTokenAutoRefreshEnabled: true });

const rc = getRemoteConfig(app);
rc.defaultConfig = { cloud_model_name: "gemini-3.5-flash", cluster_radius_m: 150, cluster_window_min: 30 };
export const configReady = fetchAndActivate(rc).catch(() => false); // offline: defaults / cached values
export const conf = {
  model: () => getValue(rc, "cloud_model_name").asString(),
  radiusM: () => getValue(rc, "cluster_radius_m").asNumber(),
  windowMin: () => getValue(rc, "cluster_window_min").asNumber(),
};

const ai = getAI(app, { backend: new GoogleAIBackend() });

export type Badge = "ON_DEVICE" | "IN_CLOUD";
const badge = (s?: InferenceSource): Badge => (s === InferenceSource.ON_DEVICE ? "ON_DEVICE" : "IN_CLOUD");

const mergeSchema = Schema.object({
  properties: {
    incidents: Schema.array({
      items: Schema.object({
        properties: {
          report_ids: Schema.array({ items: Schema.string() }),
          title: Schema.string({ description: "Short English title, e.g. 'Partial building collapse, 2 trapped'" }),
          priority: Schema.integer({ description: "1 = most urgent (life threat) … 5 = least urgent" }),
          priority_reason: Schema.string(),
          needs: Schema.array({ items: Schema.string() }),
          people_estimate: Schema.integer(),
        },
      }),
    }),
  },
});

// An overloaded model can hang for minutes before a 503; give up sooner so the code fallback runs.
const CLOUD_TIMEOUT_MS = 60_000;
// Merging and briefing are extraction tasks; low thinking keeps responses fast.
const thinkingConfig = { thinkingLevel: ThinkingLevel.LOW };

// Models are created lazily so the Remote Config model name is used once it has loaded.
let merge: GenerativeModel | undefined, brief: GenerativeModel | undefined;

/** F9: ONLY_IN_CLOUD. Needs a strong model and large context across many reports. */
function mergeModel() {
  return (merge ??= getGenerativeModel(ai, {
    mode: InferenceMode.ONLY_IN_CLOUD,
    inCloudParams: {
      model: conf.model(),
      generationConfig: { responseMimeType: "application/json", responseSchema: mergeSchema, thinkingConfig },
    },
  }, { timeout: CLOUD_TIMEOUT_MS }));
}

/** F10: PREFER_IN_CLOUD. Falls back to Chrome's built-in model when the command post is offline. */
function briefModel() {
  return (brief ??= getGenerativeModel(ai, { mode: InferenceMode.PREFER_IN_CLOUD, inCloudParams: { model: conf.model(), generationConfig: { thinkingConfig } } }, { timeout: CLOUD_TIMEOUT_MS }));
}

/** Retries free-tier 429/503s with exponential backoff (1 s, 2 s, 4 s). */
async function withRetry<T>(fn: () => Promise<T>): Promise<T> {
  for (let attempt = 0; ; attempt++) {
    try {
      return await fn();
    } catch (e) {
      if (attempt >= 3 || !/429|503|RESOURCE_EXHAUSTED|overloaded|UNAVAILABLE/i.test(String(e))) throw e;
      await new Promise((r) => setTimeout(r, 1000 * 2 ** attempt));
    }
  }
}

export interface MergedIncident {
  report_ids: string[]; title: string; priority: number; priority_reason: string; needs: string[]; people_estimate: number;
}

export async function mergeGroups(groupsJson: string): Promise<MergedIncident[]> {
  const prompt = `You coordinate disaster response. Below are SOS reports, pre-grouped by area and time window.
Within each group, merge reports that describe the same incident (same building, same event) and keep different
incidents separate. Never merge reports from different groups.
Every report id must appear in exactly one incident. Translate any non-English text to English.
Priority: 1 = trapped people or life threat, 2 = serious injuries or active gas/fire, 3 = injuries, 4 = needs (water, shelter), 5 = informational.
Groups (JSON):
${groupsJson}`;
  const t = performance.now();
  const res = await withRetry(() => mergeModel().generateContent(prompt));
  console.info(`Cloud merge took ${Math.round(performance.now() - t)} ms`);
  return (JSON.parse(res.response.text()) as { incidents?: MergedIncident[] }).incidents ?? [];
}

export async function situationBrief(incidentsText: string): Promise<{ text: string; source: Badge }> {
  const prompt = `Write a situation brief for an emergency coordinator in at most 120 words: the top incidents in priority order,
then the total resources needed (medical, extraction, fire, water, shelter). Plain text, no markdown.
Incidents:
${incidentsText}`;
  const res = await withRetry(() => briefModel().generateContent(prompt));
  return { text: res.response.text(), source: badge(res.response.inferenceSource) };
}
