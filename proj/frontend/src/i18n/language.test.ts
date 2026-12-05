import { describe, expect, it } from "vitest";
import { pickLanguage } from "./language";

/** US16: the UI starts in the tourist's language, or the one they chose before. */
describe("pickLanguage", () => {
  it.each([
    [["de-DE"], "de"],
    [["en-GB"], "en"],
    [["pt-PT"], "pt"],
    [["DE"], "de"],
  ])("uses the browser language %j when nothing was chosen", (browser, expected) => {
    expect(pickLanguage(null, browser)).toBe(expected);
  });

  it("uses the first browser language the UI offers", () => {
    expect(pickLanguage(null, ["fr-FR", "de-DE", "en-US"])).toBe("de");
  });

  it("falls back to English when the UI offers none of the browser languages", () => {
    expect(pickLanguage(null, ["fr-FR", "es-ES"])).toBe("en");
  });

  it("falls back to English when the browser reports no language", () => {
    expect(pickLanguage(null, [])).toBe("en");
  });

  it("keeps the language the tourist chose over the browser language", () => {
    expect(pickLanguage("pt", ["de-DE"])).toBe("pt");
  });

  it("ignores a stored value that is not a language the UI offers", () => {
    expect(pickLanguage("fr", ["de-DE"])).toBe("de");
  });
});
