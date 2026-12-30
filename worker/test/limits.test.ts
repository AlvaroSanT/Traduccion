import { createScheduledController } from "cloudflare:test";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import worker, { type Env } from "../src/index";
import type { ProviderResult } from "../src/providers/provider";
import { GOOGLE, stubFirebaseKeys, token, UID } from "./firebase";
import { emptyDatabase, HAUS, post, provider, testEnv } from "./request";

const DAY_MS = 24 * 3600_000;
const NOON = Date.parse("2027-03-10T12:00:00Z");
const EMPTY: ProviderResult = { kind: "empty" };

const guest = async (sub = UID) => `Bearer ${await token({ sub })}`;
const google = async (sub = UID) => `Bearer ${await token({ sub, ...GOOGLE })}`;
const word = (n: number) => ({ ...HAUS, text: `Wort ${n}` });

async function rows(table: "usage" | "translations") {
  return (await testEnv.DB.prepare(`SELECT * FROM ${table}`).all()).results;
}

function addUsage(count: number, uid = UID, day = "2027-03-10") {
  return testEnv.DB.prepare("INSERT INTO usage VALUES (?1, ?2, ?3)").bind(uid, day, count).run();
}

/** Una base de datos en la que fallan las sentencias sobre una tabla. */
function failingOn(table: string): Env {
  const prepare = (sql: string) => {
    if (sql.includes(table)) throw new Error("D1 no responde");
    return testEnv.DB.prepare(sql);
  };
  return { ...testEnv, DB: { prepare } as D1Database };
}

