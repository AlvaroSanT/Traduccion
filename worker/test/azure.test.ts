import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { translate } from "../src/chain";
import { handle } from "../src/index";
import { azure } from "../src/providers/azure";
import { stubFirebaseKeys, token } from "./firebase";
import { emptyDatabase, testEnv, URL as WORKER_URL } from "./request";

const env = { ...testEnv, AZURE_REGION: "westeurope" };
const HOUSE = { text: "house", from: "en", to: "es" };

type Entry = [displayTarget: string, posTag: string, confidence: number];

const dictionary = (...entries: Entry[]) =>
  Response.json([
    {
      normalizedSource: "house",
      displaySource: "house",
      translations: entries.map(([displayTarget, posTag, confidence]) => ({
        normalizedTarget: displayTarget.toLowerCase(),
        displayTarget,
        posTag,
        confidence,
        prefixWord: "la",
        backTranslations: [],
      })),
    },
  ]);

const translation = (text: string) => Response.json([{ translations: [{ text, to: "es" }] }]);

/** Azure responde a cada operación con lo indicado. Una llamada que no se espera, falla. */
function stubAzure(responses: { lookup?: Response; translate?: Response }) {
  const calls: { operation: string; from: string | null; to: string | null; init: RequestInit }[] =
    [];
  vi.stubGlobal("fetch", async (input: string | URL, init: RequestInit) => {
    const { origin, pathname, searchParams } = new URL(input);
    expect(origin).toBe("https://api.cognitive.microsofttranslator.com");
    expect(searchParams.get("api-version")).toBe("3.0");
    calls.push({
      operation: pathname.slice(1),
      from: searchParams.get("from"),
      to: searchParams.get("to"),
      init,
    });
    const response = pathname === "/translate" ? responses.translate : responses.lookup;
    if (!response) throw new Error(`Llamada inesperada a ${pathname}`);
    return response;
  });
  return calls;
}

const operations = (calls: { operation: string }[]) => calls.map(({ operation }) => operation);

