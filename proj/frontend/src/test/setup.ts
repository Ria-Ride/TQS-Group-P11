import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach } from "vitest";
import i18n from "../i18n";

// Each test starts with an empty page, no stored session or language, and the UI in English.
afterEach(async () => {
  cleanup();
  sessionStorage.clear();
  await i18n.changeLanguage("en");
  localStorage.clear();
});
