import type { Translation } from "./chain";
import type { TranslateRequest } from "./providers/provider";

const DAY_MS = 24 * 3600_000;
const AZURE_DAYS = 90;
/** Lo que no viene de Azure caduca pronto, para volver a preguntarle. */
const FALLBACK_DAYS = 1;
const NOT_FOUND_DAYS = 7;

/** La respuesta guardada y sin caducar, sea de quien sea la petición que la trajo. */
export async function readCache(
  db: D1Database,
  request: TranslateRequest,
): Promise<Translation | undefined> {
  const response = await db
    .prepare(
      `SELECT response FROM translations
       WHERE source = ?1 AND target = ?2 AND text = ?3 AND expires_at > ?4`,
    )
    .bind(...key(request), Date.now())
    .first<string>("response");
  return response === null ? undefined : JSON.parse(response);
}

export async function writeCache(
  db: D1Database,
  request: TranslateRequest,
  translation: Translation,
): Promise<void> {
  await db
    .prepare(
      `INSERT OR REPLACE INTO translations (source, target, text, response, expires_at)
       VALUES (?1, ?2, ?3, ?4, ?5)`,
    )
    .bind(
      ...key(request),
      JSON.stringify(translation),
      Date.now() + daysToKeep(translation) * DAY_MS,
    )
    .run();
}

/** Las minúsculas dependen del idioma: en turco, la de I es ı. */
function key({ from, to, text }: TranslateRequest): [string, string, string] {
  return [from, to, text.toLocaleLowerCase(from)];
}

function daysToKeep({ provider, candidates }: Translation): number {
  if (candidates.length === 0) return NOT_FOUND_DAYS;
  return provider === "azure" ? AZURE_DAYS : FALLBACK_DAYS;
}
