import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { initialLanguage } from "../i18n";
import { renderApp } from "../test/renderApp";

/** US16: the tourist switches between PT, EN and DE at any time, and the choice is kept. */
describe("language selector", () => {
  it("shows the page in the language the tourist picks", async () => {
    renderApp("/login");

    await userEvent.selectOptions(screen.getByRole("combobox", { name: "Language" }), "de");

    expect(screen.getByRole("heading", { name: "Anmelden" })).toBeInTheDocument();
    expect(document.documentElement.lang).toBe("de");
  });

  it("keeps the picked language when the tourist comes back", async () => {
    const first = renderApp("/login");
    await userEvent.selectOptions(screen.getByRole("combobox", { name: "Language" }), "pt");
    first.unmount();

    expect(initialLanguage()).toBe("pt");
  });

  it("starts in the browser language when nothing was picked", () => {
    vi.spyOn(navigator, "languages", "get").mockReturnValue(["de-DE", "en-US"]);

    expect(initialLanguage()).toBe("de");
  });

  it("offers the three languages by their own names", () => {
    renderApp("/login");

    const options = screen
      .getAllByRole("option")
      .map((option) => [option.getAttribute("value"), option.textContent]);
    expect(options).toEqual([
      ["pt", "Português"],
      ["en", "English"],
      ["de", "Deutsch"],
    ]);
  });
});
