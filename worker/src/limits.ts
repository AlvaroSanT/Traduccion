import type { User } from "./auth";
import type { Env } from "./index";

/**
 * Suma una traducción al contador de hoy (UTC). `false` si ya se ha alcanzado el límite.
 *
 * Se comprueba y se suma en una sola sentencia, para que valga con peticiones simultáneas.
 */
export async function countTranslation(user: User, env: Env): Promise<boolean> {
  const limit = user.isGuest ? env.GUEST_DAILY_LIMIT : env.DAILY_LIMIT;
  const row = await env.DB.prepare(
    `INSERT INTO usage (uid, day, count) VALUES (?1, ?2, 1)
     ON CONFLICT (uid, day) DO UPDATE SET count = count + 1 WHERE count < ?3
     RETURNING count`,
  )
    .bind(user.uid, utcDay(Date.now()), limit)
    .first();
  return row !== null;
}

/** El día en UTC, como `2027-03-10`. */
export function utcDay(time: number): string {
  return new Date(time).toISOString().slice(0, 10);
}
