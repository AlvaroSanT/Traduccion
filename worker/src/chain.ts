import type { Env } from "./index";
import { azure } from "./providers/azure";
import { deepl } from "./providers/deepl";
import type { Candidate, Provider, ProviderResult, TranslateRequest } from "./providers/provider";

const PROVIDERS = new Map<string, (env: Env) => Provider>([
  ["azure", azure],
  ["deepl", deepl],
]);

/** Los de la variable `PROVIDERS`, en su orden. */
export const chain = (env: Env): Provider[] =>
  env.PROVIDERS.flatMap((name) => PROVIDERS.get(name)?.(env) ?? []);

export interface Translation {
  provider: string;
  candidates: Candidate[];
}

/**
 * Prueba los proveedores en orden hasta el primero que traduzca.
 *
 * Sin candidatas si alguno ha respondido que no hay traducción. Si no ha respondido ninguno,
 * `"noQuota"` cuando a todos los que admiten el par les falta cupo y `undefined` en otro caso.
 */
export async function translate(
  request: TranslateRequest,
  providers: Provider[],
): Promise<Translation | "noQuota" | undefined> {
  let notFound: Translation | undefined;
  let withoutQuota = false;
  let failed = false;
  for (const provider of providers) {
    const result = await call(provider, request);
    if (result.kind === "ok") return { provider: provider.name, candidates: result.candidates };
    if (result.kind === "empty") notFound ??= { provider: provider.name, candidates: [] };
    if (result.kind === "noQuota") withoutQuota = true;
    if (result.kind === "error") failed = true;
  }
  if (notFound) return notFound;
  return withoutQuota && !failed ? "noQuota" : undefined;
}

async function call(provider: Provider, request: TranslateRequest): Promise<ProviderResult> {
  try {
    return await provider.translate(request);
  } catch {
    // No se registra: el mensaje podría llevar el texto.
    return { kind: "error" };
  }
}
