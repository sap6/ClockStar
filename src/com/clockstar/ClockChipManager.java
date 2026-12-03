package com.clockstar;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.util.LinkedHashSet;

public final class ClockChipManager {
    public static final String PREFS_NAME = "clockstar_prefs";
    public static final String KEY_MODE = "clock_mode";
    public static final String KEY_ORIG_HIDE_OA = "orig_hide_oa";
    public static final String ACTION_CHIP_DISMISSED = "com.clockstar.CHIP_DISMISSED";

    public static final String CHANNEL_ID = "clockstar_chip";
    public static final String NOTIF_TAG = "clock_sec";
    public static final int NOTIF_ID = 7701;

    private static final String[] TAP_BTN_LABELS = {"Clock", "Calendar", "Settings"};
    private static final String[] TAP_SUBTITLES = {
        "Tap to open Clock", "Tap to open Calendar", "Tap to open ClockStar"
    };

    private static Handler sMainHandler;
    private static Runnable sPendingFollowUp;
    private static Runnable sPendingCompletion;

    private ClockChipManager() {}

    private static Handler mainHandler() {
        if (sMainHandler == null) sMainHandler = new Handler(Looper.getMainLooper());
        return sMainHandler;
    }

    private static Context appContext(Context c) {
        Context app = c.getApplicationContext();
        return app != null ? app : c;
    }

    private static void runSafely(Runnable r) {
        if (r == null) return;
        try {
            r.run();
        } catch (Throwable ignored) {
        }
    }

    public static SharedPreferences getPrefs(Context c) {
        Context storage = c.isDeviceProtectedStorage() ? c : c.createDeviceProtectedStorageContext();
        return storage.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context c) {
        return getPrefs(c).getInt(KEY_MODE, 1) != 0;
    }

    public static boolean isStateSynced(Context c, boolean inCall) {
        SharedPreferences p = getPrefs(c);
        LinkedHashSet<String> tokens = SamsungClockPrefs.readBlacklistTokens(c.getContentResolver());
        String sig = SamsungClockPrefs.computeStateSignature(
                SamsungClockPrefs.readState(c, p, tokens, inCall));
        return isStateSynced(c, p, tokens, sig, inCall);
    }

    static boolean isStateSynced(
            Context c, SharedPreferences p, LinkedHashSet<String> tokens, String sig, boolean inCall) {
        return sig.equals(p.getString(SamsungClockPrefs.KEY_LAST_SIGNATURE, ""))
                && SamsungClockPrefs.isSecureStateHealthy(c, inCall, tokens)
                && (inCall || isChipNotificationActive(c));
    }

