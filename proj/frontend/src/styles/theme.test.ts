import { describe, expect, it } from "vitest";
import theme from "./theme.css?raw";

/**
 * T8: the colour pairs the UI puts together meet the WCAG 2.1 AA contrast ratios, computed from
 * the variables of theme.css, so a change of colour cannot quietly break them. Text needs 4.5:1;
 * large text (the logo) and non-text parts (focus ring, input borders) need 3:1.
 */

/** The value of a 6-digit hex colour variable of theme.css, such as "#0e4f63". */
function colour(name: string): string {
  const match = new RegExp(`--color-${name}:\\s*(#[0-9a-fA-F]{6})\\b`).exec(theme);
  if (match === null) {
    throw new Error(`--color-${name} is not a 6-digit hex colour in theme.css`);
  }
  return match[1];
}

/** Relative luminance, as WCAG 2.1 defines it. */
function luminance(hex: string): number {
  const [r, g, b] = [1, 3, 5].map((start) => {
    const channel = Number.parseInt(hex.slice(start, start + 2), 16) / 255;
    return channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** Contrast ratio between two colours, from 1 to 21. */
function contrast(first: string, second: string): number {
  const [lighter, darker] = [luminance(first), luminance(second)].sort((a, b) => b - a);
  return (lighter + 0.05) / (darker + 0.05);
}

const TEXT = 4.5;
const LARGE_TEXT_OR_NON_TEXT = 3;

describe("theme colours", () => {
  it.each([
    ["ria", "surface", TEXT, "text on a card"],
    ["text", "surface", TEXT, "body text on a panel"],
    ["text", "page", TEXT, "body text on the page background"],
    ["ria", "page", TEXT, "title on the page background"],
    ["ria", "agua-light", TEXT, "open page in the menu, and the info chip"],
    ["surface", "ria", TEXT, "primary button label"],
    ["text-muted", "surface", TEXT, "muted text on a card"],
    ["text-muted", "page", TEXT, "muted text on the page background"],
    ["text-muted", "agua-light", TEXT, "muted text in a chosen row"],
    ["text-muted", "idle-surface", TEXT, "idle chip"],
    ["good", "good-surface", TEXT, "good chip"],
    ["busy", "busy-surface", TEXT, "busy chip"],
    ["warn", "warn-surface", TEXT, "warning chip"],
    ["error", "error-surface", TEXT, "error message"],
    ["surface", "ria-deep", TEXT, "sidebar of the staff"],
    ["moliceiro-light", "ria-deep", LARGE_TEXT_OR_NON_TEXT, "logo and focus ring on the sidebar"],
    ["moliceiro", "surface", LARGE_TEXT_OR_NON_TEXT, "logo and focus ring on a card"],
    ["moliceiro", "page", LARGE_TEXT_OR_NON_TEXT, "logo and focus ring on the page background"],
    ["border", "surface", LARGE_TEXT_OR_NON_TEXT, "input border on a card"],
  ])("%s on %s reaches %s:1 (%s)", (foreground, background, minimum) => {
    expect(contrast(colour(foreground), colour(background))).toBeGreaterThanOrEqual(minimum);
  });
});
