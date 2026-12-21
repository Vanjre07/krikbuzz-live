import { test, expect } from "@playwright/test";
test("live match renders and scorecard works", async ({ page }) => {
  await page.goto("/");
  await expect(
    page.getByRole("heading", { name: "India vs Australia" }),
  ).toBeVisible();
  await expect(page.getByText("Live now")).toBeVisible({ timeout: 15000 });
  await expect(
    page.getByRole("heading", { name: "Ball-by-ball commentary" }),
  ).toBeVisible();
  await page.getByRole("tab", { name: "Scorecard" }).click();
  await expect(
    page.getByRole("heading", { name: "Full scorecard" }),
  ).toBeVisible();
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBeTruthy();
  await page.getByRole("tab", { name: "Ask the match" }).click();
  await page.getByRole("button", { name: "Who is the top scorer?" }).click();
  await expect(page.locator(".answer")).not.toHaveText("Thinking…");
});
test("signup validates matching password", async ({ page }) => {
  await page.goto("/signup");
  await page.getByLabel("Name", { exact: true }).fill("Fan");
  await page.getByLabel("Email", { exact: true }).fill("fan@example.com");
  await page.locator("input[type=password]").nth(0).fill("Strong123!");
  await page.getByLabel("Confirm password").fill("Different123!");
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("alert")).toHaveText("Passwords must match.");
});

test("fan can register, predict and receive chat moderation feedback", async ({
  page,
}) => {
  await page.goto("/signup");
  await page.getByLabel("Name", { exact: true }).fill("Playwright Fan");
  await page
    .getByLabel("Email", { exact: true })
    .fill(
      "fan-" +
        Date.now() +
        "-" +
        Math.random().toString(36).slice(2) +
        "@example.com",
    );
  await page.locator("input[type=password]").first().fill("Example@123");
  await page.getByLabel("Confirm password").fill("Example@123");
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("button", { name: "Sign out" })).toBeVisible();
  await expect(
    page.getByRole("heading", { name: "Predict the over" }),
  ).toBeVisible();
  const bucket = page.getByRole("button", { name: "6-10 RUNS" });
  if (await bucket.isEnabled()) {
    await bucket.click();
    await page.getByRole("button", { name: "Submit prediction" }).click();
    await expect(page.getByRole("status")).toContainText(/submitted|closed/);
  }
  await page.getByLabel("Chat message").fill("you are an idiot");
  await page.getByRole("button", { name: "Send message" }).click();
  await expect(page.getByRole("alert")).toContainText("community guidelines");
});

test("last verified scorecard is available after going offline", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await expect(
    page.getByRole("heading", { name: "India vs Australia" }),
  ).toBeVisible();
  await page.evaluate(() => navigator.serviceWorker.ready);
  await page.getByRole("tab", { name: "Scorecard" }).click();
  await expect(
    page.getByRole("heading", { name: "Full scorecard" }),
  ).toBeVisible();
  await page.waitForTimeout(500);
  await context.setOffline(true);
  await page.reload();
  await expect(
    page.getByRole("heading", { name: "India vs Australia" }),
  ).toBeVisible({ timeout: 15000 });
  await page.getByRole("tab", { name: "Scorecard" }).click();
  await expect(
    page.getByRole("heading", { name: "Full scorecard" }),
  ).toBeVisible();
  await context.setOffline(false);
});
