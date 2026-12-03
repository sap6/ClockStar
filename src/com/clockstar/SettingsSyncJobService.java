package com.clockstar;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.net.Uri;
import android.provider.Settings;

public final class SettingsSyncJobService extends JobService {
    public static final int JOB_CONTENT_SYNC = 7710;
    public static final int JOB_PERIODIC_RENEW = 7711;
    public static final int JOB_BOOT_REVERIFY = 7712;
    public static final int JOB_12H_WIDTH_TICK = 7713;
    public static final int JOB_CALL_SETTLE = 7714;

    private static final int MAX_CALL_SETTLE_RETRIES = 6;
    private static final long PERIODIC_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final long PERIODIC_FLEX_MS = 2L * 60L * 60L * 1000L;

    private static final Uri[] WATCHED_URIS = {
        Settings.Secure.getUriFor("icon_blacklist"),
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
            boolean inCall = SamsungClockPrefs.isAnyCallActive(app);
            String sig = SamsungClockPrefs.computeStateSignature(app);
            String last =
                    ClockChipManager.getPrefs(app)
                            .getString(SamsungClockPrefs.KEY_LAST_SIGNATURE, "");
            if (sig.equals(last)
                    && SamsungClockPrefs.isSecureStateHealthy(app, inCall)
                    && (inCall || ClockChipManager.isChipNotificationActive(app))) {
                scheduleContentSync(app);
                if (SamsungClockPrefs.isOnlyAudioCallModeTearDown(app)) {
                    scheduleCallSettleIfUnderLimit(app, 650L);
                }
                scheduleClockBoundaryIfNeeded(app);
                return false;
            }
        }

        ClockChipManager.apply(
                app,
                () -> {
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
            scheduleContentSync(app);
        }
        return false;
    }

    public static void scheduleAll(Context context) {
        if (!ClockChipManager.isEnabled(context)) {
            cancelAll(context);
            return;
        }
        scheduleContentSync(context);
        schedulePeriodicRenewIfNeeded(context);
        scheduleClockBoundaryIfNeeded(context);
    }

    public static void scheduleBootReverify(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js == null) return;
        js.schedule(
                jobBuilder(context, JOB_BOOT_REVERIFY)
                        .setMinimumLatency(3500L)
                        .setOverrideDeadline(5500L)
                        .build());
    }

    public static void scheduleContentSync(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js == null) return;
        JobInfo.Builder b = jobBuilder(context, JOB_CONTENT_SYNC);
        int flag = JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS;
        for (Uri uri : WATCHED_URIS) {
            b.addTriggerContentUri(new JobInfo.TriggerContentUri(uri, flag));
        }
        js.schedule(b.setTriggerContentUpdateDelay(40L).setTriggerContentMaxDelay(150L).build());
    }

    private static void schedulePeriodicRenewIfNeeded(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(JOB_PERIODIC_RENEW) != null) return;
        // Renew every 24h before Android's PT72H promoted-ongoing timeout.
        js.schedule(
                jobBuilder(context, JOB_PERIODIC_RENEW)
                        .setPeriodic(PERIODIC_INTERVAL_MS, PERIODIC_FLEX_MS)
                        .setPersisted(true)
                        .build());
    }

    public static void scheduleClockBoundaryIfNeeded(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js == null) return;
        if (!ClockChipManager.isEnabled(context)) {
            js.cancel(JOB_12H_WIDTH_TICK);
            return;
        }
        long delayMs =
                SamsungClockPrefs.computeMillisUntilNextClockBoundary(
                        SamsungClockPrefs.is24Hour(context));
        js.schedule(
                jobBuilder(context, JOB_12H_WIDTH_TICK)
                        .setMinimumLatency(delayMs)
                        .setOverrideDeadline(delayMs + 2500L)
                        .build());
    }

    public static void resetCallSettleRetries(Context context) {
        ClockChipManager.getPrefs(context)
                .edit()
                .putInt(SamsungClockPrefs.KEY_CALL_SETTLE_RETRIES, 0)
                .apply();
    }

    public static void scheduleCallSettleIfUnderLimit(Context context, long delayMs) {
        int retries =
                ClockChipManager.getPrefs(context)
                        .getInt(SamsungClockPrefs.KEY_CALL_SETTLE_RETRIES, 0);
        if (retries >= MAX_CALL_SETTLE_RETRIES) return;
        ClockChipManager.getPrefs(context)
                .edit()
                .putInt(SamsungClockPrefs.KEY_CALL_SETTLE_RETRIES, retries + 1)
                .apply();
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js == null) return;
        js.schedule(
                jobBuilder(context, JOB_CALL_SETTLE)
                        .setMinimumLatency(delayMs)
                        .setOverrideDeadline(delayMs + 750L)
                        .build());
    }

    public static void cancelCallSettleCheck(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js != null) js.cancel(JOB_CALL_SETTLE);
    }

    public static void cancelAll(Context context) {
        JobScheduler js = context.getSystemService(JobScheduler.class);
        if (js == null) return;
        for (int id :
                new int[] {
                    JOB_CONTENT_SYNC,
                    JOB_PERIODIC_RENEW,
                    JOB_BOOT_REVERIFY,
                    JOB_12H_WIDTH_TICK,
                    JOB_CALL_SETTLE
                }) {
            js.cancel(id);
        }
    }

    private static JobInfo.Builder jobBuilder(Context context, int jobId) {
        return new JobInfo.Builder(jobId, new ComponentName(context, SettingsSyncJobService.class));
    }
}
