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

/** Los que Azure llama de otra forma, o `undefined` si no los tiene. El resto usa el mismo código. */
const AZURE_CODES: Readonly<Record<string, string | undefined>> = {
  eo: undefined,
  no: "nb",
  tl: "fil",
  zh: "zh-Hans",
};

/**
 * Los que tienen diccionario con el inglés, en los dos sentidos. Es el apartado `dictionary` de
 * https://api.cognitive.microsofttranslator.com/languages?api-version=3.0 (2026-12-30).
 */
const AZURE_DICTIONARY: ReadonlySet<string> = new Set(
  (
    "af ar bg bn ca cs cy da de el es et fa fi fr he hi hr hu id is it ja ko lt lv ms mt nl no " +
    "pl pt ro ru sk sl sv sw ta th tr uk ur vi zh"
  ).split(" "),
);

/** El código del idioma en Azure, o `undefined` si no lo admite. */
export function azureCode(language: string): string | undefined {
  return language in AZURE_CODES ? AZURE_CODES[language] : language;
}

/** Los que DeepL llama de otra forma, o `undefined` si no los tiene. */
const DEEPL_CODES: Readonly<Record<string, string | undefined>> = {
  kn: undefined,
  no: "NB",
};

/**
 * El código del idioma en DeepL, o `undefined` si no lo admite. Solo distingue las variantes del
 * chino en el idioma de destino. La lista es
 * https://developers.deepl.com/docs/getting-started/supported-languages (2026-12-30).
 */
export function deeplCode(language: string, role: "source" | "target"): string | undefined {
  if (language === "zh" && role === "target") return "ZH-HANS";
  return language in DEEPL_CODES ? DEEPL_CODES[language] : language.toUpperCase();
}

export function hasAzureDictionary(from: string, to: string): boolean {
  return (from === "en" && AZURE_DICTIONARY.has(to)) || (to === "en" && AZURE_DICTIONARY.has(from));
}
