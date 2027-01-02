import { applyD1Migrations, type D1Migration, env } from "cloudflare:test";
import { vi } from "vitest";
import { type Env, handle } from "../src/index";
import type { Provider, ProviderResult } from "../src/providers/provider";
import { PROJECT_ID, token } from "./firebase";

const { MIGRATIONS, ...config } = env as unknown as Env & { MIGRATIONS: D1Migration[] };

/** La configuración de `wrangler.jsonc`, con una base de datos local. */
export const testEnv: Env = {
  ...config,
  FIREBASE_PROJECT_ID: PROJECT_ID,
  AZURE_KEY: "clave-de-prueba",
  DEEPL_KEY: "clave-de-deepl",
};

export const URL = "https://worker.test/v1/translate";
export const HAUS = { text: "Haus", from: "de", to: "es" };
export const CASA: ProviderResult = {
  kind: "ok",
  candidates: [{ translation: "casa", partOfSpeech: "NOUN", confidence: 0.81 }],
};

export async function emptyDatabase() {
  await applyD1Migrations(testEnv.DB, MIGRATIONS);
  await testEnv.DB.batch([
    testEnv.DB.prepare("DELETE FROM usage"),
    testEnv.DB.prepare("DELETE FROM translations"),
    testEnv.DB.prepare("DELETE FROM provider_blocks"),
  ]);
}

export function provider(name: string, result: ProviderResult | Error = CASA) {
  const translate = vi.fn<Provider["translate"]>(async () => {
    if (result instanceof Error) throw result;
    return result;
  });
  return { name, supports: () => true, translate };
}

export async function post(
  body: unknown,
  options: { auth?: string | null; providers?: Provider[]; env?: Env } = {},
) {
  const auth = options.auth === undefined ? `Bearer ${await token()}` : options.auth;
  const request = new Request(URL, {
    method: "POST",
    headers: auth === null ? {} : { Authorization: auth },
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
  return handle(request, options.env ?? testEnv, options.providers ?? [provider("a")]);
}
