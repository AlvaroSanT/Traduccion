import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { chain } from "../src/chain";
import { type Env, handle } from "../src/index";
import type { ProviderResult } from "../src/providers/provider";
import { stubFirebaseKeys, token } from "./firebase";
import { emptyDatabase, HAUS, post, provider, testEnv, URL as WORKER_URL } from "./request";

const HOUR_MS = 3600_000;
const NOON = Date.parse("2027-03-10T12:00:00Z");
const NO_QUOTA: ProviderResult = { kind: "noQuota", retryAfterSeconds: 3600 };
const UNSUPPORTED: ProviderResult = { kind: "unsupported" };
const ERROR: ProviderResult = { kind: "error" };
const EMPTY: ProviderResult = { kind: "empty" };

const azureOk = () => Response.json([{ translations: [{ text: "casa", to: "es" }] }]);
const azureWithoutQuota = () =>
  Response.json({ error: { code: 403001, message: "Quota" } }, { status: 403 });
const deeplOk = () => Response.json({ translations: [{ text: "hogar" }] });
const deeplWithoutQuota = () => Response.json({ message: "Quota Exceeded" }, { status: 456 });
const failed = () => new Response("{}", { status: 500 });

const FROM_AZURE = { provider: "azure", candidates: [{ translation: "casa" }] };
const FROM_DEEPL = { provider: "deepl", candidates: [{ translation: "hogar" }] };

/** Una petición con la cadena real. Anota a qué proveedores se llama. */
let calls: string[];
let azure: () => Response;
let deepl: () => Response;

async function send(body: object = HAUS, env: Env = testEnv) {
  const request = new Request(WORKER_URL, {
    method: "POST",
    headers: { Authorization: `Bearer ${await token()}` },
    body: JSON.stringify(body),
  });
  const response = await handle(request, env);
  return { status: response.status, body: await response.json() };
}

const word = (text: string) => ({ ...HAUS, text });

