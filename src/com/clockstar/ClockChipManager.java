package com.clockstar;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.util.List;

public final class ClockChipManager {
    public static final String PREFS_NAME = "clockstar_prefs";
    public static final String KEY_MODE = "clock_mode";
    public static final String KEY_ORIG_HIDE_OA = "orig_hide_oa";
    public static final String ACTION_CHIP_DISMISSED = "com.clockstar.CHIP_DISMISSED";

    public static final String CHANNEL_ID = "clockstar_chip";
    public static final String NOTIF_TAG = "clock_sec";
    public static final int NOTIF_ID = 7701;

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static Runnable sPendingFollowUp;
    private static Runnable sPendingCompletion;

    private ClockChipManager() {}

    private static Context appContext(Context context) {
        Context app = context.getApplicationContext();
        return app != null ? app : context;
    }

    private static void runSafely(Runnable r) {
        if (r == null) return;
        try {
            r.run();
        } catch (Throwable ignored) {
        }
    }

    public static SharedPreferences getPrefs(Context context) {
        Context storageCtx =
                context.isDeviceProtectedStorage()
                        ? context
                        : context.createDeviceProtectedStorageContext();
        return storageCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context context) {
        return getPrefs(context).getInt(KEY_MODE, 1) != 0;
    }

    public static boolean isChipNotificationActive(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        try {
            StatusBarNotification[] sbns = nm.getActiveNotifications();
            if (sbns != null) {
                for (StatusBarNotification sbn : sbns) {
                    if (sbn.getId() == NOTIF_ID && NOTIF_TAG.equals(sbn.getTag())) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static NotificationChannel buildSecretChannel() {
        NotificationChannel ch =
                new NotificationChannel(CHANNEL_ID, "ClockStar", NotificationManager.IMPORTANCE_LOW);
        ch.setSound(null, null);
        ch.enableVibration(false);
        ch.setShowBadge(false);
        ch.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        return ch;
    }

    public static void ensureChannelExists(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(buildSecretChannel());
        }
    }

    public static void setEnabledAndApply(Context context, boolean enabled) {
        Context appCtx = appContext(context);
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN_HANDLER.post(() -> setEnabledAndApply(appCtx, enabled));
            return;
        }
        cancelPendingFollowUp();
        SharedPreferences prefs = getPrefs(appCtx);
        if (enabled && !prefs.contains(KEY_ORIG_HIDE_OA)) {
            int curShowOa =
                    Settings.Secure.getInt(
                            appCtx.getContentResolver(),
                            "quickstar_indicator_hide_ongoing_chip",
                            1);
            prefs.edit().putInt(KEY_ORIG_HIDE_OA, curShowOa).apply();
        }
        prefs.edit().putInt(KEY_MODE, enabled ? 1 : 0).apply();
        NotificationManager nm = appCtx.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
        }
        if (!enabled) {
            applyOnMain(appCtx, null);
        } else {
            sPendingFollowUp =
                    () -> {
                        sPendingFollowUp = null;
                        applyOnMain(appCtx, null);
                    };
            MAIN_HANDLER.postDelayed(sPendingFollowUp, 120L);
        }
    }

    private static void cancelPendingFollowUp() {
        if (sPendingFollowUp != null) {
            MAIN_HANDLER.removeCallbacks(sPendingFollowUp);
            sPendingFollowUp = null;
        }
        Runnable prev = sPendingCompletion;
        sPendingCompletion = null;
        runSafely(prev);
    }

    public static void apply(Context context) {
        apply(context, null);
    }

    public static void apply(Context context, Runnable onComplete) {
        Context appCtx = appContext(context);
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN_HANDLER.post(() -> applyOnMain(appCtx, onComplete));
            return;
        }
        applyOnMain(appCtx, onComplete);
    }

