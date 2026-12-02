package com.dharay.kharcha;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;

/** Optional inexact daily review reminder; no exact alarms or network dependency. */
public class ReviewReminder extends JobService {
    public static void schedule(Context c, boolean enabled) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (!enabled) {
            scheduler.cancel(41);
            return;
        }
        scheduler.schedule(new JobInfo.Builder(41, new ComponentName(c, ReviewReminder.class))
                .setPeriodic(24 * 60 * 60 * 1000L, 4 * 60 * 60 * 1000L)
                .setPersisted(true)
                .build());
    }
    public boolean onStartJob(JobParameters p) {
        if (!getSharedPreferences("settings", 0).getBoolean("reminders", false))
            return false;
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED)
            return false;
        try (Db db = new Db(this)) {
            int count = db.rows("SELECT id FROM entries WHERE verified=0 AND duplicate_of=0 AND "
                                + "(link=0 OR id=link)")
                            .size();
            int unknown = db.rows("SELECT id FROM evidence WHERE entry_id=0").size();
            if (count + unknown == 0)
                return false;
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(
                "review", "Daily review", NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent intent = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).putExtra("open_review", true),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new Notification.Builder(this, "review")
                                            .setSmallIcon(R.drawable.ic_stat)
                                            .setContentTitle("Your Kharcha review")
                                            .setContentText(count + " entries and " + unknown
                                                + " unparsed alerts need a look.")
                                            .setContentIntent(intent)
                                            .setAutoCancel(true)
                                            .setVisibility(Notification.VISIBILITY_PRIVATE)
                                            .build();
            manager.notify(41, notification);
        }
        return false;
    }
    public boolean onStopJob(JobParameters p) {
        return true;
    }
}