    private static boolean isChipNotificationActive(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return false;
        try {
            StatusBarNotification[] sbns = nm.getActiveNotifications();
            if (sbns != null) {
                for (StatusBarNotification sbn : sbns) {
                    if (sbn.getId() == NOTIF_ID && NOTIF_TAG.equals(sbn.getTag())) return true;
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

    public static void ensureChannelExists(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(buildSecretChannel());
        }
    }

    public static void setEnabledAndApply(Context c, boolean enabled) {
        Context appCtx = appContext(c);
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler().post(() -> setEnabledAndApply(appCtx, enabled));
            return;
        }
        cancelPendingFollowUp();
        getPrefs(appCtx).edit().putInt(KEY_MODE, enabled ? 1 : 0).apply();
        cancelChipNotifications(appCtx.getSystemService(NotificationManager.class));
        if (!enabled) {
            applyOnMain(appCtx, null);
        } else {
            sPendingFollowUp = () -> {
                sPendingFollowUp = null;
                applyOnMain(appCtx, null);
            };
            mainHandler().postDelayed(sPendingFollowUp, 120L);
        }
    }

    private static void cancelPendingFollowUp() {
        if (sPendingFollowUp != null && sMainHandler != null) {
            sMainHandler.removeCallbacks(sPendingFollowUp);
            sPendingFollowUp = null;
        }
        Runnable prev = sPendingCompletion;
        sPendingCompletion = null;
        runSafely(prev);
    }

    private static void cancelChipNotifications(NotificationManager nm) {
        if (nm != null) {
            nm.cancel(NOTIF_ID);
            nm.cancel(NOTIF_TAG, NOTIF_ID);
        }
    }

    public static void apply(Context c) {
        apply(c, null);
    }

    public static void apply(Context c, Runnable onComplete) {
        Context appCtx = appContext(c);
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler().post(() -> applyOnMain(appCtx, onComplete));
            return;
        }
        applyOnMain(appCtx, onComplete);
    }

    private static void applyOnMain(Context appCtx, Runnable onComplete) {
        SharedPreferences prefs = getPrefs(appCtx);
        boolean enabled = prefs.getInt(KEY_MODE, 1) != 0;
        NotificationManager nm = appCtx.getSystemService(NotificationManager.class);
        if (nm == null) {
            runSafely(onComplete);
            return;
        }

        LinkedHashSet<String> tokens = SamsungClockPrefs.readBlacklistTokens(appCtx.getContentResolver());
        if (!enabled) {
            applySecureSettings(appCtx, prefs, tokens, false, false, false);
            cancelPendingFollowUp();
            cancelChipNotifications(nm);
            SettingsSyncJobService.cancelAll(appCtx);
            runSafely(onComplete);
            return;
        }

        int callState = SamsungClockPrefs.readCallState(appCtx);
        boolean inCall = callState != SamsungClockPrefs.CALL_NONE;
        boolean wasChipActive = !inCall && isChipNotificationActive(appCtx);
        boolean secureChanged = applySecureSettings(appCtx, prefs, tokens, true, inCall, false);
        SamsungClockPrefs.ClockState state = SamsungClockPrefs.readState(appCtx, prefs, tokens, inCall);
        String sig = SamsungClockPrefs.computeStateSignature(state);
        if (!sig.equals(prefs.getString(SamsungClockPrefs.KEY_LAST_SIGNATURE, ""))) {
            prefs.edit().putString(SamsungClockPrefs.KEY_LAST_SIGNATURE, sig).apply();
        }

        ensureChannelExists(appCtx);
        SettingsSyncJobService.scheduleAll(appCtx, state.fixedWidthHours());

        if (inCall) {
            cancelPendingFollowUp();
            cancelChipNotifications(nm);
            if (callState == SamsungClockPrefs.CALL_AUDIO_ONLY) {
                SettingsSyncJobService.scheduleCallSettleIfUnderLimit(appCtx, 650L);
            } else {
                SettingsSyncJobService.resetCallSettleRetries(appCtx);
            }
            runSafely(onComplete);
            return;
        }

        SettingsSyncJobService.resetCallSettleRetries(appCtx);
        SettingsSyncJobService.cancelCallSettleCheck(appCtx);

        SamsungClockPrefs.ClockSpec spec = SamsungClockPrefs.buildClockSpec(appCtx, state);
        float density = appCtx.getResources().getDisplayMetrics().density;
        int padStartPx = Math.round(spec.padStartDp() * density);
        int padEndPx = Math.round(spec.padEndDp() * density);
        int padLeftPx = state.isRtl() ? padEndPx : padStartPx;
        int padRightPx = state.isRtl() ? padStartPx : padEndPx;

        RemoteViews chipRv = new RemoteViews(appCtx.getPackageName(), R.layout.chip_clock_seamless);
        int padBottomPx = spec.stacked() ? Math.round(density) : 0;
        chipRv.setViewPadding(R.id.status_bar_clock_container, padLeftPx, 0, padRightPx, padBottomPx);
        chipRv.setViewLayoutMargin(R.id.status_bar_clock_container, RemoteViews.MARGIN_START, spec.startMarginDp(), TypedValue.COMPLEX_UNIT_DIP);
        chipRv.setViewLayoutMargin(R.id.status_bar_clock_container, RemoteViews.MARGIN_END, spec.endMarginDp(), TypedValue.COMPLEX_UNIT_DIP);
        // setMinWidth gives OngoingChipLayoutResolver the detached width without static text.
        chipRv.setInt(R.id.status_bar_seconds_clock, "setMinWidth", spec.minTextWidthPx());
        chipRv.setCharSequence(R.id.status_bar_seconds_clock, "setFormat24Hour", spec.format24());
        chipRv.setCharSequence(R.id.status_bar_seconds_clock, "setFormat12Hour", spec.format12());
        chipRv.setTextColor(R.id.status_bar_seconds_clock, spec.textColor());
        chipRv.setTextViewTextSize(R.id.status_bar_seconds_clock, TypedValue.COMPLEX_UNIT_DIP, spec.textSizeDp());
        chipRv.setViewVisibility(R.id.status_bar_clock_line2, spec.stacked() ? View.VISIBLE : View.GONE);
        chipRv.setCharSequence(R.id.status_bar_clock_line2, "setFormat24Hour", spec.line2Format24());
        chipRv.setCharSequence(R.id.status_bar_clock_line2, "setFormat12Hour", spec.line2Format12());
        if (spec.stacked()) {
            chipRv.setTextColor(R.id.status_bar_clock_line2, spec.textColor());
            chipRv.setTextViewTextSize(R.id.status_bar_clock_line2, TypedValue.COMPLEX_UNIT_DIP, spec.line2TextSizeDp());
        }

        int tapAction = state.tapAction();
        PendingIntent tapPi = buildTapPendingIntent(appCtx, tapAction);
        String tapSubtitle = TAP_SUBTITLES[tapAction];

        PendingIntent deletePi = PendingIntent.getBroadcast(
                appCtx,
                7702,
                new Intent(appCtx, BootReceiver.class)
                        .setAction(ACTION_CHIP_DISMISSED)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        RemoteViews cardRv = new RemoteViews(appCtx.getPackageName(), R.layout.card_clock_expanded);
        cardRv.setCharSequence(R.id.card_live_time, "setFormat24Hour", spec.cardTime24());
        cardRv.setCharSequence(R.id.card_live_time, "setFormat12Hour", spec.cardTime12());
        cardRv.setCharSequence(R.id.card_live_date, "setFormat24Hour", spec.cardDatePattern());
        cardRv.setCharSequence(R.id.card_live_date, "setFormat12Hour", spec.cardDatePattern());
        cardRv.setTextViewText(R.id.card_open_clock_btn, TAP_BTN_LABELS[tapAction]);
        cardRv.setOnClickPendingIntent(R.id.card_clock_root, tapPi);
        cardRv.setOnClickPendingIntent(R.id.card_open_clock_btn, tapPi);

        Bundle extras = new Bundle();
        extras.putInt("android.ongoingActivityNoti.style", 1);
        extras.putParcelable("android.ongoingActivityNoti.chipExpandedView", chipRv);
        extras.putParcelable("android.ongoingActivityNoti.subScreenExpandedRemoteView", cardRv);
        extras.putInt("android.ongoingActivityNoti.chipBgColor", spec.chipBgColor());
        extras.putString("android.ongoingActivityNoti.primaryInfo", spec.peekDateTitle());
        extras.putString("android.ongoingActivityNoti.secondaryInfo", tapSubtitle);
        extras.putBoolean("android.requestPromotedOngoing", true);

        Notification notif = new Notification.Builder(appCtx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_clock_sec)
                .setContentTitle(spec.peekDateTitle())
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
        sPendingFollowUp = () -> {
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
        mainHandler().postDelayed(sPendingFollowUp, 420L);
    }

    @SuppressWarnings("deprecation")
    private static PendingIntent buildTapPendingIntent(Context c, int tapAction) {
        int balMode = Build.VERSION.SDK_INT >= 36
                ? ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                : ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED;
        Bundle opts = ActivityOptions.makeBasic()
                .setPendingIntentCreatorBackgroundActivityStartMode(balMode)
                .toBundle();
        return PendingIntent.getActivity(
                c,
                7710 + tapAction,
                buildTapActionIntent(c, tapAction),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE,
                opts);
    }

    // Keep ComponentName unset on contentIntent so SystemUI's OngoingActivityDataHelper.shouldHide()
    // won't hide the clock chip when the target app (Clock, Calendar, or ClockStar) is in foreground.
    private static Intent buildTapActionIntent(Context c, int tapAction) {
        if (tapAction == SamsungClockPrefs.TAP_ACTION_SETTINGS) {
            return new Intent(Intent.ACTION_APPLICATION_PREFERENCES)
                    .setPackage(c.getPackageName())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        }
        if (tapAction == SamsungClockPrefs.TAP_ACTION_CALENDAR) {
            return firstResolvable(
                    c,
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR).setPackage("com.samsung.android.calendar"),
                    new Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time")).setPackage("com.samsung.android.calendar"),
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR).setPackage("com.google.android.calendar"),
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR));
        }
        return firstResolvable(
                c,
                new Intent(Intent.ACTION_VIEW, Uri.parse("clockpackage://ClockMain")).setPackage("com.sec.android.app.clockpackage"),
                new Intent(AlarmClock.ACTION_SHOW_ALARMS).setPackage("com.sec.android.app.clockpackage"),
                new Intent(AlarmClock.ACTION_SHOW_ALARMS).setPackage("com.google.android.deskclock"),
                new Intent(AlarmClock.ACTION_SHOW_ALARMS));
    }

