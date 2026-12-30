import type { Env } from "../index";
import { deeplCode } from "../languages";
import type { Provider, ProviderResult, TranslateRequest } from "./provider";

const TIMEOUT_MS = 1500;
/** Su cupo no se renueva: se vuelve a preguntar una vez al día, por si ha cambiado el plan. */
const NO_QUOTA_RETRY_SECONDS = 24 * 3600;

type Settings = Pick<Env, "DEEPL_KEY" | "DEEPL_URL">;

/** DeepL API: una candidata sin tipo. */
export const deepl = (settings: Settings): Provider => ({
  name: "deepl",
  supports: ({ from, to }) => Boolean(deeplCode(from, "source") && deeplCode(to, "target")),
  translate: (request) => translate(request, settings),
});

async function translate(
  { text, from, to }: TranslateRequest,
  { DEEPL_KEY, DEEPL_URL }: Settings,
): Promise<ProviderResult> {
  const source = deeplCode(from, "source");
  const target = deeplCode(to, "target");
  if (!source || !target) return { kind: "unsupported" };

  const response = await fetch(`${DEEPL_URL}/v2/translate`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `DeepL-Auth-Key ${DEEPL_KEY}`,
    },
    body: JSON.stringify({ text: [text], source_lang: source, target_lang: target }),
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  if (response.status === 456) {
    return { kind: "noQuota", retryAfterSeconds: NO_QUOTA_RETRY_SECONDS };
  }
  if (!response.ok) throw new Error(`DeepL ha respondido ${response.status}`);
  const [first] = (await response.json<{ translations: [{ text: string }] }>()).translations;
  return first.text ? { kind: "ok", candidates: [{ translation: first.text }] } : { kind: "empty" };
}
