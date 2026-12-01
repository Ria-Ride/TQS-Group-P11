import { describe, expect, it } from "vitest";
import { formatElapsed } from "./dashboardLabels";

describe("dashboard labels (US07)", () => {
  it.each([
    [0, "0:00:00"],
    [59, "0:00:59"],
    [720, "0:12:00"],
    [3_661, "1:01:01"],
    [36_000, "10:00:00"],
  ])("shows %i seconds as %s", (seconds, shown) => {
    expect(formatElapsed(seconds)).toBe(shown);
  });

  it("never shows a negative time", () => {
    expect(formatElapsed(-5)).toBe("0:00:00");
  });
});