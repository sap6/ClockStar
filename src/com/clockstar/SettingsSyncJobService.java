package com.clockstar;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.text.format.DateFormat;

public final class SettingsSyncJobService extends JobService {
    public static final int JOB_CONTENT_SYNC = 7710;
    public static final int JOB_PERIODIC_RENEW = 7711;
    public static final int JOB_BOOT_REVERIFY = 7712;
    public static final int JOB_12H_WIDTH_TICK = 7713;
    public static final int JOB_CALL_SETTLE = 7714;

    private static final int MAX_CALL_SETTLE_RETRIES = 6;
    private static final long PERIODIC_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final long PERIODIC_FLEX_MS = 2L * 60L * 60L * 1000L;
    private static final int[] ALL_JOBS = {
        JOB_CONTENT_SYNC, JOB_PERIODIC_RENEW, JOB_BOOT_REVERIFY, JOB_12H_WIDTH_TICK, JOB_CALL_SETTLE
    };
    private static final Uri[] WATCHED_URIS = {
        Settings.Secure.getUriFor("icon_blacklist"),
        Settings.Secure.getUriFor("quickstar_indicator_hide_ongoing_chip"),
        Settings.Secure.getUriFor("theme_customization_overlay_packages"),
        Settings.Global.getUriFor("quickstar_indicator_clock_date_format"),
        Settings.System.getUriFor("time_12_24"),
        Settings.System.getUriFor("status_bar_show_date"),
        Settings.System.getUriFor("display_night_theme"),
        Settings.System.getUriFor("mic_mode_enable"),
        Settings.System.getUriFor("mic_mode_wificall"),
        Settings.System.getUriFor("mic_mode_package"),
        Settings.System.getUriFor("voip_translator_enable")
    };

    @Override
    public boolean onStartJob(JobParameters params) {
        Context app = getApplicationContext();
        if (!ClockChipManager.isEnabled(app)) {
            cancelAll(app);
            return false;
        }
        if (params.getJobId() == JOB_CONTENT_SYNC) {
            int callState = SamsungClockPrefs.readCallState(app);
            if (ClockChipManager.isStateSynced(app, callState != SamsungClockPrefs.CALL_NONE)) {
                JobScheduler js = app.getSystemService(JobScheduler.class);
                if (js != null) {
                    boolean fixedWidth = DateFormat.is24HourFormat(app)
                            || ClockChipManager.getPrefs(app).getBoolean(SamsungClockPrefs.KEY_LEADING_ZERO_12H, false);
                    scheduleContentSync(app, js);
                    scheduleClockBoundary(app, js, fixedWidth);
                }
                if (callState == SamsungClockPrefs.CALL_AUDIO_ONLY) {
                    scheduleCallSettleIfUnderLimit(app, 650L);
                }
                return false;
            }
        }
        ClockChipManager.apply(app, () -> {
            try {
                jobFinished(params, false);
            } catch (Throwable ignored) {
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        Context app = getApplicationContext();
        if (params.getJobId() == JOB_CONTENT_SYNC && ClockChipManager.isEnabled(app)) {
            JobScheduler js = app.getSystemService(JobScheduler.class);
            if (js != null) scheduleContentSync(app, js);
        }
        return false;
    }

    public static void scheduleAll(Context c, boolean fixedWidthHours) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null) return;
        scheduleContentSync(c, js);
        if (js.getPendingJob(JOB_PERIODIC_RENEW) == null) {
            js.schedule(jobBuilder(c, JOB_PERIODIC_RENEW)
                    .setPeriodic(PERIODIC_INTERVAL_MS, PERIODIC_FLEX_MS)
                    .setPersisted(true)
                    .build());
        }
        scheduleClockBoundary(c, js, fixedWidthHours);
    }

    public static void scheduleBootReverify(Context c) {
        scheduleDelayed(c, JOB_BOOT_REVERIFY, 3500L);
    }

    private static void scheduleContentSync(Context c, JobScheduler js) {
        JobInfo.Builder b = jobBuilder(c, JOB_CONTENT_SYNC);
        for (Uri uri : WATCHED_URIS) {
            b.addTriggerContentUri(new JobInfo.TriggerContentUri(
                    uri, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS));
        }
        js.schedule(b.setTriggerContentUpdateDelay(40L).setTriggerContentMaxDelay(150L).build());
    }

    private static void scheduleClockBoundary(Context c, JobScheduler js, boolean fixedWidthHours) {
        scheduleDelayed(c, js, JOB_12H_WIDTH_TICK, SamsungClockPrefs.computeMillisUntilNextClockBoundary(fixedWidthHours));
    }

    public static void resetCallSettleRetries(Context c) {
        SharedPreferences p = ClockChipManager.getPrefs(c);
        if (p.getInt(SamsungClockPrefs.KEY_CALL_SETTLE_RETRIES, 0) != 0) {
            p.edit().putInt(SamsungClockPrefs.KEY_CALL_SETTLE_RETRIES, 0).apply();
        }
    }

    public static void scheduleCallSettleIfUnderLimit(Context c, long delayMs) {
        SharedPreferences p = ClockChipManager.getPrefs(c);
        int retries = p.getInt(SamsungClockPrefs.KEY_CALL_SETTLE_RETRIES, 0);
        if (retries >= MAX_CALL_SETTLE_RETRIES) return;
        p.edit().putInt(SamsungClockPrefs.KEY_CALL_SETTLE_RETRIES, retries + 1).apply();
        scheduleDelayed(c, JOB_CALL_SETTLE, delayMs);
    }

    public static void cancelCallSettleCheck(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null && js.getPendingJob(JOB_CALL_SETTLE) != null) js.cancel(JOB_CALL_SETTLE);
    }

    public static void cancelAll(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) {
            for (int id : ALL_JOBS) js.cancel(id);
        }
    }

    private static void scheduleDelayed(Context c, int jobId, long minMs) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) scheduleDelayed(c, js, jobId, minMs);
    }

    private static void scheduleDelayed(Context c, JobScheduler js, int jobId, long minMs) {
        js.schedule(jobBuilder(c, jobId).setMinimumLatency(minMs).build());
    }

    private static JobInfo.Builder jobBuilder(Context c, int jobId) {
        return new JobInfo.Builder(jobId, new ComponentName(c, SettingsSyncJobService.class));
    }
}
