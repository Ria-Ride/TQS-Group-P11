import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";

// In development (npm run dev) Vite forwards /api to a backend on localhost:8080,
// the same path rule nginx applies in the container.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      "/api": {
        target: "http://localhost:8080",
        rewrite: (path) => path.replace(/^\/api/, ""),
      },
    },
  },
  test: {
    // A simulated browser (DOM, sessionStorage) so components can be tested without a real one.
    environment: "jsdom",
    setupFiles: ["./src/test/setup.ts"],
    // Vitest turns CSS imports into empty strings, "?raw" ones included. theme.test.ts reads the
    // real theme.css to check the contrast of its colours (T8), so that one file is kept.
    css: { include: [/theme\.css/] },
    restoreMocks: true,
    // Mocked API functions start every test with no programmed answer.
    mockReset: true,
    coverage: {
      provider: "v8",
      include: ["src/**"],
      // main.tsx only mounts the app; test helpers and type files hold no logic.
      exclude: ["src/main.tsx", "src/test/**", "**/*.test.{ts,tsx}", "**/*.d.ts"],
      // lcov.info is what SonarCloud reads; text prints the table in the CI log.
      reporter: ["text", "lcov"],
      // Fails the run below these floors. Branches start lower and are raised as tests are added.
      thresholds: { lines: 90, statements: 90, functions: 90, branches: 80 },
    },
  },
});