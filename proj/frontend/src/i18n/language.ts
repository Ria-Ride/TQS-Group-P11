/** The languages the tourist UI is offered in (US16), in the order the selector lists them. */
export const LANGUAGES = ["pt", "en", "de"] as const;

export type Language = (typeof LANGUAGES)[number];

/** Most tourists read some English, so it is shown when the browser asks for none of ours. */
export const FALLBACK_LANGUAGE: Language = "en";

function asLanguage(tag: string | null): Language | null {
  // "de-DE" and "de" both mean German; only the part before the region matters here.
  const base = tag?.split("-")[0].toLowerCase();
  return LANGUAGES.find((language) => language === base) ?? null;
}

/**
 * The language to start in: the one the tourist chose before, else the first browser language
 * the UI offers, else English.
 */
export function pickLanguage(saved: string | null, browser: readonly string[]): Language {
  const chosen = saved === null ? null : asLanguage(saved);
  if (chosen !== null) {
    return chosen;
  }
  for (const tag of browser) {
    const language = asLanguage(tag);
    if (language !== null) {
      return language;
    }
  }
  return FALLBACK_LANGUAGE;
}