    private static void applyOnMain(Context appCtx, Runnable onComplete) {
        boolean enabled = isEnabled(appCtx);
        NotificationManager nm = appCtx.getSystemService(NotificationManager.class);
        if (nm == null) {
            runSafely(onComplete);
            return;
        }

        boolean inCall = enabled && SamsungClockPrefs.isAnyCallActive(appCtx);
        boolean wasChipActive = enabled && !inCall && isChipNotificationActive(appCtx);
        boolean secureChanged = applySecureSettings(appCtx, enabled, inCall, false);
        getPrefs(appCtx)
                .edit()
                .putString(
                        SamsungClockPrefs.KEY_LAST_SIGNATURE,
                        SamsungClockPrefs.computeStateSignature(appCtx))
                .apply();

        if (!enabled) {
            cancelPendingFollowUp();
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
            SettingsSyncJobService.cancelAll(appCtx);
            runSafely(onComplete);
            return;
        }

        ensureChannelExists(appCtx);
        SettingsSyncJobService.scheduleAll(appCtx);

        if (inCall) {
            cancelPendingFollowUp();
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
            if (SamsungClockPrefs.isOnlyAudioCallModeTearDown(appCtx)) {
                SettingsSyncJobService.scheduleCallSettleIfUnderLimit(appCtx, 650L);
            } else {
                SettingsSyncJobService.resetCallSettleRetries(appCtx);
            }
            runSafely(onComplete);
            return;
        }

        SettingsSyncJobService.resetCallSettleRetries(appCtx);
        SettingsSyncJobService.cancelCallSettleCheck(appCtx);

        SamsungClockPrefs.ClockSpec spec = SamsungClockPrefs.buildClockSpec(appCtx);
        float density = appCtx.getResources().getDisplayMetrics().density;
        boolean isRtl =
                appCtx.getResources().getConfiguration().getLayoutDirection()
                        == View.LAYOUT_DIRECTION_RTL;
        int padStartPx = Math.round(spec.padStartDp * density);
        int padEndPx = Math.round(spec.padEndDp * density);
        int padLeftPx = isRtl ? padEndPx : padStartPx;
        int padRightPx = isRtl ? padStartPx : padEndPx;

        int chipLayout =
                spec.stacked ? R.layout.chip_clock_stacked : R.layout.chip_clock_seamless;
        RemoteViews chipRv = new RemoteViews(appCtx.getPackageName(), chipLayout);
        // setMinWidth gives OngoingChipLayoutResolver the exact detached width without writing
        // static text that would flash during Now Bar reapply().
        chipRv.setInt(
                R.id.status_bar_seconds_clock,
                "setMinWidth",
                spec.minTextWidthPx + padLeftPx + padRightPx);
        chipRv.setCharSequence(R.id.status_bar_seconds_clock, "setFormat24Hour", spec.format24);
        chipRv.setCharSequence(R.id.status_bar_seconds_clock, "setFormat12Hour", spec.format12);
        chipRv.setTextColor(R.id.status_bar_seconds_clock, spec.textColor);
        chipRv.setTextViewTextSize(
                R.id.status_bar_seconds_clock, TypedValue.COMPLEX_UNIT_DIP, spec.textSizeDp);
        chipRv.setViewPadding(R.id.status_bar_seconds_clock, padLeftPx, 0, padRightPx, 0);
        chipRv.setViewLayoutMargin(
                R.id.status_bar_seconds_clock,
                RemoteViews.MARGIN_START,
                spec.startMarginDp,
                TypedValue.COMPLEX_UNIT_DIP);
        chipRv.setViewLayoutMargin(
                R.id.status_bar_seconds_clock,
                RemoteViews.MARGIN_END,
                spec.endMarginDp,
                TypedValue.COMPLEX_UNIT_DIP);

        int tapAction = SamsungClockPrefs.getTapAction(appCtx);
        PendingIntent tapPi = buildTapPendingIntent(appCtx, tapAction);
        String btnLabel =
                tapAction == SamsungClockPrefs.TAP_ACTION_CALENDAR
                        ? "Calendar"
                        : (tapAction == SamsungClockPrefs.TAP_ACTION_SETTINGS
                                ? "Settings"
                                : "Clock");
        String tapSubtitle =
                tapAction == SamsungClockPrefs.TAP_ACTION_CALENDAR
                        ? "Tap to open Calendar"
                        : (tapAction == SamsungClockPrefs.TAP_ACTION_SETTINGS
                                ? "Tap to open ClockStar"
                                : "Tap to open Clock");

        // Wakes BootReceiver immediately if the user swipes the stacked Now Bar card away.
        Intent deleteIntent =
                new Intent(appCtx, BootReceiver.class)
                        .setAction(ACTION_CHIP_DISMISSED)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        PendingIntent deletePi =
                PendingIntent.getBroadcast(
                        appCtx,
                        7702,
                        deleteIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        RemoteViews cardRv = new RemoteViews(appCtx.getPackageName(), R.layout.card_clock_expanded);
        cardRv.setCharSequence(R.id.card_live_time, "setFormat24Hour", spec.cardTime24);
        cardRv.setCharSequence(R.id.card_live_time, "setFormat12Hour", spec.cardTime12);
        cardRv.setCharSequence(R.id.card_live_date, "setFormat24Hour", spec.cardDatePattern);
        cardRv.setCharSequence(R.id.card_live_date, "setFormat12Hour", spec.cardDatePattern);
        cardRv.setTextViewText(R.id.card_open_clock_btn, btnLabel);
        cardRv.setOnClickPendingIntent(R.id.card_clock_root, tapPi);
        cardRv.setOnClickPendingIntent(R.id.card_open_clock_btn, tapPi);

        Bundle extras = new Bundle();
        extras.putInt("android.ongoingActivityNoti.style", 1);
        extras.putParcelable("android.ongoingActivityNoti.chipExpandedView", chipRv);
        extras.putParcelable("android.ongoingActivityNoti.expandedRemoteView", cardRv);
        extras.putParcelable("android.ongoingActivityNoti.subScreenExpandedRemoteView", cardRv);
        extras.putInt("android.ongoingActivityNoti.chipBgColor", spec.chipBgColor);
        extras.putString("android.ongoingActivityNoti.primaryInfo", spec.peekDateTitle);
        extras.putString("android.ongoingActivityNoti.secondaryInfo", tapSubtitle);
        extras.putBoolean("android.requestPromotedOngoing", true);

        Notification notif =
                new Notification.Builder(appCtx, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_clock_sec)
                        .setContentTitle(spec.peekDateTitle)
                        .setContentText(tapSubtitle)
                        .setGroup("INSIGNIFICANT")
                        .setGroupSummary(false)
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .setShowWhen(false)
                        .setVisibility(Notification.VISIBILITY_SECRET)
                        .setCategory(Notification.CATEGORY_STATUS)
                        .setContentIntent(tapPi)
                        .setDeleteIntent(deletePi)
                        .addExtras(extras)
                        .build();

        cancelPendingFollowUp();
        nm.notify(NOTIF_TAG, NOTIF_ID, notif);
        if (!secureChanged && wasChipActive) {
            runSafely(onComplete);
            return;
        }
        sPendingCompletion = onComplete;
        sPendingFollowUp =
                () -> {
                    sPendingFollowUp = null;
                    Runnable done = sPendingCompletion;
                    sPendingCompletion = null;
                    try {
                        if (isEnabled(appCtx) && !SamsungClockPrefs.isAnyCallActive(appCtx)) {
                            nm.notify(NOTIF_TAG, NOTIF_ID, notif);
                        }
                    } finally {
                        runSafely(done);
                    }
                };
        MAIN_HANDLER.postDelayed(sPendingFollowUp, 420L);
    }

    @SuppressWarnings("deprecation")
    private static PendingIntent buildTapPendingIntent(Context context, int tapAction) {
        Intent intent = buildTapActionIntent(context, tapAction);
        int balMode =
                android.os.Build.VERSION.SDK_INT >= 36
                        ? ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                        : ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED;
        Bundle options =
                ActivityOptions.makeBasic()
                        .setPendingIntentCreatorBackgroundActivityStartMode(balMode)
                        .toBundle();
        return PendingIntent.getActivity(
                context,
                7710 + tapAction,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE,
                options);
    }

    public static Intent buildTapActionIntent(Context context, int tapAction) {
        if (tapAction == SamsungClockPrefs.TAP_ACTION_SETTINGS) {
            return new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        }
        if (tapAction == SamsungClockPrefs.TAP_ACTION_CALENDAR) {
            return buildOpenCalendarIntent(context);
        }
        return buildOpenClockIntent(context);
    }

    public static Intent buildOpenCalendarIntent(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageManager.ResolveInfoFlags flags =
                    PackageManager.ResolveInfoFlags.of(
                            PackageManager.MATCH_DIRECT_BOOT_AWARE
                                    | PackageManager.MATCH_DIRECT_BOOT_UNAWARE);

            for (String pkg :
                    new String[] {
                        "com.samsung.android.calendar", "com.google.android.calendar"
                    }) {
                Intent launcher =
                        new Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_LAUNCHER)
                                .setPackage(pkg);
                List<ResolveInfo> matches = pm.queryIntentActivities(launcher, flags);
                if (!matches.isEmpty() && matches.get(0).activityInfo != null) {
                    ActivityInfo ai = matches.get(0).activityInfo;
                    return new Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_LAUNCHER)
                            .setComponent(new ComponentName(ai.packageName, ai.name))
                            .addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                }
            }

