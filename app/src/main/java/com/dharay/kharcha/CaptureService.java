package com.dharay.kharcha;

import android.app.Notification;
import android.content.*;
import android.service.notification.*;
import java.util.*;
import java.util.concurrent.*;

public class CaptureService extends NotificationListenerService {
    public static volatile boolean connected;
    private static volatile CaptureService live;
    private static long lastRecovery = -30000;
    private static boolean retryScheduled;
    private static final android.os.Handler recovery =
        new android.os.Handler(android.os.Looper.getMainLooper());
    public static void ensureConnection(Context source, boolean userRequested) {
        Context context = source.getApplicationContext();
        ComponentName component = new ComponentName(context, CaptureService.class);
        android.content.pm.PackageManager pm = context.getPackageManager();
        // Repair an interrupted component reset before doing anything else.
        if (pm.getComponentEnabledSetting(component)
            == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            pm.setComponentEnabledSetting(component,
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
        boolean allowed = android.os.Build.VERSION.SDK_INT >= 27
            ? context.getSystemService(android.app.NotificationManager.class)
                  .isNotificationListenerAccessGranted(component)
            : String
                  .valueOf(android.provider.Settings.Secure.getString(
                      context.getContentResolver(), "enabled_notification_listeners"))
                  .contains(component.flattenToString());
        if (!allowed || connected)
            return;
        long now = android.os.SystemClock.elapsedRealtime();
        long cooldown = userRequested ? 5000 : 30000;
        long remaining = cooldown - (now - lastRecovery);
        if (remaining > 0) {
            if (!retryScheduled) {
                retryScheduled = true;
                recovery.postDelayed(() -> {
                    retryScheduled = false;
                    ensureConnection(context, false);
                }, remaining + 100);
            }
            return;
        }
        lastRecovery = now;
        requestRebind(component);
        recovery.postDelayed(() -> {
            if (connected)
                return;
            // Some firmware leaves a dead binding after a process restart. Re-register only our
            // component, preserving notification permission, preferences and the entire ledger.
            android.util.Log.i("KharchaCapture", "Resetting stale listener registration");
            try {
                pm.setComponentEnabledSetting(component,
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
                recovery.postDelayed(() -> {
                    try {
                        pm.setComponentEnabledSetting(component,
                            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            android.content.pm.PackageManager.DONT_KILL_APP);
                        requestRebind(component);
                    } catch (RuntimeException ex) {
                        android.util.Log.w("KharchaCapture", "Listener reset failed", ex);
                    }
                }, 500);
            } catch (RuntimeException ex) {
                android.util.Log.w("KharchaCapture", "Listener recovery failed", ex);
            }
        }, 2000);
    }
    private void lifecycle(String event) {
        prefs()
            .edit()
            .putString("listener_lifecycle", event)
            .putLong("listener_lifecycle_at", System.currentTimeMillis())
            .apply();
        android.util.Log.i("KharchaCapture", event);
    }
    public static String probe(Context context) {
        CaptureService service = live;
        if (service == null || !connected)
            return "Not connected: Android has not bound the capture listener in this app process. "
                + "Last event: "
                + context.getSharedPreferences("settings", 0)
                      .getString("listener_lifecycle", "none");
        try {
            StatusBarNotification[] active = service.getActiveNotifications();
            if (active == null)
                return "Listener has no active connection to Android yet. Try again shortly.";
            Set<String> selected = service.prefs().getStringSet("sources", Collections.emptySet());
            StringBuilder details = new StringBuilder();
            int count = 0;
            for (StatusBarNotification item : active) {
                if (!selected.contains(item.getPackageName())
                    || (item.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0)
                    continue;
                count++;
                NotificationPayload payload =
                    NotificationPayload.read(item.getNotification(), item.getPostTime());
                details.append("\n\n").append(item.getPackageName());
                if (payload.title.toLowerCase(java.util.Locale.ROOT).contains("ncell"))
                    details.append(" · Ncell_Info");
                details.append(payload.body.trim().isEmpty()
                        ? "\nNo readable message body."
                        : "\nMessage body readable (" + payload.body.length() + " characters).");
                String hint = Engine.captureHint(
                    service.prefs().getString("hint_" + item.getPackageName(), ""), payload.title);
                details.append(Engine.captureEligible(payload.title + "\n" + payload.body, hint)
                        ? " Financial alert candidate."
                        : " Not a financial transaction; excluded from ledger.");
            }
            return "Connection verified with Android. " + count
                + " active alerts from selected apps." + details
                + ("\n\nRead-only test: no entries created or changed. Dismissed notifications are "
                    + "not available.");
        } catch (RuntimeException ex) {
            return "Notification read failed: " + ex.getClass().getSimpleName()
                + ". Check notification access and retry.";
        }
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private android.content.SharedPreferences prefs() {
        return getSharedPreferences("settings", 0);
    }
    private void refresh() {
        sendBroadcast(new Intent("com.dharay.kharcha.REFRESH").setPackage(getPackageName()));
    }
    public void onListenerConnected() {
        live = this;
        connected = true;
        lifecycle("Connected");
        prefs().edit().putLong("listener_connected_at", System.currentTimeMillis()).apply();
        refresh();
        KeepAliveService.start(this);
        Watchdog.schedule(this);
        // Do not replay existing alerts: the owner may already have entered them manually.
    }
    public void onListenerDisconnected() {
        if (live == this) {
            connected = false;
            live = null;
        }
        lifecycle("Disconnected by Android");
        refresh();
        KeepAliveService.update(this);
        try {
            ensureConnection(this, false);
        } catch (RuntimeException ignored) {
        }
    }
    private void outcome(String source, String result) {
        prefs()
            .edit()
            .putString("capture_last_source", source)
            .putString("capture_last_result", result)
            .putLong("capture_last_seen", System.currentTimeMillis())
            .apply();
        refresh();
    }
    public void onNotificationPosted(StatusBarNotification sbn) {
        String source = sbn.getPackageName();
        Set<String> sources = prefs().getStringSet("sources", Collections.emptySet());
        if (!sources.contains(source))
            return;
        if ((sbn.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0)
            return;
        final NotificationPayload payload;
        try {
            payload = NotificationPayload.read(sbn.getNotification(), sbn.getPostTime());
        } catch (RuntimeException ex) {
            outcome(source, "Could not read this notification format. Paste the alert in Review.");
            return;
        }
        if (payload.body.trim().isEmpty()) {
            outcome(source,
                "No readable message body. Check that the source app exposes transaction "
                    + "notification text.");
            return;
        }
        String configured = prefs().getString("hint_" + source, "");
        String hint = Engine.captureHint(configured, payload.title);
        String text = payload.title + "\n" + payload.body;
        if (!Engine.captureEligible(text, hint)) {
            outcome(source,
                "Skipped: no financial transaction wording, or OTP / failed payment / promotion.");
            return;
        }
        worker.execute(() -> {
            try (Db db = new Db(this)) {
                String result = db.capture(
                    source, sbn.getKey() + payload.eventSuffix, text, payload.time, hint);
                if (result.equals("entry") || result.equals("review")) {
                    prefs().edit().putLong("last_capture", System.currentTimeMillis()).apply();
                    confirm(result, text, hint);
                    KeepAliveService.update(this);
                }
                prefs().edit().remove("capture_error").apply();
                outcome(source,
                    result.equals("entry") ? "Transaction recorded. Check Activity or Review."
                        : result.equals("review")
                        ? "Format needs interpretation. Saved under Review → Alerts needing manual "
                            + "interpretation."
                        : result.equals("existing")
                        ? "Repeated notification already recorded."
                        : "Skipped: unrelated or unsupported non-financial content.");
            } catch (Exception ex) {
                prefs()
                    .edit()
                    .putString("capture_error",
                        "Capture failed (" + ex.getClass().getSimpleName()
                            + "). Keep the alert and use Paste alert in Review.")
                    .apply();
                outcome(source, "Could not save this alert. See capture error below.");
            }
        });
    }
    /** Optional heads-up so the owner knows capture works without opening the app. */
    private void confirm(String result, String text, String hint) {
        if (!prefs().getBoolean("notify_capture", true))
            return;
        if (android.os.Build.VERSION.SDK_INT >= 33
            && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != android.content.pm.PackageManager.PERMISSION_GRANTED)
            return;
        try {
            android.app.NotificationManager manager =
                getSystemService(android.app.NotificationManager.class);
            manager.createNotificationChannel(new android.app.NotificationChannel(
                "captured", "Captured transactions", android.app.NotificationManager.IMPORTANCE_LOW));
            Engine.Parsed p = Engine.parse(text, hint);
            String title, body;
            if (p == null || result.equals("review")) {
                title = "New alert needs a look";
                body = "Kharcha saved a financial alert it could not fully read. Tap to review.";
            } else {
                title = (p.direction.equals("expense") ? "Spent " : p.direction.equals("refund")
                        ? "Refund " : "Received ") + Fmt.money(p.amount);
                body = (p.merchant.isEmpty() ? p.category : p.merchant)
                    + " · tap to verify or categorise";
            }
            android.app.PendingIntent open = android.app.PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class).putExtra("open_review", true),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT
                    | android.app.PendingIntent.FLAG_IMMUTABLE);
            manager.notify(1000 + (int) (System.currentTimeMillis() % 100000),
                new android.app.Notification.Builder(this, "captured")
                    .setSmallIcon(R.drawable.ic_stat)
                    .setColor(0xff0C8A72)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .setGroup("captured")
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .build());
        } catch (RuntimeException ignored) {
        }
    }
    public void onDestroy() {
        if (live == this) {
            connected = false;
            live = null;
        }
        lifecycle("Service destroyed");
        worker.shutdown();
        super.onDestroy();
    }
}
