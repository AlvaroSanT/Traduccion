import type { Provider } from "./providers/provider";

/**
 * El mismo proveedor, pero sin llamarlo mientras no tenga cupo.
 *
 * Si D1 falla se le llama igual: como mucho, volverá a responder que no tiene cupo.
 */
export const skipWithoutQuota = (db: D1Database, provider: Provider): Provider => ({
  ...provider,
  async translate(request) {
    // Antes que el bloqueo: si no admite el par, da igual el cupo.
    if (!provider.supports(request)) return { kind: "unsupported" };

    const blockedMs = (await readBlock(db, provider.name).catch(() => 0)) - Date.now();
    if (blockedMs > 0) return { kind: "noQuota", retryAfterSeconds: blockedMs / 1000 };

    const result = await provider.translate(request);
    if (result.kind === "noQuota") {
      const until = Date.now() + result.retryAfterSeconds * 1000;
      await writeBlock(db, provider.name, until).catch(() => {});
    }
    return result;
  },
});

/** Hasta cuándo está bloqueado, o 0 si nunca lo ha estado. */
async function readBlock(db: D1Database, name: string): Promise<number> {
  const until = await db
    .prepare("SELECT until FROM provider_blocks WHERE provider = ?1")
    .bind(name)
    .first<number>("until");
  return until ?? 0;
}

async function writeBlock(db: D1Database, name: string, until: number): Promise<void> {
  await db
    .prepare("INSERT OR REPLACE INTO provider_blocks (provider, until) VALUES (?1, ?2)")
    .bind(name, until)
    .run();
}
