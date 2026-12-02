package com.dharay.kharcha;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import java.util.Calendar;

/**
 * Keeps Kharcha's process in the foreground state so the notification listener survives MIUI /
 * aggressive task killers and "clear recents". It shows a silent, minimised notification that also
 * doubles as a glanceable "spent today" summary.
 */
public class KeepAliveService extends Service {
    static final int ID = 7;
    static final String CHANNEL = "capture_service";
    static volatile boolean running;

    static boolean enabled(Context c) {
        return c.getSharedPreferences("settings", 0).getBoolean("keep_alive", true);
    }

    static void start(Context source) {
        Context c = source.getApplicationContext();
        if (!enabled(c))
            return;
        if (running) {
            update(c);
            return;
        }
        try {
            c.startForegroundService(new Intent(c, KeepAliveService.class));
        } catch (RuntimeException ex) {
            // Android 12+ may refuse a background start; the watchdog and next app open retry.
            android.util.Log.w("KharchaCapture", "Keep-alive start refused: " + ex);
        }
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, KeepAliveService.class));
    }

    /** Refreshes the summary text without restarting the service. */
    static void update(Context source) {
        Context c = source.getApplicationContext();
        if (!running || !enabled(c))
            return;
        try {
            c.getSystemService(NotificationManager.class).notify(ID, build(c));
        } catch (RuntimeException ignored) {
        }
    }

    static void channel(Context c) {
        NotificationChannel ch = new NotificationChannel(
            CHANNEL, "Background capture", NotificationManager.IMPORTANCE_MIN);
        ch.setDescription("Keeps transaction capture running. Safe to minimise.");
        ch.setShowBadge(false);
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    static Notification build(Context c) {
        channel(c);
        String text = "Watching bank, wallet & SMS alerts";
        try (Db db = new Db(c)) {
            Calendar day = Calendar.getInstance();
            day.set(Calendar.HOUR_OF_DAY, 0);
            day.set(Calendar.MINUTE, 0);
            day.set(Calendar.SECOND, 0);
            day.set(Calendar.MILLISECOND, 0);
            long spent = 0;
            for (android.content.ContentValues e :
                db.rows("SELECT * FROM entries WHERE duplicate_of=0 AND time>=?",
                    "" + day.getTimeInMillis()))
                spent += Ledger.spending(Db.s(e, "kind"), Db.n(e, "amount"), Db.n(e, "link") > 0,
                    false);
            int review = db.rows("SELECT id FROM entries WHERE verified=0 AND duplicate_of=0 AND "
                                 + "(link=0 OR id=link)")
                             .size();
            text = "Today " + Fmt.money(spent) + " spent"
                + (review > 0 ? " · " + review + " to review" : " · all reviewed");
        } catch (RuntimeException ignored) {
        }
        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, CHANNEL)
                                     .setSmallIcon(R.drawable.ic_stat)
                                     .setContentTitle(CaptureService.connected
                                             ? "Capture is on"
                                             : "Capture is reconnecting…")
                                     .setContentText(text)
                                     .setOngoing(true)
                                     .setShowWhen(false)
                                     .setColor(0xff0C8A72)
                                     .setCategory(Notification.CATEGORY_SERVICE)
                                     .setVisibility(Notification.VISIBILITY_SECRET)
                                     .setContentIntent(open);
        if (Build.VERSION.SDK_INT >= 31)
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    public void onCreate() {
        super.onCreate();
        running = true;
    }

    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!enabled(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        Notification n = build(this);
        try {
            if (Build.VERSION.SDK_INT >= 34)
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else
                startForeground(ID, n);
        } catch (RuntimeException ex) {
            android.util.Log.w("KharchaCapture", "startForeground failed: " + ex);
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            CaptureService.ensureConnection(this, false);
        } catch (RuntimeException ignored) {
        }
        return START_STICKY;
    }

    /** Swiping Kharcha out of recents: come straight back. */
    public void onTaskRemoved(Intent rootIntent) {
        scheduleRestart(this, 1500);
        super.onTaskRemoved(rootIntent);
    }

    public void onDestroy() {
        running = false;
        if (enabled(this))
            scheduleRestart(this, 5000);
        super.onDestroy();
    }

    static void scheduleRestart(Context c, long delay) {
        try {
            PendingIntent pi = PendingIntent.getForegroundService(c, 9,
                new Intent(c, KeepAliveService.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = c.getSystemService(AlarmManager.class);
            am.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delay, pi);
        } catch (RuntimeException ex) {
            android.util.Log.w("KharchaCapture", "Restart scheduling failed: " + ex);
        }
    }

    public IBinder onBind(Intent intent) {
        return null;
    }
}
