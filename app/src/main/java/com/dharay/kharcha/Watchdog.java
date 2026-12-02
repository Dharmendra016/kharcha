package com.dharay.kharcha;

import android.app.job.*;
import android.content.*;

/**
 * Periodic safety net: every ~15 minutes Android wakes this job, which re-binds the notification
 * listener and restarts the keep-alive service if the system or a task killer stopped them.
 */
public class Watchdog extends JobService {
    static final int JOB = 42;

    static void schedule(Context c) {
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(JOB) != null)
            return;
        scheduler.schedule(new JobInfo.Builder(JOB, new ComponentName(c, Watchdog.class))
                               .setPeriodic(15 * 60 * 1000L)
                               .setPersisted(true)
                               .build());
    }

    static void revive(Context c) {
        try {
            CaptureService.ensureConnection(c, false);
        } catch (RuntimeException ignored) {
        }
        KeepAliveService.start(c);
        schedule(c);
    }

    public boolean onStartJob(JobParameters p) {
        revive(this);
        return false;
    }

    public boolean onStopJob(JobParameters p) {
        return true;
    }

    /** Boot, app update and MIUI quick-boot all bring capture back without opening the app. */
    public static class Boot extends BroadcastReceiver {
        public void onReceive(Context c, Intent i) {
            revive(c);
            ReviewReminder.schedule(
                c, c.getSharedPreferences("settings", 0).getBoolean("reminders", false));
        }
    }
}
