/** Los de ML Kit, con su mismo código. Son también los que ofrece la app. */
const LANGUAGES: ReadonlySet<string> = new Set(
  (
    "af ar be bg bn ca cs cy da de el en eo es et fa fi fr ga gl gu he hi hr ht hu id is it ja " +
    "ka kn ko lt lv mk mr ms mt nl no pl pt ro ru sk sl sq sv sw ta te th tl tr uk ur vi zh"
  ).split(" "),
);

export function isSupported(language: string): boolean {
  return LANGUAGES.has(language);
}
