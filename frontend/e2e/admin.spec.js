import { test, expect } from "@playwright/test";

test("admin can simulate a delivery and see it immediately", async ({
  page,
}, testInfo) => {
  const email = process.env.TEST_ADMIN_EMAIL;
  const password = process.env.TEST_ADMIN_PASSWORD;
  test.skip(!email || !password, "Local admin test credentials are required");
  // On desktop, deliberately disconnect the live feed to exercise REST reconciliation.
  let disconnected = false;
  if (testInfo.project.name === "desktop") {
    await page.routeWebSocket(/\/ws\?matchId=demo/, (socket) => {
      disconnected = true;
      return socket.close();
    });
  }
  await page.goto("/login");
  await page.getByLabel("Email", { exact: true }).fill(email);
  await page.locator("input[type=password]").fill(password);
  await page.getByRole("button", { name: "Sign in" }).click();
  const button = page.getByRole("button", { name: "Simulate next delivery" });
  await expect(button).toBeVisible();
  if (testInfo.project.name === "desktop") {
    await expect.poll(() => disconnected).toBe(true);
  }
  const responsePromise = page.waitForResponse(
    (response) =>
      response.url().includes("/api/matches/demo/simulate") &&
      response.request().method() === "POST",
  );
  await button.click();
  const response = await responsePromise;
  expect(response.status()).toBe(200);
  const delivery = await response.json();
  await expect(
    page.getByText(new RegExp("Delivery #" + delivery.seq + " recorded")),
  ).toBeVisible();
  await expect(
    page.locator('.delivery-row[data-seq="' + delivery.seq + '"]'),
  ).toBeVisible();
  await expect(button).toBeEnabled();
});
