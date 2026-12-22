import { test, expect } from "@playwright/test";

test("voice transcript can be submitted to the real match assistant", async ({
  page,
}) => {
  // Speech recognition is supplied by the browser. Supply a deterministic transcript
  // here so the app's handling and the real Ask endpoint can be tested without a microphone.
  await page.addInitScript(() => {
    window.SpeechRecognition = class {
      start() {
        this.onstart?.();
        setTimeout(() => {
          this.onresult?.({
            results: [[{ transcript: "Who is India's captain?" }]],
          });
          this.onend?.();
        }, 50);
      }
      stop() {
        this.onend?.();
      }
      abort() {
        this.onend?.();
      }
    };
  });
  await page.goto("/");
  await page.getByRole("tab", { name: "Ask the match" }).click();
  await page.getByRole("button", { name: "Voice input" }).click();
  await expect(page.getByRole("textbox", { name: "Question" })).toHaveValue(
    "Who is India's captain?",
  );
  await page.getByRole("button", { name: "Send question" }).click();
  await expect(page.locator(".answer")).toContainText("Rohit Sharma");
});

test("voice input reports when no speech was recognized", async ({ page }) => {
  await page.addInitScript(() => {
    window.SpeechRecognition = class {
      start() {
        this.onstart?.();
        this.onend?.();
      }
      abort() {}
    };
  });
  await page.goto("/");
  await page.getByRole("tab", { name: "Ask the match" }).click();
  await page.getByRole("button", { name: "Voice input" }).click();
  await expect(page.getByRole("alert")).toContainText(
    "No speech was recognized",
  );
});

test("service worker handles a background wicket notification payload", async ({
  page,
  context,
}) => {
  await page.goto("/");
  await page.evaluate(() => navigator.serviceWorker.ready.then(() => true));
  const worker = context.serviceWorkers()[0];
  const seq = Date.now();
  // The automated Chromium profile denies OS notification permission. Exercise the
  // actual installed worker and record its call at the browser notification boundary.
  const notice = await worker.evaluate(
    (seq) =>
      new Promise((resolve, reject) => {
        self.registration.showNotification = (title, options) => {
          resolve({ title, body: options.body, tag: options.tag });
          return Promise.resolve();
        };
        self.dispatchEvent(
          new PushEvent("push", {
            data: JSON.stringify({
              title: "Wicket!",
              body: "A simulated wicket notification",
              seq,
            }),
          }),
        );
        setTimeout(
          () => reject(new Error("Notification was not displayed")),
          10000,
        );
      }),
    seq,
  );
  expect(notice).toEqual({
    title: "Wicket!",
    body: "A simulated wicket notification",
    tag: "wicket-" + seq,
  });
});