            Intent selector =
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR);
            List<ResolveInfo> calMatches = pm.queryIntentActivities(selector, flags);
            if (!calMatches.isEmpty() && calMatches.get(0).activityInfo != null) {
                ActivityInfo ai = calMatches.get(0).activityInfo;
                return new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setComponent(new ComponentName(ai.packageName, ai.name))
                        .addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK
                                        | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            }
            return selector.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        } catch (Throwable ignored) {
        }
        return new Intent(Settings.ACTION_DATE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static Intent buildOpenClockIntent(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageManager.ResolveInfoFlags flags =
                    PackageManager.ResolveInfoFlags.of(
                            PackageManager.MATCH_DIRECT_BOOT_AWARE
                                    | PackageManager.MATCH_DIRECT_BOOT_UNAWARE);

            for (String pkg :
                    new String[] {
                        "com.sec.android.app.clockpackage", "com.google.android.deskclock"
                    }) {
                Intent launcher =
                        new Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_LAUNCHER)
                                .setPackage(pkg);
                List<ResolveInfo> matches = pm.queryIntentActivities(launcher, flags);
                if (!matches.isEmpty() && matches.get(0).activityInfo != null) {
                    ActivityInfo ai = matches.get(0).activityInfo;
                    return new Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_LAUNCHER)
                            .setComponent(new ComponentName(ai.packageName, ai.name))
                            .addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                                            | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                }
            }

            Intent alarms = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            List<ResolveInfo> alarmMatches = pm.queryIntentActivities(alarms, flags);
            if (!alarmMatches.isEmpty() && alarmMatches.get(0).activityInfo != null) {
                ActivityInfo ai = alarmMatches.get(0).activityInfo;
                return new Intent(AlarmClock.ACTION_SHOW_ALARMS)
                        .setComponent(new ComponentName(ai.packageName, ai.name))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            }
        } catch (Throwable ignored) {
        }
        return new Intent(Settings.ACTION_DATE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static void restoreStockAndPrepareUninstall(Context context) {
        Context appCtx = appContext(context);
        if (Looper.myLooper() == Looper.getMainLooper()) {
            cancelPendingFollowUp();
        } else {
            MAIN_HANDLER.post(ClockChipManager::cancelPendingFollowUp);
        }
        SharedPreferences prefs = getPrefs(appCtx);
        prefs.edit().putInt(KEY_MODE, 0).apply();
        applySecureSettings(appCtx, false, false, true);
        SettingsSyncJobService.cancelAll(appCtx);
        NotificationManager nm = appCtx.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
        }
    }

    private static boolean putSecureIntIfChanged(ContentResolver cr, String key, int value) {
        if (Settings.Secure.getInt(cr, key, Integer.MIN_VALUE) == value) return false;
        return Settings.Secure.putInt(cr, key, value);
    }

    private static boolean applySecureSettings(
            Context context, boolean enabled, boolean inCall, boolean forceRestore) {
        if (!SamsungClockPrefs.hasWriteSecureSettings(context)) return false;
        boolean changed = false;
        try {
            ContentResolver cr = context.getContentResolver();
            SharedPreferences prefs = getPrefs(context);

            if (!enabled) {
                changed |= SamsungClockPrefs.restoreOriginalClockState(context);
                if (prefs.contains(KEY_ORIG_HIDE_OA)) {
                    changed |=
                            putSecureIntIfChanged(
                                    cr,
                                    "quickstar_indicator_hide_ongoing_chip",
                                    prefs.getInt(KEY_ORIG_HIDE_OA, 1));
                    changed |= putSecureIntIfChanged(cr, "enable_notification_nowbar_test", 0);
                    prefs.edit().remove(KEY_ORIG_HIDE_OA).apply();
                } else if (forceRestore) {
                    changed |= putSecureIntIfChanged(cr, "enable_notification_nowbar_test", 0);
                }
            } else {
                if (!prefs.contains(KEY_ORIG_HIDE_OA)) {
                    int curShowOa =
                            Settings.Secure.getInt(cr, "quickstar_indicator_hide_ongoing_chip", 1);
                    prefs.edit().putInt(KEY_ORIG_HIDE_OA, curShowOa).apply();
                }
                changed |= SamsungClockPrefs.applyClockVisibilityTokens(context, !inCall);
                changed |= putSecureIntIfChanged(cr, "quickstar_indicator_hide_ongoing_chip", 1);
                changed |= putSecureIntIfChanged(cr, "enable_notification_nowbar_test", 1);
            }
        } catch (Exception ignored) {
        }
        return changed;
    }
}
