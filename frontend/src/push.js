import { api } from "./api";
export async function togglePush(user) {
  if (!("Notification" in window) || !("serviceWorker" in navigator))
    throw new Error("Notifications are unavailable in this browser.");
  if (!user) throw new Error("Sign in to subscribe to wicket notifications.");
  const permission = await Notification.requestPermission();
  if (permission !== "granted")
    throw new Error("Notification permission was declined.");
  const { publicKey } = await api.get("/push/key");
  if (!publicKey)
    return "Live wicket notifications enabled. Background push requires server configuration.";
  const registration = await navigator.serviceWorker.ready;
  const old = await registration.pushManager.getSubscription();
  if (old) {
    await api.delete("/push/subscriptions", {
      data: { endpoint: old.endpoint },
    });
    await old.unsubscribe();
    return "Background notifications disabled.";
  }
  const key = Uint8Array.from(
    atob(
      publicKey
        .replace(/-/g, "+")
        .replace(/_/g, "/")
        .padEnd(Math.ceil(publicKey.length / 4) * 4, "="),
    ),
    (c) => c.charCodeAt(0),
  );
  const sub = await registration.pushManager.subscribe({
    userVisibleOnly: true,
    applicationServerKey: key,
  });
  await api.post("/push/subscriptions", sub.toJSON());
  return "Wicket notifications enabled.";
}
