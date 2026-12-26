import { defineConfig } from "@playwright/test";
// Isolated presentation fixture; no authentication requests or application data.
export default defineConfig({
  testDir: "./performance",
  testMatch: "login-layout.spec.ts",
  workers: 1,
  timeout: 30000,
  reporter: "list",
  outputDir: "../test-results/login-layout",
  use: { browserName: "chromium", channel: "chrome", headless: true },
});
