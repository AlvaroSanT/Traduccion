import { isAuthenticated } from "./auth";
import { chain, type Translation, translate } from "./chain";
import { parseInput, readBody } from "./input";
import type { Provider } from "./providers/provider";

export interface Env {
  FIREBASE_PROJECT_ID: string;
}

type Result = { status: 200; body: Translation } | { status: number; body: { error: string } };

const failure = (status: number, error: string): Result => ({ status, body: { error } });

/** Atiende la petición y deja una línea de registro, sin el texto, el `uid` ni el token. */
export async function handle(
  request: Request,
  env: Env,
  providers: Provider[] = chain,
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

  let authenticated: boolean;
  try {
    authenticated = await isAuthenticated(request, env.FIREBASE_PROJECT_ID);
  } catch {
    return failure(503, "auth_unavailable");
  }
  if (!authenticated) return failure(401, "unauthorized");

  const input = parseInput(body);
  if (!input) return failure(400, "invalid_input");

  const translation = await translate(input, providers);
  return translation ? { status: 200, body: translation } : failure(502, "providers_failed");
}

export default {
  fetch: (request, env) => handle(request, env),
} satisfies ExportedHandler<Env>;
