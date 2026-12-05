import { useTranslation } from "react-i18next";
import { LANGUAGES, type Language } from "../i18n/language";

/** Each language is named in itself, so a tourist finds theirs whatever the page shows now. */
const NATIVE_NAMES: Record<Language, string> = {
  pt: "Português",
  en: "English",
  de: "Deutsch",
};

/** US16: switches the tourist pages between PT, EN and DE; the choice is kept for later visits. */
export function LanguageSelector() {
  const { t, i18n } = useTranslation();
  return (
    <div className="language-selector">
      <label htmlFor="language">{t("language.label")}</label>
      <select
        id="language"
        value={i18n.resolvedLanguage}
        onChange={(event) => void i18n.changeLanguage(event.target.value)}
      >
        {LANGUAGES.map((language) => (
          <option key={language} value={language} lang={language}>
            {NATIVE_NAMES[language]}
          </option>
        ))}
      </select>
    </div>
  );
}
