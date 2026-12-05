import { defineConfig, devices } from "@playwright/test";

/**
 * End-to-end tests of the core journeys (guideline T4), in a real browser against the whole
 * stack. They are not part of the default build: the Extended tests workflow runs them.
 *
 * BASE_URL is the frontend of the stack under test. nginx forwards /api to the backend, so the
 * tests reach the API on the same origin.
 */
const baseURL = process.env.BASE_URL ?? "http://localhost";

export default defineConfig({
  testDir: "./tests",

  // The journeys share one stack and the simulator's vehicle codes, so they run one at a time.
  workers: 1,
  fullyParallel: false,

  // A flaky test is a bug to fix, never retried away (QA Manual, section 5.1).
  retries: 0,
  forbidOnly: !!process.env.CI,

  // A journey waits for telemetry (one reading every 10 s), so it gets more than the default.
  timeout: 60_000,
  expect: { timeout: 10_000 },

  reporter: [
    ["list"],
    ["html", { open: "never" }],
    // JUnit XML for the Xray import. Test annotations are written as <property> elements, so a
    // "requirements" or "test_key" annotation reaches Xray.
    ["junit", { outputFile: "results/junit.xml" }],
  ],

  use: {
    baseURL,
    // The tourist pages start in the browser language (US16), so English is fixed here. A test of
    // US16 overrides it with test.use({ locale: "de-DE" }).
    locale: "en-GB",
    timezoneId: "Europe/Lisbon",
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
    video: "retain-on-failure",
  },

  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
});