    private static Intent firstResolvable(Context c, Intent... candidates) {
        PackageManager pm = c.getPackageManager();
        PackageManager.ResolveInfoFlags flags = PackageManager.ResolveInfoFlags.of(
                PackageManager.MATCH_DEFAULT_ONLY
                        | PackageManager.MATCH_DIRECT_BOOT_AWARE
                        | PackageManager.MATCH_DIRECT_BOOT_UNAWARE);
        for (Intent intent : candidates) {
            try {
                if (pm.resolveActivity(intent, flags) != null) {
                    return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                }
            } catch (Throwable ignored) {
            }
        }
        return new Intent(Settings.ACTION_DATE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static void restoreStockAndPrepareUninstall(Context c) {
        Context appCtx = appContext(c);
        if (Looper.myLooper() == Looper.getMainLooper()) cancelPendingFollowUp();
        else mainHandler().post(ClockChipManager::cancelPendingFollowUp);
        SharedPreferences prefs = getPrefs(appCtx);
        prefs.edit().putInt(KEY_MODE, 0).apply();
        LinkedHashSet<String> tokens = SamsungClockPrefs.readBlacklistTokens(appCtx.getContentResolver());
        applySecureSettings(appCtx, prefs, tokens, false, false, true);
        SettingsSyncJobService.cancelAll(appCtx);
        cancelChipNotifications(appCtx.getSystemService(NotificationManager.class));
    }

    private static boolean putSecureIntIfChanged(ContentResolver cr, String key, int value) {
        return Settings.Secure.getInt(cr, key, Integer.MIN_VALUE) != value
                && Settings.Secure.putInt(cr, key, value);
    }

    private static boolean applySecureSettings(
            Context c,
            SharedPreferences prefs,
            LinkedHashSet<String> tokens,
            boolean enabled,
            boolean inCall,
            boolean forceRestore) {
        if (!SamsungClockPrefs.hasWriteSecureSettings(c)) return false;
        boolean changed = false;
        try {
            ContentResolver cr = c.getContentResolver();
            if (!enabled) {
                changed |= SamsungClockPrefs.restoreOriginalClockState(cr, prefs, tokens);
                if (prefs.contains(KEY_ORIG_HIDE_OA)) {
                    changed |= putSecureIntIfChanged(
                            cr, "quickstar_indicator_hide_ongoing_chip", prefs.getInt(KEY_ORIG_HIDE_OA, 1));
                    changed |= putSecureIntIfChanged(cr, "enable_notification_nowbar_test", 0);
                    prefs.edit().remove(KEY_ORIG_HIDE_OA).apply();
                } else if (forceRestore) {
                    changed |= putSecureIntIfChanged(cr, "enable_notification_nowbar_test", 0);
                }
            } else {
                if (!prefs.contains(KEY_ORIG_HIDE_OA)) {
                    int cur = Settings.Secure.getInt(cr, "quickstar_indicator_hide_ongoing_chip", 1);
                    prefs.edit().putInt(KEY_ORIG_HIDE_OA, cur).apply();
                }
                changed |= SamsungClockPrefs.applyClockVisibilityTokens(cr, prefs, tokens, !inCall);
                changed |= putSecureIntIfChanged(cr, "quickstar_indicator_hide_ongoing_chip", 1);
                changed |= putSecureIntIfChanged(cr, "enable_notification_nowbar_test", 1);
            }
        } catch (Exception ignored) {
        }
        return changed;
    }
}
