import { utcDay } from "./limits";

const USAGE_DAYS = 2;

/** Borra la caché caducada y los contadores de más de 2 días. */
export async function cleanUp(db: D1Database): Promise<void> {
  const now = Date.now();
  await db.batch([
    db.prepare("DELETE FROM translations WHERE expires_at <= ?1").bind(now),
    db.prepare("DELETE FROM usage WHERE day < ?1").bind(utcDay(now - USAGE_DAYS * 24 * 3600_000)),
  ]);
}
