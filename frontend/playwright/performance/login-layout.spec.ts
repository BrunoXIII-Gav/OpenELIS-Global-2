import { test, expect } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";

const frontend = path.resolve(__dirname, "../..");
const dir = path.join(frontend, "build/static/css");
const css = fs
  .readdirSync(dir)
  .filter((name) => name.endsWith(".css"))
  .map((name) => fs.readFileSync(path.join(dir, name), "utf8"))
  .join("\n");
const logo =
  "data:image/png;base64," +
  fs
    .readFileSync(path.join(frontend, "public/images/openelis_logo_full.png"))
    .toString("base64");
const theme = "--cds-button-primary:#5c2f20;--cds-button-primary-hover:#5c2f20";
const login = (withLogo = false, ssoOnly = false) =>
  `<div class="oe-layout-shell oe-login-shell"><header style="position:fixed;top:0;left:0;right:0;height:48px;background:#5c2f20;color:white;padding:16px">Versión 3.2.1.3</header><div class="cds--white" style="${theme}"><main class="cds--content oe-layout-content oe-login-layout"><div class="loginPageContent oe-loginPageContent oe-login-page"><div class="oe-loginPageCenter" data-testid="login-group">${withLogo ? `<div class="oe-login-brand"><picture><img alt="Logo" width="300" height="56" src="${logo}" /></picture></div>` : ""}<section><form class="cds--form"><div class="cds--stack-vertical cds--stack-scale-5"><h2>Iniciar sesión</h2>${ssoOnly ? "" : `<input aria-label="Usuario" class="cds--text-input" placeholder="Usuario" /><input aria-label="Contraseña" class="cds--text-input" type="password" placeholder="Contraseña" /><div class="cds--stack-horizontal oe-login-actions"><button class="cds--btn cds--btn--primary" type="button">Iniciar Sesión</button><button class="cds--btn cds--btn--primary" type="button">Cambiar contraseña</button></div>`}<button type="button" class="cds--btn cds--btn--primary">Inicio de Sesión Único</button></div></form></section></div></div></main></div><footer><p></p></footer></div>`;

for (const [width, height, withLogo] of [
  [1920, 1080, false],
  [1366, 768, true],
  [390, 844, true],
  [320, 568, false],
]) {
  test(`${width}x${height}, logo=${withLogo}: centered, complete and without overflow`, async ({
    page,
  }, testInfo) => {
    await page.setViewportSize({
      width: Number(width),
      height: Number(height),
    });
    await page.setContent(`<style>${css}</style>${login(Boolean(withLogo))}`);
    const group = await page.getByTestId("login-group").boundingBox();
    expect(group).not.toBeNull();
    expect(
      Math.abs(group!.x + group!.width / 2 - Number(width) / 2),
    ).toBeLessThan(2);
    expect(
      Math.abs(group!.y + group!.height / 2 - (48 + (Number(height) - 48) / 2)),
    ).toBeLessThan(2);
    expect(group!.y).toBeGreaterThanOrEqual(48);
    expect(group!.y + group!.height).toBeLessThanOrEqual(Number(height));
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth),
    ).toBeLessThanOrEqual(Number(width));
    expect(
      await page.evaluate(() => document.documentElement.scrollHeight),
    ).toBeLessThanOrEqual(Number(height));
    const last = await page
      .getByRole("button", { name: "Inicio de Sesión Único", exact: true })
      .boundingBox();
    expect(last!.y + last!.height).toBeLessThanOrEqual(Number(height));
    expect(
      await page
        .locator("main")
        .evaluate((el) => getComputedStyle(el).backgroundColor),
    ).toBe("rgb(255, 255, 255)");
    await page.screenshot({
      path: testInfo.outputPath("login.png"),
      fullPage: true,
    });
  });
}

test("SSO-only presentation keeps the same centered block without unused form space", async ({
  page,
}) => {
  await page.setContent(`<style>${css}</style>${login(false, true)}`);
  const group = await page.getByTestId("login-group").boundingBox();
  expect(Math.abs(group!.x + group!.width / 2 - 640)).toBeLessThan(2);
  expect(await page.getByRole("textbox").count()).toBe(0);
  await expect(
    page.getByRole("button", { name: "Inicio de Sesión Único", exact: true }),
  ).toBeVisible();
});

test("internal layouts keep their geometry when replacing the previous CSS with the new build", async ({
  page,
}) => {
  const baseline = process.env.LOGIN_BASELINE_CSS;
  if (!baseline)
    throw new Error(
      "Provide LOGIN_BASELINE_CSS from the build before this presentation change",
    );
  const oldCss = fs.readFileSync(baseline, "utf8");
  await page.setViewportSize({ width: 1440, height: 900 });
  for (const name of [
    "Inicio",
    "Muestras",
    "Órdenes",
    "Pacientes",
    "Almacenamiento",
    "Resultados",
    "Validación",
  ]) {
    await page.setContent(
      `<style id="app-css">${oldCss}</style><div class="oe-layout-shell"><div class="cds--white"><main class="cds--content oe-layout-content content-nav-locked"><div class="orderLegendBody"><h2>${name}</h2><input class="cds--text-input" aria-label="Campo" /></div></main></div></div>`,
    );
    const before = await page.locator("main").boundingBox();
    const beforeInput = await page.getByRole("textbox").boundingBox();
    await page.locator("#app-css").evaluate((el, value) => {
      el.textContent = value;
    }, css);
    expect(await page.locator("main").boundingBox()).toEqual(before);
    expect(await page.getByRole("textbox").boundingBox()).toEqual(beforeInput);
  }
});
