import { act, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { Hub } from "../api/fleet";
import i18n from "../i18n";
import { HubMap } from "./HubMap";
import { hubPositions } from "./hubPositions";

function hub(code: string, latitude: number, longitude: number): Hub {
  // vehiclesAvailable comes with KAN-2400; the assertion lets this compile with and without it.
  const counts = { capacity: 10, vehiclesHeld: 0, vehiclesAvailable: 0 };
  return { id: `id-${code}`, code, name: code, latitude, longitude, ...counts } as Hub;
}

const HUBS = [hub("hub-01", 40.6443, -8.6455), hub("hub-02", 40.6304, -8.6577)];

/** jsdom does not lay pages out, so the size the map gets is reported by hand. */
class FakeResizeObserver {
  static resize: (width: number, height: number) => void = () => {};

  constructor(callback: ResizeObserverCallback) {
    FakeResizeObserver.resize = (width, height) =>
      callback(
        [{ contentRect: { width, height } } as ResizeObserverEntry],
        this as unknown as ResizeObserver,
      );
  }

  observe() {}

  disconnect() {}
}

const zoomOfTiles = () =>
  new Set(
    Array.from(document.querySelectorAll<HTMLImageElement>(".hub-tiles img"), (tile) =>
      tile.src.split("/").at(-3),
    ),
  );

/** Where a mark is, in percent; the DOM keeps fewer decimals than the calculation. */
const placeOf = (mark: HTMLElement) => ({
  left: Number.parseFloat(mark.style.left),
  top: Number.parseFloat(mark.style.top),
});

/** KAN-2501: the map fills the space it is given, and follows it when the window is resized. */
describe("hub map", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("follows the size of its area without a reload", () => {
    vi.stubGlobal("ResizeObserver", FakeResizeObserver);
    render(<HubMap hubs={HUBS} selectedId="" onSelect={() => {}} />);
    act(() => FakeResizeObserver.resize(350, 350));
    const square = hubPositions(HUBS, { aspect: 1, widthPx: 350 });
    expect(zoomOfTiles()).toEqual(new Set([String(square.tiles[0].zoom)]));

    act(() => FakeResizeObserver.resize(1400, 700));

    const wide = hubPositions(HUBS, { aspect: 2, widthPx: 1400 });
    expect(wide.tiles[0].zoom).toBeGreaterThan(square.tiles[0].zoom);
    expect(zoomOfTiles()).toEqual(new Set([String(wide.tiles[0].zoom)]));
    const mark = placeOf(screen.getByRole("button", { name: /hub-02/ }));
    expect(mark.left).toBeCloseTo(wide.points[1].left, 2);
    expect(mark.top).toBeCloseTo(wide.points[1].top, 2);
  });

  it("is drawn as a square of about 350 px until its size is known", () => {
    render(<HubMap hubs={HUBS} selectedId="" onSelect={() => {}} />);

    const square = hubPositions(HUBS);
    const mark = placeOf(screen.getByRole("button", { name: /hub-02/ }));
    expect(mark.top).toBeCloseTo(square.points[1].top, 2);
  });
});

/** What is seen on a mark must be in its name, so voice control can say it (WCAG 2.5.3). */
describe("name of a hub mark", () => {
  const wordsOf = (text: string | null) => (text ?? "").replace(/[^\p{L}\p{N}]+/gu, " ").trim();

  it.each(["en", "pt", "de"].flatMap((language) => [0, 1, 2].map((count) => [language, count])))(
    "contains the text of the mark (%s, %i available)",
    async (language, count) => {
      await i18n.changeLanguage(String(language));
      const hubs = [{ ...HUBS[0], vehiclesAvailable: Number(count) }];

      render(<HubMap hubs={hubs} selectedId="" onSelect={() => {}} />);

      const mark = screen.getByRole("button");
      expect(wordsOf(mark.getAttribute("aria-label"))).toContain(wordsOf(mark.textContent));
    },
  );
});
