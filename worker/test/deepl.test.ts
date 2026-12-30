import { afterEach, describe, expect, it, vi } from "vitest";
import { deepl } from "../src/providers/deepl";
import { testEnv } from "./request";

const HAUS = { text: "Haus", from: "de", to: "es" };
const provider = deepl({ ...testEnv, DEEPL_URL: "https://deepl.test" });

const translation = (text: string) =>
  Response.json({ translations: [{ detected_source_language: "DE", text }] });

function stubDeepl(response: Response) {
  const fetchDeepl = vi.fn(async (_url: string, _init: RequestInit) => response);
  vi.stubGlobal("fetch", fetchDeepl);
  return fetchDeepl;
}

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

it("devuelve una candidata sin tipo", async () => {
  stubDeepl(translation("casa"));
  expect(await provider.translate(HAUS)).toEqual({
    kind: "ok",
    candidates: [{ translation: "casa" }],
  });
});

it("si la traducción está vacía, no hay traducción", async () => {
  stubDeepl(translation(""));
  expect(await provider.translate(HAUS)).toEqual({ kind: "empty" });
});

it("llama a la dirección configurada, con la clave en la cabecera y 1,5 s como máximo", async () => {
  const timeout = vi.spyOn(AbortSignal, "timeout");
  const fetchDeepl = stubDeepl(translation("casa"));
  await provider.translate(HAUS);
  expect(fetchDeepl).toHaveBeenCalledTimes(1);
  const [url, init] = fetchDeepl.mock.calls[0] ?? [];
  expect(url).toBe("https://deepl.test/v2/translate");
  expect(init?.method).toBe("POST");
  const headers = new Headers(init?.headers);
  expect(headers.get("Authorization")).toBe("DeepL-Auth-Key clave-de-deepl");
  expect(headers.get("Content-Type")).toBe("application/json");
  expect(JSON.parse(String(init?.body))).toEqual({
    text: ["Haus"],
    source_lang: "DE",
    target_lang: "ES",
  });
  expect(timeout.mock.calls).toEqual([[1500]]);
  expect(init?.signal).toBe(timeout.mock.results[0]?.value);
});

describe("idiomas", () => {
  it.each([
    ["no", "es", "NB", "ES"],
    ["es", "no", "ES", "NB"],
    ["zh", "es", "ZH", "ES"],
    ["es", "zh", "ES", "ZH-HANS"],
    ["eo", "tl", "EO", "TL"],
  ])("de %s a %s son %s y %s en DeepL", async (from, to, source, target) => {
    const fetchDeepl = stubDeepl(translation("x"));
    await provider.translate({ text: "x", from, to });
    expect(JSON.parse(String(fetchDeepl.mock.calls[0]?.[1].body))).toMatchObject({
      source_lang: source,
      target_lang: target,
    });
  });

  it.each([
    ["kn", "es"],
    ["es", "kn"],
  ])("DeepL no tiene canarés: de %s a %s no se llama", async (from, to) => {
    const fetchDeepl = stubDeepl(translation("x"));
    expect(await provider.translate({ text: "x", from, to })).toEqual({ kind: "unsupported" });
    expect(fetchDeepl).not.toHaveBeenCalled();
  });
});

describe("fallos", () => {
  it("un 456 es que no queda cupo, y no se vuelve a llamar en 24 horas", async () => {
    stubDeepl(Response.json({ message: "Quota Exceeded" }, { status: 456 }));
    expect(await provider.translate(HAUS)).toEqual({ kind: "noQuota", retryAfterSeconds: 86_400 });
  });

  it.each([400, 403, 429, 500, 529])("un %i es un fallo", async (status) => {
    stubDeepl(new Response("{}", { status }));
    await expect(provider.translate(HAUS)).rejects.toThrow();
  });

  it("una respuesta sin el formato esperado es un fallo, no una lista vacía", async () => {
    stubDeepl(Response.json({}));
    await expect(provider.translate(HAUS)).rejects.toThrow();
  });
});
