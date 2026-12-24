import { defineConfig } from "@playwright/test";

// Local CSS fixture; no application session or clinical data.
export default defineConfig({
  testDir: "./performance",
  testMatch: "dashboard-theme.spec.ts",
  workers: 1,
  timeout: 30000,
  reporter: "list",
  outputDir: "../test-results/dashboard-theme",
  use: { browserName: "chromium", channel: "chrome", headless: true },
});
