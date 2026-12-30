import type { Env } from "./index";
import { azure } from "./providers/azure";
import type { Candidate, Provider, ProviderResult, TranslateRequest } from "./providers/provider";

/** Por orden de preferencia. */
export const chain = (env: Env): Provider[] => [azure(env)];

export interface Translation {
  provider: string;
  candidates: Candidate[];
}

/**
 * Prueba los proveedores en orden hasta el primero que traduzca.
 *
 * Sin candidatas si alguno ha respondido que no hay traducción; `undefined` si no ha respondido
 * ninguno.
 */
export async function translate(
  request: TranslateRequest,
  providers: Provider[],
): Promise<Translation | undefined> {
  let notFound: Translation | undefined;
  for (const provider of providers) {
    const result = await call(provider, request);
    if (result.kind === "ok") return { provider: provider.name, candidates: result.candidates };
    if (result.kind === "empty") notFound ??= { provider: provider.name, candidates: [] };
  }
  return notFound;
}

async function call(provider: Provider, request: TranslateRequest): Promise<ProviderResult> {
  try {
    return await provider.translate(request);
  } catch {
    // No se registra: el mensaje podría llevar el texto.
    return { kind: "error" };
  }
}
