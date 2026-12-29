import { isSupported } from "./languages";
import type { TranslateRequest } from "./providers/provider";

const MAX_BODY_BYTES = 1024;
const MAX_TEXT_LENGTH = 30;

/** El cuerpo de la petición, o `undefined` si pasa de 1 KB. Deja de leer en cuanto se pasa. */
export async function readBody(request: Request): Promise<string | undefined> {
  if (!request.body) return "";
  const decoder = new TextDecoder();
  let body = "";
  let size = 0;
  for await (const chunk of request.body as ReadableStream<Uint8Array>) {
    size += chunk.byteLength;
    if (size > MAX_BODY_BYTES) return undefined;
    body += decoder.decode(chunk, { stream: true });
  }
  return body + decoder.decode();
}

/** La petición de traducción, o `undefined` si no es válida. */
export function parseInput(body: string): TranslateRequest | undefined {
  let input: unknown;
  try {
    input = JSON.parse(body);
  } catch {
    return undefined;
  }
  const { text, from, to } = (input ?? {}) as Record<string, unknown>;
  if (typeof text !== "string" || typeof from !== "string" || typeof to !== "string") {
    return undefined;
  }
  const trimmed = text.trim();
  // En puntos de código, no en unidades UTF-16.
  const { length } = [...trimmed];
  if (length < 1 || length > MAX_TEXT_LENGTH) return undefined;
  if (!isSupported(from) || !isSupported(to) || from === to) return undefined;
  return { text: trimmed, from, to };
}
