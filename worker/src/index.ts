import type { Provider } from "./providers/provider";

export interface Env {
  FIREBASE_PROJECT_ID: string;
}

export async function handle(
  _request: Request,
  _env: Env,
  _providers: Provider[],
): Promise<Response> {
  return new Response(null, { status: 501 });
}

export default {
  fetch: (request, env) => handle(request, env, []),
} satisfies ExportedHandler<Env>;
