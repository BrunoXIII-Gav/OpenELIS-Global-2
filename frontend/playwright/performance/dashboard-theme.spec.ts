import { test, expect } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";

const frontend = path.resolve(__dirname, "../..");
const cssDirectory = path.join(frontend, "build/static/css");
const homeCss = process.env.DASHBOARD_THEME_BUILD
  ? fs
      .readdirSync(cssDirectory)
      .filter((name) => name.endsWith(".css"))
      .map((name) => fs.readFileSync(path.join(cssDirectory, name), "utf8"))
      .join("\n")
  : fs.readFileSync(
      path.join(frontend, "src/components/home/Dashboard.css"),
      "utf8",
    );
// These styles are imported later by App and previously overrode home tiles.
const otherCss = fs.readFileSync(
  path.join(frontend, "src/components/pathology/PathologyDashboard.css"),
  "utf8",
);
const fixture = `<style>${homeCss}\n${otherCss}</style>
<header style="height:48px;background:var(--site-branding-header);color:white;padding:8px">Laboratorio</header>
<div class="home-dashboard-container">
  <button class="cds--tile cds--tile--clickable dashboard-tile" type="button"><h3 class="tile-title">Órdenes en progreso</h3><p class="tile-subtitle">Total de órdenes en progreso</p><p class="tile-value">37</p><span class="tile-icon"><span class="icon-wrapper">↗</span></span></button>
</div>
<div class="dashboard-view"><div class="dashboard-tile dashboard-tile--selected"><h3>Órdenes en progreso</h3><p>Tarjeta seleccionada</p></div></div>
<div class="dashboard-container"><div class="dashboard-tile" data-testid="other-dashboard">Otro dashboard</div></div>`;
const state = (locator) =>
  locator.evaluate((el) => ({
    background: getComputedStyle(el).backgroundColor,
    stripe: getComputedStyle(el, "::before").backgroundColor,
    stripeWidth: getComputedStyle(el, "::before").width,
    color: getComputedStyle(el).color,
    outline: getComputedStyle(el).outlineColor,
  }));

for (const [name, color, expectedRgb] of [
  ["red", "#a61b1b", "rgb(166, 27, 27)"],
  ["green", "#247245", "rgb(36, 114, 69)"],
  ["blue", "#245fa6", "rgb(36, 95, 166)"],
]) {
  test(`${name}: stripe, hover, selection and keyboard focus follow the header`, async ({
    page,
  }, testInfo) => {
    await page.setContent(fixture);
    await page.addStyleTag({
      content: "*,*::before { transition: none !important; }",
    });
    await page.evaluate(
      (value) =>
        document.documentElement.style.setProperty(
          "--site-branding-header",
          value,
        ),
      color,
    );
    const tile = page.getByRole("button", { name: /Órdenes en progreso/ });
    const normal = await state(tile);
    expect(normal.stripe).toBe(expectedRgb);
    expect(normal.stripeWidth).toBe("4px");
    await tile.hover();
    const hover = await state(tile);
    expect(hover.background).not.toBe(normal.background);
    expect(hover.stripe).not.toBe(normal.stripe);
    expect(hover.color).toBe(normal.color);
    const selected = await state(
      page.getByText("Tarjeta seleccionada").locator(".."),
    );
    expect(selected.background).not.toBe(normal.background);
    expect(selected.stripe).toBe(hover.stripe);
    await page.mouse.move(0, 0);
    await page.keyboard.press("Tab");
    await expect(tile).toBeFocused();
    expect((await state(tile)).outline).not.toBe("rgb(15, 98, 254)");
    await tile.hover();
    await page.mouse.down();
    expect((await state(tile)).background).toBe(selected.background);
    await page.mouse.up();
    const unrelated = await state(page.getByTestId("other-dashboard"));
    expect(unrelated.stripeWidth).toBe("auto");
    await page.screenshot({
      path: testInfo.outputPath(`${name}.png`),
      fullPage: true,
    });
  });
}

test("changing branding updates an already mounted tile without reloading", async ({
  page,
}) => {
  await page.setContent(fixture);
  await page.evaluate(() =>
    document.documentElement.style.setProperty(
      "--site-branding-header",
      "#a61b1b",
    ),
  );
  const tile = page.getByRole("button", { name: /Órdenes en progreso/ });
  await expect
    .poll(async () => (await state(tile)).stripe)
    .toBe("rgb(166, 27, 27)");
  await page.evaluate(() =>
    document.documentElement.style.setProperty(
      "--site-branding-header",
      "#247245",
    ),
  );
  await expect
    .poll(async () => (await state(tile)).stripe)
    .toBe("rgb(36, 114, 69)");
});

for (const color of ["#ffffff", "#000000"]) {
  test(`${color}: light and dark branding preserve readable text and visible focus`, async ({
    page,
  }) => {
    await page.setContent(fixture);
    await page.addStyleTag({
      content: "*,*::before { transition: none !important; }",
    });
    await page.evaluate(
      (value) =>
        document.documentElement.style.setProperty(
          "--site-branding-header",
          value,
        ),
      color,
    );
    await page.keyboard.press("Tab");
    const tile = page.getByRole("button", { name: /Órdenes en progreso/ });
    await expect(tile).toBeFocused();
    const contrast = await tile.evaluate((el) => {
      const rgb = (color) => {
        const canvas = document.createElement("canvas");
        canvas.width = canvas.height = 1;
        const context = canvas.getContext("2d")!;
        context.fillStyle = color;
        context.fillRect(0, 0, 1, 1);
        return Array.from(context.getImageData(0, 0, 1, 1).data).slice(0, 3);
      };
      const luminance = (color) => {
        const linear = rgb(color).map((channel) => {
          const c = channel / 255;
          return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
        });
        return linear[0] * 0.2126 + linear[1] * 0.7152 + linear[2] * 0.0722;
      };
      const ratio = (a, b) => {
        const x = luminance(a),
          y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
      };
      const styles = getComputedStyle(el);
      return {
        text: ratio(
          getComputedStyle(el.querySelector("h3")!).color,
          styles.backgroundColor,
        ),
        focus: ratio(styles.outlineColor, styles.backgroundColor),
      };
    });
    expect(contrast.text).toBeGreaterThanOrEqual(4.5);
    expect(contrast.focus).toBeGreaterThanOrEqual(3);
  });
}
