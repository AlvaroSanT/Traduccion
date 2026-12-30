import type { Env } from "../index";
import { azureCode, hasAzureDictionary } from "../languages";
import type { Candidate, Provider, ProviderResult, TranslateRequest } from "./provider";

const API_URL = "https://api.cognitive.microsofttranslator.com";
const MAX_CANDIDATES = 8;
/** Para las dos llamadas. */
const TIMEOUT_MS = 2500;
/** El 403 de cuando se agota el cupo gratuito del mes. */
const NO_QUOTA_CODE = 403001;
/** Azure no dice cuándo se renueva: se vuelve a preguntar una vez al día. */
const NO_QUOTA_RETRY_SECONDS = 24 * 3600;

type Settings = Pick<Env, "AZURE_KEY" | "AZURE_REGION">;

interface DictionaryEntry {
  displayTarget: string;
  posTag: string;
  confidence: number;
}

class NoQuotaError extends Error {}

/** Azure Translator v3.0: el diccionario si uno de los idiomas es el inglés; si no, el traductor. */
export const azure = (settings: Settings): Provider => ({
  name: "azure",
  supports: ({ from, to }) => Boolean(azureCode(from) && azureCode(to)),
  async translate(request) {
    try {
      return await translate(request, settings);
    } catch (error) {
      if (!(error instanceof NoQuotaError)) throw error;
      return { kind: "noQuota", retryAfterSeconds: NO_QUOTA_RETRY_SECONDS };
    }
  },
});

async function translate(
  { text, from, to }: TranslateRequest,
  settings: Settings,
): Promise<ProviderResult> {
  const source = azureCode(from);
  const target = azureCode(to);
  if (!source || !target) return { kind: "unsupported" };

  const signal = AbortSignal.timeout(TIMEOUT_MS);
  /** El resultado de la operación para el texto. Lanza una excepción si Azure no responde un 2xx. */
  async function call<T>(operation: string): Promise<T | undefined> {
    const url = `${API_URL}/${operation}?api-version=3.0&from=${source}&to=${target}`;
    const response = await fetch(url, {
      method: "POST",
      headers: headers(settings),
      body: JSON.stringify([{ Text: text }]),
      signal,
    });
    if (response.status === 403) {
      const { error } = await response.json<{ error?: { code: number } }>();
      if (error?.code === NO_QUOTA_CODE) throw new NoQuotaError();
    }
    if (!response.ok) throw new Error(`Azure ha respondido ${response.status}`);
    return (await response.json<{ translations: T }[]>())[0]?.translations;
  }

  if (hasAzureDictionary(from, to)) {
    // Si falla, no se sigue con el traductor: su única candidata se guardaría 90 días en la caché.
    const entries = await call<DictionaryEntry[]>("dictionary/lookup");
    if (entries?.length) return { kind: "ok", candidates: toCandidates(entries) };
  }
  const translation = (await call<{ text: string }[]>("translate"))?.[0]?.text;
  return translation ? { kind: "ok", candidates: [{ translation }] } : { kind: "empty" };
}

function headers({ AZURE_KEY, AZURE_REGION }: Settings): Record<string, string> {
  return {
    "Content-Type": "application/json",
    "Ocp-Apim-Subscription-Key": AZURE_KEY,
    ...(AZURE_REGION !== "global" && { "Ocp-Apim-Subscription-Region": AZURE_REGION }),
  };
}

/** Las de más confianza, sin repetir la traducción. */
function toCandidates(entries: DictionaryEntry[]): Candidate[] {
  const candidates = new Map<string, Candidate>();
  for (const entry of entries.toSorted((a, b) => b.confidence - a.confidence)) {
    if (candidates.has(entry.displayTarget)) continue;
    candidates.set(entry.displayTarget, {
      translation: entry.displayTarget,
      partOfSpeech: toPartOfSpeech(entry.posTag),
      confidence: entry.confidence,
    });
  }
  return [...candidates.values()].slice(0, MAX_CANDIDATES);
}

function toPartOfSpeech(posTag: string): Candidate["partOfSpeech"] {
  switch (posTag) {
    case "NOUN":
      return "NOUN";
    case "VERB":
    case "MODAL":
      return "VERB";
    case "ADJ":
      return "ADJECTIVE";
    case "ADV":
      return "ADVERB";
    default:
      return "OTHER";
  }
}
