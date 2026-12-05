import "i18next";
import type { en } from "./locales/en";

// Lets the compiler check every t("…") key against the English dictionary.
declare module "i18next" {
  interface CustomTypeOptions {
    resources: { translation: typeof en };
  }
}
