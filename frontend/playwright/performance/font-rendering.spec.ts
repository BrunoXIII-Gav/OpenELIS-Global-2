import { test, expect } from "@playwright/test";
import fs from "node:fs";
import path from "node:path";
import * as sass from "sass";

const frontend = path.resolve(__dirname, "../..");
const builtCss = () => {
  const dir = path.join(frontend, "build/static/css");
  return fs
    .readdirSync(dir)
    .filter((name) => name.endsWith(".css"))
    .map((name) => fs.readFileSync(path.join(dir, name), "utf8"))
    .join("\n");
};

for (const mode of ["source", "production"]) {
  test(`${mode}: labels paint while a font request is still pending`, async ({
    page,
  }, testInfo) => {
    const css =
      mode === "source"
        ? sass.compile(path.join(frontend, "src/index.scss"), {
            loadPaths: [path.join(frontend, "node_modules")],
            logger: sass.Logger.silent,
          }).css
        : builtCss();
    await page.setContent(`<style>${css}</style>`);
    const displays = await page.evaluate(() =>
      Array.from(document.fonts).map((font) => font.display),
    );
    expect(displays.length).toBeGreaterThan(0);
    expect(displays.every((display) => display === "swap")).toBe(true);

    let releaseFont!: () => void;
    const holdFont = new Promise<void>((resolve) => {
      releaseFont = resolve;
    });
    await page.route(
      "https://fixture.invalid/held-font.woff2",
      async (route) => {
        await holdFont;
        await route.abort();
      },
    );
    const requested = page.waitForRequest(
      "https://fixture.invalid/held-font.woff2",
    );
    await page.evaluate((display) => {
      const font = new FontFace(
        "DelayedFont",
        "url(https://fixture.invalid/held-font.woff2)",
        { display },
      );
      document.fonts.add(font);
      const label = document.createElement("div");
      label.textContent = "RESULTADOS Y MUESTRAS";
      label.style.cssText =
        "position:fixed;left:0;top:0;width:600px;height:80px;background:white;color:black;font:32px DelayedFont,monospace";
      document.body.appendChild(label);
    }, displays[0]);
    await requested;
    expect(await page.evaluate(() => document.fonts.status)).toBe("loading");
    // CDP captures the current paint without waiting for fonts to finish.
    const cdp = await page.context().newCDPSession(page);
    const shot = await cdp.send("Page.captureScreenshot", {
      format: "png",
      clip: { x: 0, y: 0, width: 600, height: 80, scale: 1 },
    });
    const darkPixels = await page.evaluate(async (data) => {
      const img = new Image();
      img.src = `data:image/png;base64,${data}`;
      await img.decode();
      const canvas = document.createElement("canvas");
      canvas.width = img.width;
      canvas.height = img.height;
      const context = canvas.getContext("2d")!;
      context.drawImage(img, 0, 0);
      const pixels = context.getImageData(0, 0, img.width, img.height).data;
      let dark = 0;
      for (let i = 0; i < pixels.length; i += 4)
        if (pixels[i] < 80 && pixels[i + 1] < 80 && pixels[i + 2] < 80) dark++;
      return dark;
    }, shot.data);
    releaseFont();
    await testInfo.attach("pending-font-text", {
      body: Buffer.from(shot.data, "base64"),
      contentType: "image/png",
    });
    expect(darkPixels).toBeGreaterThan(100);
  });
}
