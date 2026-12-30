import { exportJWK, generateKeyPair, SignJWT } from "jose";
import { vi } from "vitest";

export const PROJECT_ID = "demo-translateme";
export const UID = "uid-de-prueba";

const { publicKey, privateKey } = await generateKeyPair("RS256");
const other = await generateKeyPair("RS256");

/** Sustituye la descarga de las claves públicas de Firebase, la única petición que sale. */
export async function stubFirebaseKeys() {
  const body = { keys: [{ ...(await exportJWK(publicKey)), kid: "k1", alg: "RS256", use: "sig" }] };
  const fetchKeys = vi.fn(async (_url: string) =>
    Response.json(body, { headers: { "Cache-Control": "public, max-age=3600" } }),
  );
  vi.stubGlobal("fetch", fetchKeys);
  return fetchKeys;
}

export const now = () => Math.floor(Date.now() / 1000);

export function claims(changes: Record<string, unknown> = {}) {
  return {
    iss: `https://securetoken.google.com/${PROJECT_ID}`,
    aud: PROJECT_ID,
    sub: UID,
    iat: now() - 60,
    auth_time: now() - 60,
    exp: now() + 3600,
    ...changes,
  };
}

/** Lo que lleva el token de quien ha entrado con Google. Sin esto es un invitado. */
export const GOOGLE = { firebase: { identities: { "google.com": ["1"] } } };

export function token(changes: Record<string, unknown> = {}, signedByOther = false) {
  return new SignJWT(claims(changes))
    .setProtectedHeader({ alg: "RS256", kid: "k1" })
    .sign(signedByOther ? other.privateKey : privateKey);
}
