import { SignJWT, UnsecuredJWT } from "jose";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { handle } from "../src/index";
import type { Provider, ProviderResult } from "../src/providers/provider";
import config from "../wrangler.jsonc?raw";
import { claims, now, PROJECT_ID, stubFirebaseKeys, token, UID } from "./firebase";

const URL = "https://worker.test/v1/translate";
const HAUS = { text: "Haus", from: "de", to: "es" };
const CASA: ProviderResult = {
  kind: "ok",
  candidates: [{ translation: "casa", partOfSpeech: "NOUN", confidence: 0.81 }],
};

let log: ReturnType<typeof vi.spyOn>;
let fetchKeys: Awaited<ReturnType<typeof stubFirebaseKeys>>;

function provider(name: string, result: ProviderResult | Error = CASA) {
  const translate = vi.fn<Provider["translate"]>(async () => {
    if (result instanceof Error) throw result;
    return result;
  });
  return { name, translate };
}

async function post(body: unknown, options: { auth?: string | null; providers?: Provider[] } = {}) {
  const auth = options.auth === undefined ? `Bearer ${await token()}` : options.auth;
  const request = new Request(URL, {
    method: "POST",
    headers: auth === null ? {} : { Authorization: auth },
    body: typeof body === "string" ? body : JSON.stringify(body),
  });
  return handle(request, { FIREBASE_PROJECT_ID: PROJECT_ID }, options.providers ?? [provider("a")]);
}

beforeEach(async () => {
  fetchKeys = await stubFirebaseKeys();
  log = vi.spyOn(console, "log").mockImplementation(() => {});
});

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

describe("W1: token", () => {
  const invalid: Record<string, () => string | null | Promise<string>> = {
    ausente: () => null,
    vacío: () => "Bearer ",
    "de otro esquema": () => "Basic YTpi",
    "sin forma de token": () => "Bearer abc",
    caducado: async () => `Bearer ${await token({ exp: now() - 60 })}`,
    "de otro proyecto": async () => `Bearer ${await token({ aud: "otro" })}`,
    "de otro emisor": async () => `Bearer ${await token({ iss: "https://otro.test" })}`,
    "firmado con otra clave": async () => `Bearer ${await token({}, true)}`,
    "con el contenido alterado": async () => {
      const [header, , signature] = (await token()).split(".");
      const [, payload] = (await token({ sub: "otro" })).split(".");
      return `Bearer ${header}.${payload}.${signature}`;
    },
    "sin firma": () => `Bearer ${new UnsecuredJWT(claims()).encode()}`,
    "firmado con HS256": async () =>
      `Bearer ${await new SignJWT(claims())
        .setProtectedHeader({ alg: "HS256", kid: "k1" })
        .sign(new Uint8Array(32))}`,
    "sin exp": async () => `Bearer ${await token({ exp: undefined })}`,
    "sin iat": async () => `Bearer ${await token({ iat: undefined })}`,
    "con iat futuro": async () => `Bearer ${await token({ iat: now() + 600 })}`,
    "sin auth_time": async () => `Bearer ${await token({ auth_time: undefined })}`,
    "con auth_time futuro": async () => `Bearer ${await token({ auth_time: now() + 600 })}`,
    "sin sub": async () => `Bearer ${await token({ sub: undefined })}`,
    "con sub vacío": async () => `Bearer ${await token({ sub: "" })}`,
  };

  it.each(Object.entries(invalid))("%s: 401 sin llamar a proveedores", async (_, auth) => {
    const azure = provider("azure");
    const response = await post(HAUS, { auth: await auth(), providers: [azure] });
    expect(response.status).toBe(401);
    expect(await response.json()).toEqual({ error: "unauthorized" });
    expect(azure.translate).not.toHaveBeenCalled();
  });

  it("el token se comprueba antes que la entrada", async () => {
    expect((await post({ text: "" }, { auth: null })).status).toBe(401);
  });

  it("las claves se vuelven a descargar al pasar max-age, y si no se puede responde 503", async () => {
    vi.useFakeTimers({ toFake: ["Date"], now: Date.now() + 2 * 3600_000 });
    await post(HAUS);
    await post(HAUS);
    expect(fetchKeys).toHaveBeenCalledTimes(1);

    vi.setSystemTime(Date.now() + 3601_000);
    fetchKeys.mockResolvedValueOnce(new Response(null, { status: 500 }));
    const azure = provider("azure");
    const response = await post(HAUS, { providers: [azure] });
    expect(response.status).toBe(503);
    expect(azure.translate).not.toHaveBeenCalled();
    expect((await post(HAUS)).status).toBe(200);
  });
});

