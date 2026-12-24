import { defineConfig } from "@playwright/test";

// Isolated typography fixture: no application, session or clinical data.
export default defineConfig({
  testDir: "./performance",
  testMatch: "font-rendering.spec.ts",
  workers: 1,
  timeout: 30000,
  reporter: "list",
  outputDir: "../test-results/font-rendering",
  use: { browserName: "chromium", channel: "chrome", headless: true },
});
