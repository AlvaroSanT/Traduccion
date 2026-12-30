import { createLocalJWKSet, errors, type JSONWebKeySet, jwtVerify } from "jose";

const KEYS_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

/** Margen por la diferencia de hora entre Google y Cloudflare. */
const CLOCK_TOLERANCE_SECONDS = 5;

type KeySet = ReturnType<typeof createLocalJWKSet>;

let cachedKeys: { keys: KeySet; expiresAt: number } | undefined;

/** Las claves públicas de Firebase, guardadas lo que indique `max-age`. */
async function firebaseKeys(): Promise<KeySet> {
  if (cachedKeys && Date.now() < cachedKeys.expiresAt) return cachedKeys.keys;
  const response = await fetch(KEYS_URL);
  if (!response.ok) throw new Error("No se han podido descargar las claves de Firebase");
  const keys = createLocalJWKSet(await response.json<JSONWebKeySet>());
  const maxAge = /max-age=(\d+)/.exec(response.headers.get("Cache-Control") ?? "")?.[1] ?? "0";
  cachedKeys = { keys, expiresAt: Date.now() + Number(maxAge) * 1000 };
  return keys;
}

export interface User {
  uid: string;
  /** Sin identidad de Google, igual que en las reglas de Firestore. */
  isGuest: boolean;
}

/**
 * De quién es el ID token de Firebase de la petición, o `undefined` si no es válido para el
 * proyecto.
 *
 * Lanza una excepción si no se puede saber, porque no hay claves con las que comprobarlo.
 */
export async function authenticate(request: Request, projectId: string): Promise<User | undefined> {
  const token = /^Bearer (\S+)$/i.exec(request.headers.get("Authorization") ?? "")?.[1];
  if (!token) return undefined;
  const keys = await firebaseKeys();
  try {
    const { payload } = await jwtVerify(token, keys, {
      algorithms: ["RS256"],
      audience: projectId,
      issuer: `https://securetoken.google.com/${projectId}`,
      requiredClaims: ["exp", "iat", "auth_time", "sub"],
      clockTolerance: CLOCK_TOLERANCE_SECONDS,
    });
    const latest = Date.now() / 1000 + CLOCK_TOLERANCE_SECONDS;
    if (!payload.sub || !isPast(payload.iat, latest) || !isPast(payload.auth_time, latest)) {
      return undefined;
    }
    const firebase = payload.firebase as { identities?: Record<string, unknown> } | undefined;
    return { uid: payload.sub, isGuest: firebase?.identities?.["google.com"] === undefined };
  } catch (error) {
    if (error instanceof errors.JOSEError) return undefined;
    throw error;
  }
}

function isPast(time: unknown, latest: number): boolean {
  return typeof time === "number" && time <= latest;
}