afterEach(() => {
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe("par con inglés", () => {
  it("devuelve las candidatas del diccionario por confianza, sin el artículo", async () => {
    const calls = stubAzure({
      lookup: dictionary(["hogar", "NOUN", 0.12], ["casa", "NOUN", 0.81], ["alojar", "VERB", 0.05]),
    });
    expect(await azure(env).translate(HOUSE)).toEqual({
      kind: "ok",
      candidates: [
        { translation: "casa", partOfSpeech: "NOUN", confidence: 0.81 },
        { translation: "hogar", partOfSpeech: "NOUN", confidence: 0.12 },
        { translation: "alojar", partOfSpeech: "VERB", confidence: 0.05 },
      ],
    });
    expect(calls).toMatchObject([{ operation: "dictionary/lookup", from: "en", to: "es" }]);
  });

  it("también cuando el inglés es el idioma de destino", async () => {
    const calls = stubAzure({ lookup: dictionary(["house", "NOUN", 0.9]) });
    await azure(env).translate({ text: "casa", from: "es", to: "en" });
    expect(calls).toMatchObject([{ operation: "dictionary/lookup", from: "es", to: "en" }]);
  });

  it.each([
    ["NOUN", "NOUN"],
    ["VERB", "VERB"],
    ["MODAL", "VERB"],
    ["ADJ", "ADJECTIVE"],
    ["ADV", "ADVERB"],
    ["CONJ", "OTHER"],
    ["DET", "OTHER"],
    ["PREP", "OTHER"],
    ["PRON", "OTHER"],
    ["OTHER", "OTHER"],
    ["NUEVO", "OTHER"],
    ["constructor", "OTHER"],
  ])("el tipo %s se convierte en %s", async (posTag, partOfSpeech) => {
    stubAzure({ lookup: dictionary(["casa", posTag, 0.5]) });
    expect(await azure(env).translate(HOUSE)).toEqual({
      kind: "ok",
      candidates: [{ translation: "casa", partOfSpeech, confidence: 0.5 }],
    });
  });

  it("quita las repetidas, se queda con la de más confianza y devuelve 8 como máximo", async () => {
    const entries = Array.from({ length: 10 }, (_, n): Entry => [`t${n}`, "NOUN", 0.5 - n / 100]);
    stubAzure({ lookup: dictionary(["t0", "VERB", 0.01], ["t1", "VERB", 0.9], ...entries) });
    const result = await azure(env).translate(HOUSE);
    const candidates = result.kind === "ok" ? result.candidates : [];
    expect(candidates.map((it) => it.translation)).toEqual([
      "t1",
      "t0",
      "t2",
      "t3",
      "t4",
      "t5",
      "t6",
      "t7",
    ]);
    expect(candidates[0]).toEqual({ translation: "t1", partOfSpeech: "VERB", confidence: 0.9 });
  });

  it("no son repetidas las que solo cambian en la mayúscula", async () => {
    stubAzure({ lookup: dictionary(["Essen", "NOUN", 0.6], ["essen", "VERB", 0.3]) });
    expect(await azure(env).translate({ text: "eat", from: "en", to: "de" })).toMatchObject({
      candidates: [{ translation: "Essen" }, { translation: "essen" }],
    });
  });

  it("si la palabra no está en el diccionario, una traducción sin tipo", async () => {
    const calls = stubAzure({ lookup: dictionary(), translate: translation("casa") });
    expect(await azure(env).translate(HOUSE)).toEqual({
      kind: "ok",
      candidates: [{ translation: "casa" }],
    });
    expect(operations(calls)).toEqual(["dictionary/lookup", "translate"]);
  });

  it("si el idioma no tiene diccionario, no lo llama", async () => {
    const calls = stubAzure({ translate: translation("дом") });
    await azure(env).translate({ ...HOUSE, to: "be" });
    expect(operations(calls)).toEqual(["translate"]);
  });
});

describe("par sin inglés", () => {
  it("W9: una candidata, sin llamar al diccionario", async () => {
    const calls = stubAzure({ translate: translation("casa") });
    expect(await azure(env).translate({ text: "Haus", from: "de", to: "es" })).toEqual({
      kind: "ok",
      candidates: [{ translation: "casa" }],
    });
    expect(calls).toMatchObject([{ operation: "translate", from: "de", to: "es" }]);
  });

  it("si la traducción está vacía, no hay traducción", async () => {
    stubAzure({ translate: translation("") });
    const result = await azure(env).translate({ text: "Haus", from: "de", to: "es" });
    expect(result).toEqual({ kind: "empty" });
  });
});

describe("petición", () => {
  it("lleva el texto en el cuerpo, y la clave y la región en las cabeceras", async () => {
    const calls = stubAzure({ lookup: dictionary(["casa", "NOUN", 0.8]) });
    await azure(env).translate({ ...HOUSE, text: 'a&to=fr"' });
    expect(calls[0]?.to).toBe("es");
    expect(JSON.parse(String(calls[0]?.init.body))).toEqual([{ Text: 'a&to=fr"' }]);
    const headers = new Headers(calls[0]?.init.headers);
    expect(headers.get("Ocp-Apim-Subscription-Key")).toBe("clave-de-prueba");
    expect(headers.get("Ocp-Apim-Subscription-Region")).toBe("westeurope");
    expect(headers.get("Content-Type")).toBe("application/json");
  });

  it("con un recurso global no lleva región", async () => {
    const calls = stubAzure({ lookup: dictionary(["casa", "NOUN", 0.8]) });
    await azure({ ...env, AZURE_REGION: "global" }).translate(HOUSE);
    expect(new Headers(calls[0]?.init.headers).has("Ocp-Apim-Subscription-Region")).toBe(false);
  });

  it.each([
    ["no", "nb", "dictionary/lookup"],
    ["zh", "zh-Hans", "dictionary/lookup"],
    ["tl", "fil", "translate"],
  ])("el código %s es %s en Azure", async (language, code, operation) => {
    const calls = stubAzure({
      lookup: dictionary(["x", "NOUN", 0.8]),
      translate: translation("x"),
    });
    await azure(env).translate({ ...HOUSE, to: language });
    expect(calls).toMatchObject([{ operation, from: "en", to: code }]);
  });

  it.each([
    ["en", "eo"],
    ["eo", "es"],
  ])("Azure no tiene esperanto: de %s a %s no se llama", async (from, to) => {
    const calls = stubAzure({});
    expect(await azure(env).translate({ text: "x", from, to })).toEqual({ kind: "unsupported" });
    expect(calls).toEqual([]);
  });
});

describe("fallos", () => {
  it.each([401, 403, 429, 500])("con un %i, Azure no da respuesta", async (status) => {
    stubAzure({ translate: new Response("{}", { status }) });
    const result = await translate({ text: "Haus", from: "de", to: "es" }, [azure(env)]);
    expect(result).toBeUndefined();
  });

  it("si falla el diccionario no se traduce: la respuesta incompleta se guardaría", async () => {
    const calls = stubAzure({
      lookup: new Response("{}", { status: 500 }),
      translate: translation("casa"),
    });
    expect(await translate(HOUSE, [azure(env)])).toBeUndefined();
    expect(operations(calls)).toEqual(["dictionary/lookup"]);
  });

  it("las dos llamadas comparten un máximo de 2,5 s", async () => {
    const timeout = vi.spyOn(AbortSignal, "timeout");
    const calls = stubAzure({ lookup: dictionary(), translate: translation("casa") });
    await azure(env).translate(HOUSE);
    expect(timeout.mock.calls).toEqual([[2500]]);
    const signal = timeout.mock.results[0]?.value;
    expect(calls.map(({ init }) => init.signal)).toEqual([signal, signal]);
  });
});

describe("desde el Worker", () => {
  let log: ReturnType<typeof vi.spyOn>;

  beforeEach(async () => {
    await emptyDatabase();
    log = vi.spyOn(console, "log").mockImplementation(() => {});
  });

  /** Una petición con la cadena de proveedores real. */
  async function post(azureResponse: () => Response | Promise<never>) {
    const firebaseKeys = await stubFirebaseKeys();
    vi.stubGlobal("fetch", async (input: string | URL) =>
      String(input).includes("microsofttranslator") ? azureResponse() : firebaseKeys(String(input)),
    );
    const request = new Request(WORKER_URL, {
      method: "POST",
      headers: { Authorization: `Bearer ${await token()}` },
      body: JSON.stringify(HOUSE),
    });
    return handle(request, env);
  }

  it("Azure está en la cadena y responde con el contrato de /v1", async () => {
    const response = await post(() => dictionary(["casa", "NOUN", 0.81]));
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({
      provider: "azure",
      candidates: [{ translation: "casa", partOfSpeech: "NOUN", confidence: 0.81 }],
    });
  });

  it("si Azure agota el tiempo, 502, sin el texto ni la clave en los registros", async () => {
    const response = await post(() => Promise.reject(new DOMException("house", "TimeoutError")));
    expect(response.status).toBe(502);
    expect(JSON.stringify(log.mock.calls)).not.toMatch(/house|clave-de-prueba/);
  });
});
