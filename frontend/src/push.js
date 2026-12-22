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
    return toggleLiveOnly("Background push requires server configuration.");
  const registration = await navigator.serviceWorker.ready;
  if (!("pushManager" in registration))
    return toggleLiveOnly("Background push is unavailable in this browser.");
  const old = await registration.pushManager.getSubscription();
  if (old) {
    await api.delete("/push/subscriptions", {
      data: { endpoint: old.endpoint },
    });
    await old.unsubscribe();
    localStorage.setItem("krikbuzz-wicket-alerts", "off");
    return "Wicket notifications disabled.";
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
  let sub;
  try {
    sub = await registration.pushManager.subscribe({
      userVisibleOnly: true,
      applicationServerKey: key,
    });
    await api.post("/push/subscriptions", sub.toJSON());
  } catch {
    await sub?.unsubscribe().catch(() => {});
    return toggleLiveOnly("Background push could not be registered.");
  }
  localStorage.setItem("krikbuzz-wicket-alerts", "on");
  return "Wicket notifications enabled.";
}

function toggleLiveOnly(note) {
  const enabled = localStorage.getItem("krikbuzz-wicket-alerts") !== "on";
  localStorage.setItem("krikbuzz-wicket-alerts", enabled ? "on" : "off");
  return enabled
    ? "Live wicket notifications enabled. " + note
    : "Wicket notifications disabled.";
}

export async function notifyWicket(ball) {
  if (
    !("Notification" in window) ||
    Notification.permission !== "granted" ||
    localStorage.getItem("krikbuzz-wicket-alerts") === "off"
  )
    return;
  const options = {
    body: ball.commentary,
    tag: "wicket-" + ball.seq,
    icon: "/icon.svg",
  };
  const registration = await navigator.serviceWorker?.getRegistration();
  if (registration) await registration.showNotification("Wicket!", options);
  else new Notification("Wicket!", options);
}
