import { authenticate, type User } from "./auth";
import { skipWithoutQuota } from "./blocks";
import { readCache, writeCache } from "./cache";
import { chain, type Translation, translate } from "./chain";
import { cleanUp } from "./cleanup";
import { parseInput, readBody } from "./input";
import { countTranslation } from "./limits";
import type { Provider } from "./providers/provider";

export interface Env {
  DB: D1Database;
  FIREBASE_PROJECT_ID: string;
  DAILY_LIMIT: number;
  GUEST_DAILY_LIMIT: number;
  /** Secreto del Worker. En local, en `.dev.vars`. */
  AZURE_KEY: string;
  AZURE_REGION: string;
  /** Secreto del Worker, como `AZURE_KEY`. */
  DEEPL_KEY: string;
  DEEPL_URL: string;
  /** Los proveedores activos, por orden de preferencia. */
  PROVIDERS: string[];
}

type Result =
  { status: 200; body: Translation; cached: boolean } | { status: number; body: { error: string } };

const failure = (status: number, error: string): Result => ({ status, body: { error } });

/** Atiende la petición y deja una línea de registro, sin el texto, el `uid` ni el token. */
export async function handle(
  request: Request,
  env: Env,
  providers: Provider[] = chain(env),
): Promise<Response> {
  const start = Date.now();
  let result: Result;
  try {
    result = await respond(request, env, providers);
  } catch {
    // El error no se registra ni se deja escapar: su mensaje podría llevar datos de la petición.
    result = failure(500, "internal");
  }
  const { status, body } = result;
  console.log({
    provider: "provider" in body ? body.provider : null,
    cached: "cached" in result && result.cached,
    latencyMs: Date.now() - start,
    status,
  });
  return Response.json(body, { status });
}

async function respond(request: Request, env: Env, providers: Provider[]): Promise<Result> {
  if (new URL(request.url).pathname !== "/v1/translate") return failure(404, "not_found");
  if (request.method !== "POST") return failure(405, "method_not_allowed");
  const body = await readBody(request);
  if (body === undefined) return failure(400, "invalid_input");

  let user: User | undefined;
  try {
    user = await authenticate(request, env.FIREBASE_PROJECT_ID);
  } catch {
    return failure(503, "auth_unavailable");
  }
  if (!user) return failure(401, "unauthorized");

  const input = parseInput(body);
  if (!input) return failure(400, "invalid_input");

  // Sin caché se puede seguir. Sin saber el límite no: se gastaría cupo sin control.
  const saved = await readCache(env.DB, input).catch(() => undefined);
  if (saved) return { status: 200, body: saved, cached: true };

  let allowed: boolean;
  try {
    allowed = await countTranslation(user, env);
  } catch {
    return failure(503, "limit_unavailable");
  }
  if (!allowed) return failure(429, "daily_limit");

  const translation = await translate(
    input,
    providers.map((provider) => skipWithoutQuota(env.DB, provider)),
  );
  if (translation === "noQuota") return failure(429, "quota_exhausted");
  if (!translation) return failure(502, "providers_failed");
  await writeCache(env.DB, input, translation).catch(() => {});
  return { status: 200, body: translation, cached: false };
}

export default {
  fetch: (request, env) => handle(request, env),
  scheduled: (_controller, env) => cleanUp(env.DB),
} satisfies ExportedHandler<Env>;
