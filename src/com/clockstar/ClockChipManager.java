package com.clockstar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

public final class ClockChipManager {
    public static final String PREFS_NAME = "clockstar_prefs";
    public static final String KEY_MODE = "clock_mode";
    public static final String KEY_ORIG_HIDE_OA = "orig_hide_oa";
    public static final String ACTION_CHIP_DISMISSED = "com.clockstar.CHIP_DISMISSED";

    public static final String CHANNEL_ID = "clockstar_chip";
    public static final String NOTIF_TAG = "clock_sec";
    public static final int NOTIF_ID = 7701;

    private static Handler sMainHandler;
    private static Runnable sPendingFollowUp;
    private static Runnable sPendingCompletion;

    private ClockChipManager() {}

    private static Handler mainHandler() {
        if (sMainHandler == null) {
            sMainHandler = new Handler(Looper.getMainLooper());
        }
        return sMainHandler;
    }

    public static SharedPreferences getPrefs(Context context) {
        return context.createDeviceProtectedStorageContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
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
                new NotificationChannel(
                        CHANNEL_ID, "Status Bar ClockStar", NotificationManager.IMPORTANCE_LOW);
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
        SharedPreferences prefs = getPrefs(context);
        if (!prefs.contains(KEY_ORIG_HIDE_OA)) {
            int curShowOa =
                    Settings.Secure.getInt(
                            context.getContentResolver(),
                            "quickstar_indicator_hide_ongoing_chip",
                            1);
            prefs.edit().putInt(KEY_ORIG_HIDE_OA, curShowOa).apply();
        }
        prefs.edit().putInt(KEY_MODE, enabled ? 1 : 0).apply();
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
        }
        if (!enabled) {
            apply(context, null);
        } else {
            mainHandler().postDelayed(() -> apply(context, null), 120L);
        }
    }

    private static void cancelPendingFollowUp() {
        if (sPendingFollowUp != null && sMainHandler != null) {
            sMainHandler.removeCallbacks(sPendingFollowUp);
            sPendingFollowUp = null;
        }
        Runnable prev = sPendingCompletion;
        sPendingCompletion = null;
        if (prev != null) prev.run();
    }

    public static void apply(Context context) {
        apply(context, null);
    }

    public static void apply(Context context, Runnable onComplete) {
        boolean enabled = isEnabled(context);
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) {
            if (onComplete != null) onComplete.run();
            return;
        }

        boolean inCall = enabled && SamsungClockPrefs.isAnyCallActive(context);
        applySecureSettings(context, enabled, inCall);
        getPrefs(context)
                .edit()
                .putString(
                        SamsungClockPrefs.KEY_LAST_SIGNATURE,
                        SamsungClockPrefs.computeStateSignature(context))
                .apply();

        if (!enabled) {
            cancelPendingFollowUp();
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
            SettingsSyncJobService.cancelAll(context);
            if (onComplete != null) onComplete.run();
            return;
        }

        ensureChannelExists(context);
        SettingsSyncJobService.scheduleAll(context);

        if (inCall) {
            cancelPendingFollowUp();
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
            if (SamsungClockPrefs.isOnlyAudioCallModeTearDown(context)) {
                SettingsSyncJobService.scheduleCallSettleIfUnderLimit(context, 650L);
            } else {
                SettingsSyncJobService.resetCallSettleRetries(context);
            }
            if (onComplete != null) onComplete.run();
            return;
        }

        SettingsSyncJobService.resetCallSettleRetries(context);
        SettingsSyncJobService.cancelCallSettleCheck(context);

        SamsungClockPrefs.ClockSpec spec = SamsungClockPrefs.buildClockSpec(context);
        float density = context.getResources().getDisplayMetrics().density;
        boolean isRtl =
                context.getResources().getConfiguration().getLayoutDirection()
                        == View.LAYOUT_DIRECTION_RTL;
        int padStartPx = Math.round(spec.padStartDp * density);
        int padEndPx = Math.round(spec.padEndDp * density);
        int padLeftPx = isRtl ? padEndPx : padStartPx;
        int padRightPx = isRtl ? padStartPx : padEndPx;

        RemoteViews chipRv = new RemoteViews(context.getPackageName(), R.layout.chip_clock_seamless);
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

        Intent tapIntent =
                new Intent(AlarmClock.ACTION_SHOW_ALARMS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tapPi =
                PendingIntent.getActivity(
                        context,
                        0,
                        tapIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // Wakes BootReceiver immediately if the user swipes the stacked Now Bar card away.
        Intent deleteIntent =
                new Intent(context, BootReceiver.class)
                        .setAction(ACTION_CHIP_DISMISSED)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
        PendingIntent deletePi =
                PendingIntent.getBroadcast(
                        context,
                        7702,
                        deleteIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        RemoteViews cardRv = new RemoteViews(context.getPackageName(), R.layout.card_clock_expanded);
        cardRv.setCharSequence(R.id.card_live_time, "setFormat24Hour", spec.cardTime24);
        cardRv.setCharSequence(R.id.card_live_time, "setFormat12Hour", spec.cardTime12);
        cardRv.setCharSequence(R.id.card_live_date, "setFormat24Hour", spec.cardDatePattern);
        cardRv.setCharSequence(R.id.card_live_date, "setFormat12Hour", spec.cardDatePattern);
        cardRv.setOnClickPendingIntent(R.id.card_clock_root, tapPi);
        cardRv.setOnClickPendingIntent(R.id.card_open_clock_btn, tapPi);

        Bundle extras = new Bundle();
        extras.putInt("android.ongoingActivityNoti.style", 1);
        extras.putParcelable("android.ongoingActivityNoti.chipExpandedView", chipRv);
        extras.putParcelable("android.ongoingActivityNoti.expandedRemoteView", cardRv);
        extras.putParcelable("android.ongoingActivityNoti.subScreenExpandedRemoteView", cardRv);
        extras.putInt("android.ongoingActivityNoti.chipBgColor", 0x00000000);
        extras.putString("android.ongoingActivityNoti.primaryInfo", spec.peekDateTitle);
        extras.putString("android.ongoingActivityNoti.secondaryInfo", "Tap to open Clock");
        extras.putBoolean("android.requestPromotedOngoing", true);

        Notification notif =
                new Notification.Builder(context, CHANNEL_ID)
                        .setSmallIcon(R.drawable.ic_clock_sec)
                        .setContentTitle(spec.peekDateTitle)
                        .setContentText("Tap to open Clock")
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
        sPendingCompletion = onComplete;
        nm.cancel(NOTIF_ID);
        nm.notify(NOTIF_TAG, NOTIF_ID, notif);
        sPendingFollowUp =
                () -> {
                    sPendingFollowUp = null;
                    Runnable done = sPendingCompletion;
                    sPendingCompletion = null;
                    try {
                        if (isEnabled(context) && !SamsungClockPrefs.isAnyCallActive(context)) {
                            nm.notify(NOTIF_TAG, NOTIF_ID, notif);
                        }
                    } finally {
                        if (done != null) done.run();
                    }
                };
        mainHandler().postDelayed(sPendingFollowUp, 420L);
    }

    public static void restoreStockAndPrepareUninstall(Context context) {
        SharedPreferences prefs = getPrefs(context);
        prefs.edit().putInt(KEY_MODE, 0).apply();
        applySecureSettings(context, false, false);
        SettingsSyncJobService.cancelAll(context);
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
        }
    }

    private static void applySecureSettings(Context context, boolean enabled, boolean inCall) {
        if (!SamsungClockPrefs.hasWriteSecureSettings(context)) return;
        try {
            ContentResolver cr = context.getContentResolver();
            SharedPreferences prefs = getPrefs(context);
            if (!prefs.contains(KEY_ORIG_HIDE_OA)) {
                int curShowOa =
                        Settings.Secure.getInt(cr, "quickstar_indicator_hide_ongoing_chip", 1);
                prefs.edit().putInt(KEY_ORIG_HIDE_OA, curShowOa).apply();
            }

            if (!enabled) {
                SamsungClockPrefs.restoreOriginalClockState(context);
                Settings.Secure.putInt(
                        cr,
                        "quickstar_indicator_hide_ongoing_chip",
                        prefs.getInt(KEY_ORIG_HIDE_OA, 1));
                Settings.Secure.putInt(cr, "enable_notification_nowbar_test", 0);
                prefs.edit().remove(KEY_ORIG_HIDE_OA).apply();
            } else {
                SamsungClockPrefs.applyClockVisibilityTokens(context, !inCall);
                Settings.Secure.putInt(cr, "quickstar_indicator_hide_ongoing_chip", 1);
                Settings.Secure.putInt(cr, "enable_notification_nowbar_test", 1);
            }
        } catch (Exception ignored) {
        }
    }
}
