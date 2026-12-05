import i18n from "i18next";
import { initReactI18next } from "react-i18next";
import { FALLBACK_LANGUAGE, LANGUAGES, pickLanguage, type Language } from "./language";
import { de } from "./locales/de";
import { en } from "./locales/en";
import { pt } from "./locales/pt";

/** Where the tourist's choice is kept, so it survives reloads and later visits (US16). */
const STORAGE_KEY = "riaride.language";

/** The language to start in, from the saved choice or the browser's languages. */
export function initialLanguage(): Language {
  return pickLanguage(localStorage.getItem(STORAGE_KEY), navigator.languages ?? []);
}

void i18n.use(initReactI18next).init({
  resources: { en: { translation: en }, pt: { translation: pt }, de: { translation: de } },
  lng: initialLanguage(),
  fallbackLng: FALLBACK_LANGUAGE,
  supportedLngs: LANGUAGES,
  // React already escapes what it renders; escaping here too would show "&amp;" to the tourist.
  interpolation: { escapeValue: false },
  // The dictionaries are bundled, so the first render can already use them.
  initAsync: false,
});

function remember(language: string) {
  localStorage.setItem(STORAGE_KEY, language);
  // Screen readers and the browser's own spell check follow the page language.
  document.documentElement.lang = language;
}

document.documentElement.lang = i18n.language;
i18n.on("languageChanged", remember);

export default i18n;