beforeEach(async () => {
  vi.useFakeTimers({ toFake: ["Date"], now: NOON });
  await emptyDatabase();
  await stubFirebaseKeys();
  vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

describe("límite diario", () => {
  it("W2: la petición 101 de un invitado recibe 429 sin llamar a proveedores", async () => {
    const auth = await guest();
    const azure = provider("azure");
    for (let n = 1; n <= 100; n++) {
      expect((await post(word(n), { auth, providers: [azure] })).status).toBe(200);
    }
    const response = await post(word(101), { auth, providers: [azure] });
    expect(response.status).toBe(429);
    expect(await response.json()).toEqual({ error: "daily_limit" });
    expect(azure.translate).toHaveBeenCalledTimes(100);
    expect((await post(word(101), { auth: await guest("otro") })).status).toBe(200);
  });

  it("con cuenta de Google el límite es 300", async () => {
    const auth = await google();
    await addUsage(299);
    expect((await post(word(1), { auth })).status).toBe(200);
    expect((await post(word(2), { auth })).status).toBe(429);
  });

  it("W3: con 295 de 300, de 10 peticiones simultáneas pasan 5", async () => {
    const auth = await google();
    const azure = provider("azure");
    await addUsage(295);
    const responses = await Promise.all(
      Array.from({ length: 10 }, (_, n) => post(word(n), { auth, providers: [azure] })),
    );
    expect(responses.filter(({ status }) => status === 200)).toHaveLength(5);
    expect(responses.filter(({ status }) => status === 429)).toHaveLength(5);
    expect(azure.translate).toHaveBeenCalledTimes(5);
  });

  it("vuelve a empezar a las 00:00 UTC", async () => {
    await addUsage(100);
    vi.setSystemTime(Date.parse("2027-03-10T23:59:59Z"));
    expect((await post(word(1))).status).toBe(429);
    vi.setSystemTime(Date.parse("2027-03-11T00:00:00Z"));
    expect((await post(word(1))).status).toBe(200);
  });

  it("W10: si D1 falla al comprobarlo, 503 sin llamar a proveedores", async () => {
    const azure = provider("azure");
    const response = await post(HAUS, { providers: [azure], env: failingOn("usage") });
    expect(response.status).toBe(503);
    expect(await response.json()).toEqual({ error: "limit_unavailable" });
    expect(azure.translate).not.toHaveBeenCalled();
  });
});

describe("caché", () => {
  it("W4: la misma traducción para otro usuario sale de la caché y no suma", async () => {
    const azure = provider("azure");
    const first = await post(HAUS, { auth: await guest(), providers: [azure] });
    const second = await post(HAUS, { auth: await google("otro"), providers: [azure] });
    expect(second.status).toBe(200);
    expect(await second.json()).toEqual(await first.json());
    expect(azure.translate).toHaveBeenCalledTimes(1);
    expect(await rows("usage")).toEqual([{ uid: UID, day: "2027-03-10", count: 1 }]);
  });

  it("con el límite alcanzado sigue respondiendo", async () => {
    await post(HAUS, { auth: await guest("otro") });
    await addUsage(100);
    expect((await post(HAUS)).status).toBe(200);
    expect((await post(word(1))).status).toBe(429);
  });

  it("no distingue mayúsculas, según el idioma del término", async () => {
    const azure = provider("azure");
    const turkish = { from: "tr", to: "es" };
    await post(HAUS, { providers: [azure] });
    await post({ ...HAUS, text: "HAUS" }, { providers: [azure] });
    expect(azure.translate).toHaveBeenCalledTimes(1);
    // En turco, la minúscula de I es ı: "ILIK" (templado) no es "ilik" (médula).
    await post({ ...turkish, text: "ilik" }, { providers: [azure] });
    await post({ ...turkish, text: "ILIK" }, { providers: [azure] });
    expect(azure.translate).toHaveBeenCalledTimes(3);
  });

  it("distingue los dos idiomas", async () => {
    const azure = provider("azure");
    await post(HAUS, { providers: [azure] });
    await post({ ...HAUS, to: "fr" }, { providers: [azure] });
    await post({ ...HAUS, from: "nl" }, { providers: [azure] });
    expect(azure.translate).toHaveBeenCalledTimes(3);
  });

  it("no guarda ningún dato del usuario", async () => {
    await post(HAUS, { auth: await google() });
    expect(await rows("translations")).toEqual([
      {
        source: "de",
        target: "es",
        text: "haus",
        response: JSON.stringify({
          provider: "a",
          candidates: [{ translation: "casa", partOfSpeech: "NOUN", confidence: 0.81 }],
        }),
        expires_at: expect.any(Number),
      },
    ]);
  });

  it.each([
    ["de Azure, 90 días", provider("azure"), 90],
    ["de DeepL, 1 día", provider("deepl"), 1],
    ["sin traducción, 7 días", provider("azure", EMPTY), 7],
  ])("%s", async (_, source, days) => {
    source.translate.mockClear();
    await post(HAUS, { providers: [source] });
    vi.setSystemTime(NOON + days * DAY_MS - 1000);
    await post(HAUS, { providers: [source] });
    expect(source.translate).toHaveBeenCalledTimes(1);
    vi.setSystemTime(NOON + days * DAY_MS);
    await post(HAUS, { providers: [source] });
    await post(HAUS, { providers: [source] });
    expect(source.translate).toHaveBeenCalledTimes(2);
  });

  it("un fallo de los proveedores no se guarda", async () => {
    const failed = provider("azure", { kind: "error" });
    expect((await post(HAUS, { providers: [failed] })).status).toBe(502);
    expect((await post(HAUS)).status).toBe(200);
  });

  it("si D1 falla al leerla o al guardarla, se traduce igual", async () => {
    const response = await post(HAUS, { env: failingOn("translations") });
    expect(response.status).toBe(200);
    expect(await rows("usage")).toHaveLength(1);
  });
});

it("la limpieza diaria borra la caché caducada y los contadores de más de 2 días", async () => {
  await post(HAUS, { providers: [provider("deepl")] });
  await post(word(1), { providers: [provider("azure")] });
  await testEnv.DB.prepare("DELETE FROM usage").run();
  for (const day of ["2027-03-08", "2027-03-09", "2027-03-10", "2027-03-11"]) {
    await addUsage(1, UID, day);
  }
  vi.setSystemTime(NOON + DAY_MS);
  await worker.scheduled(createScheduledController(), testEnv);
  expect((await rows("translations")).map(({ text }) => text)).toEqual(["wort 1"]);
  expect((await rows("usage")).map(({ day }) => day)).toEqual([
    "2027-03-09",
    "2027-03-10",
    "2027-03-11",
  ]);
});