describe("entrada", () => {
  it.each<[string, unknown]>([
    ["sin JSON", "Haus"],
    ["con null", null],
    ["sin texto", { from: "de", to: "es" }],
    ["con un texto que no es texto", { ...HAUS, text: 5 }],
    ["vacía", { ...HAUS, text: "" }],
    ["solo con espacios", { ...HAUS, text: "   " }],
    ["de 31 caracteres", { ...HAUS, text: "a".repeat(31) }],
    ["de más de 1 KB", { ...HAUS, text: "a".repeat(1100) }],
    ["desde un idioma no soportado", { ...HAUS, from: "xx" }],
    ["a un idioma no soportado", { ...HAUS, to: "xx" }],
    ["sin idioma", { text: "Haus", from: "de" }],
    ["con el mismo idioma", { ...HAUS, to: "de" }],
  ])("%s: 400 sin llamar a proveedores", async (_, body) => {
    const azure = provider("azure");
    const response = await post(body, { providers: [azure] });
    expect(response.status).toBe(400);
    expect(await response.json()).toEqual({ error: "invalid_input" });
    expect(azure.translate).not.toHaveBeenCalled();
  });

  it("cuenta 30 puntos de código, sin los espacios de los extremos", async () => {
    const azure = provider("azure");
    const response = await post({ ...HAUS, text: ` ${"😀".repeat(30)} ` }, { providers: [azure] });
    expect(response.status).toBe(200);
    expect(azure.translate).toHaveBeenCalledWith({ ...HAUS, text: "😀".repeat(30) });
  });

  it("solo existe POST /v1/translate", async () => {
    const env = { FIREBASE_PROJECT_ID: PROJECT_ID };
    expect((await handle(new Request(URL), env, [])).status).toBe(405);
    const other = new Request("https://worker.test/", { method: "POST" });
    expect((await handle(other, env, [])).status).toBe(404);
  });
});

describe("proveedores", () => {
  it("responde el primero que traduce, con el contrato de /v1", async () => {
    const response = await post(HAUS, {
      providers: [
        provider("a", new Error("Haus")),
        provider("b", { kind: "unsupported" }),
        provider("c"),
        provider("d"),
      ],
    });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      provider: "c",
      candidates: [{ translation: "casa", partOfSpeech: "NOUN", confidence: 0.81 }],
    });
  });

  it("sin traducción, la lista vacía", async () => {
    const providers = [provider("a", { kind: "empty" }), provider("b", { kind: "error" })];
    const response = await post(HAUS, { providers });
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ provider: "a", candidates: [] });
  });

  it("sin ninguno que responda, 502", async () => {
    expect((await post(HAUS, { providers: [] })).status).toBe(502);
    expect((await post(HAUS, { providers: [provider("a", { kind: "error" })] })).status).toBe(502);
  });
});

describe("W11: registros", () => {
  it("cada petición deja solo proveedor, latencia y código", async () => {
    const spies = (["debug", "info", "warn", "error"] as const).map((level) =>
      vi.spyOn(console, level).mockImplementation(() => {}),
    );
    const bearer = `Bearer ${await token()}`;
    await post(HAUS, { auth: bearer, providers: [provider("azure")] });
    await post(HAUS, { auth: bearer, providers: [provider("azure", new Error("Haus"))] });
    await post({ ...HAUS, to: "xx" }, { auth: bearer });
    await post(HAUS, { auth: `${bearer}x` });

    expect(log.mock.calls).toEqual(
      [
        { provider: "azure", status: 200 },
        { provider: null, status: 502 },
        { provider: null, status: 400 },
        { provider: null, status: 401 },
      ].map((entry) => [{ ...entry, latencyMs: expect.any(Number) }]),
    );
    for (const spy of spies) expect(spy).not.toHaveBeenCalled();
    const written = JSON.stringify(log.mock.calls);
    for (const secret of ["Haus", UID, bearer.slice(7)]) expect(written).not.toContain(secret);
  });

  it("los registros automáticos de cada petición están desactivados", () => {
    expect(config).toMatch(/"invocation_logs":\s*false/);
  });
});
