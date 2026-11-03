import { test, expect } from "@playwright/test";
test("creates a persisted link and opens the redirect route", async ({
  page,
  request,
  baseURL,
}, testInfo) => {
  const destination = `${baseURL}/healthz`;
  await page.goto("/");
  await page.screenshot({
    path: testInfo.outputPath("home.png"),
    fullPage: true,
  });
  await page.getByLabel("Destination URL").fill(destination);
  const creation = page.waitForResponse(
    (r) => r.url().endsWith("/api/urls") && r.request().method() === "POST",
  );
  await page.getByRole("button", { name: "Shorten link" }).click();
  const response = await creation;
  expect(response.status()).toBe(201);
  const created = await response.json();
  await expect(page.getByText("YOUR LINK IS READY")).toBeVisible();
  await page.screenshot({
    path: testInfo.outputPath("created.png"),
    fullPage: true,
  });
  const redirect = await request.get(`/s/${created.code}`, { maxRedirects: 0 });
  expect(redirect.status()).toBe(302);
  expect(redirect.headers()["location"]).toBe(destination);
  expect(redirect.headers()["cache-control"]).toContain("no-store");
  // Use our real health route as a deterministic destination; no network mocks.
  const popupPromise = page.waitForEvent("popup");
  await page.getByRole("link", { name: "Open ↗" }).click();
  const popup = await popupPromise;
  await expect(popup).toHaveURL(destination);
  await expect(popup.locator("body")).toContainText("UP");
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
});
