import { chromium } from "playwright";
import { mkdir } from "node:fs/promises";
import { fileURLToPath } from "node:url";
const output = fileURLToPath(
  new URL("../../docs/screenshots/", import.meta.url),
);
await mkdir(output, { recursive: true });
const browser = await chromium.launch({ headless: true });
try {
  for (const [name, width, height] of [
    ["desktop", 1440, 900],
    ["mobile", 390, 844],
    ["narrow", 320, 740],
  ]) {
    const page = await browser.newPage({ viewport: { width, height } });
    const errors = [];
    page.on("pageerror", (e) => errors.push(e.message));
    await page.goto(process.env.BASE_URL || "http://localhost:3000");
    await page
      .getByRole("heading", { name: "India vs Australia" })
      .waitFor({ timeout: 30000 });
    await page.getByText("Live now").waitFor({ timeout: 30000 });
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: output + "/" + name + ".png" });
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth > innerWidth,
    );
    if (overflow || errors.length)
      throw Error(name + ": " + JSON.stringify({ overflow, errors }));
    if (name === "desktop") {
      await page.getByRole("tab", { name: "Scorecard" }).click();
      await page.getByRole("heading", { name: "Full scorecard" }).waitFor();
      await page
        .getByRole("heading", { name: "Full scorecard" })
        .evaluate((el) => el.scrollIntoView({ block: "start" }));
      await page.evaluate(() => window.scrollBy(0, -100));
      await page.screenshot({ path: output + "/scorecard.png" });
    }
    await page.close();
  }
} finally {
  await browser.close();
}
console.log(
  "Desktop and mobile screenshots captured without horizontal overflow or page errors.",
);