beforeEach(async () => {
  vi.useFakeTimers({ toFake: ["Date"], now: NOON });
  await emptyDatabase();
  vi.spyOn(console, "log").mockImplementation(() => {});
  calls = [];
  azure = azureOk;
  deepl = deeplOk;
  const firebaseKeys = await stubFirebaseKeys();
  vi.stubGlobal("fetch", async (input: string) => {
    const { hostname } = new URL(input);
    if (hostname === "api.cognitive.microsofttranslator.com") {
      calls.push("azure");
      return azure();
    }
    if (hostname.endsWith("deepl.com")) {
      calls.push("deepl");
      return deepl();
    }
    return firebaseKeys(input);
  });
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

describe("cuando Azure no puede, responde DeepL con el mismo contrato", () => {
  it("si Azure funciona, no se llama a DeepL", async () => {
    expect(await send()).toEqual({ status: 200, body: FROM_AZURE });
    expect(calls).toEqual(["azure"]);
  });

  it("si Azure falla, y se le vuelve a llamar en la siguiente", async () => {
    azure = failed;
    expect(await send()).toEqual({ status: 200, body: FROM_DEEPL });
    await send(word("Baum"));
    expect(calls).toEqual(["azure", "deepl", "azure", "deepl"]);
  });

  it("si Azure no admite el par", async () => {
    expect(await send({ ...HAUS, from: "eo" })).toEqual({ status: 200, body: FROM_DEEPL });
    expect(calls).toEqual(["deepl"]);
  });

  it("W5: si Azure no tiene cupo, y la siguiente petición no llama a Azure", async () => {
    azure = azureWithoutQuota;
    expect(await send()).toEqual({ status: 200, body: FROM_DEEPL });
    expect(await send(word("Baum"))).toEqual({ status: 200, body: FROM_DEEPL });
    expect(calls).toEqual(["azure", "deepl", "deepl"]);
  });

  it("un 403 o un 429 de Azure que no son por el cupo no lo bloquean", async () => {
    azure = () => Response.json({ error: { code: 403000 } }, { status: 403 });
    await send();
    azure = () => Response.json({ error: { code: 429000 } }, { status: 429 });
    await send(word("Baum"));
    azure = azureOk;
    expect(await send(word("Hund"))).toEqual({ status: 200, body: FROM_AZURE });
  });

  it("W8: con la respuesta de DeepL guardada, al día siguiente vuelve a responder Azure", async () => {
    azure = azureWithoutQuota;
    await send();
    azure = azureOk;
    vi.setSystemTime(NOON + 24 * HOUR_MS - 1000);
    expect(await send()).toEqual({ status: 200, body: FROM_DEEPL });
    expect(calls).toEqual(["azure", "deepl"]);
    vi.setSystemTime(NOON + 24 * HOUR_MS);
    expect(await send()).toEqual({ status: 200, body: FROM_AZURE });
  });
});

describe("cuando no responde ninguno", () => {
  it("W6: Azure y DeepL sin cupo, 429, y no se les vuelve a llamar", async () => {
    azure = azureWithoutQuota;
    deepl = deeplWithoutQuota;
    const expected = { status: 429, body: { error: "quota_exhausted" } };
    expect(await send()).toEqual(expected);
    expect(await send()).toEqual(expected);
    expect(calls).toEqual(["azure", "deepl"]);
  });

  it("W7: Azure da error y DeepL no tiene cupo, 502", async () => {
    azure = failed;
    deepl = deeplWithoutQuota;
    const expected = { status: 502, body: { error: "providers_failed" } };
    expect(await send()).toEqual(expected);
    expect(await send()).toEqual(expected);
    expect(calls).toEqual(["azure", "deepl", "azure"]);
  });

  it("si ninguno admite el par, 502 aunque Azure esté bloqueado por el cupo", async () => {
    azure = azureWithoutQuota;
    await send();
    const response = await send({ text: "domo", from: "eo", to: "kn" });
    expect(response).toEqual({ status: 502, body: { error: "providers_failed" } });
  });

  it.each<[string, ProviderResult[], number]>([
    ["ninguno encuentra traducción", [EMPTY, EMPTY], 200],
    ["uno no encuentra traducción y otro falla", [ERROR, EMPTY], 200],
    ["uno no encuentra traducción y otro no tiene cupo", [NO_QUOTA, EMPTY], 200],
    ["el único que admite el par no tiene cupo", [UNSUPPORTED, NO_QUOTA], 429],
    ["uno no tiene cupo y otro falla", [NO_QUOTA, ERROR], 502],
    ["ninguno admite el par", [UNSUPPORTED, UNSUPPORTED], 502],
  ])("si %s", async (_, [first, second], status) => {
    const providers = [provider("a", first), provider("b", second)];
    const response = await post(HAUS, { providers });
    expect(response.status).toBe(status);
    if (status === 200) expect(await response.json()).toMatchObject({ candidates: [] });
  });
});

describe("bloqueo por falta de cupo", () => {
  it("dura lo que indica el proveedor", async () => {
    const a = provider("a", NO_QUOTA);
    const providers = [a, provider("b")];
    await post(word("eins"), { providers });
    vi.setSystemTime(NOON + HOUR_MS - 1000);
    await post(word("zwei"), { providers });
    expect(a.translate).toHaveBeenCalledTimes(1);
    vi.setSystemTime(NOON + HOUR_MS);
    await post(word("drei"), { providers });
    expect(a.translate).toHaveBeenCalledTimes(2);
    // Y al volver a quedarse sin cupo, se bloquea otra vez.
    await post(word("vier"), { providers });
    expect(a.translate).toHaveBeenCalledTimes(2);
  });

  it("si D1 falla al leerlo o al guardarlo, se sigue con la cadena", async () => {
    const prepare = (sql: string) => {
      if (sql.includes("provider_blocks")) throw new Error("D1 no responde");
      return testEnv.DB.prepare(sql);
    };
    const env = { ...testEnv, DB: { prepare } as D1Database };
    const providers = [provider("a", NO_QUOTA), provider("b")];
    expect((await post(HAUS, { providers, env })).status).toBe(200);
  });
});

describe("la variable PROVIDERS", () => {
  const names = (value: string[]) =>
    chain({ ...testEnv, PROVIDERS: value }).map(({ name }) => name);

  it("en wrangler.jsonc, Azure y después DeepL", () => {
    expect(names(testEnv.PROVIDERS)).toEqual(["azure", "deepl"]);
  });

  it("decide el orden y los activos, sin contar los que no existen", () => {
    expect(names(["deepl", "azure"])).toEqual(["deepl", "azure"]);
    expect(names(["azure"])).toEqual(["azure"]);
    expect(names(["otro", "toString", "deepl"])).toEqual(["deepl"]);
  });
});
