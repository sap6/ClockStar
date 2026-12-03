package com.clockstar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.TelephonyManager;

public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (!isRecognizedAction(action) || !ClockChipManager.isEnabled(context)) return;

        if (TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(action)) {
            if (TelephonyManager.EXTRA_STATE_IDLE.equals(
                    intent.getStringExtra(TelephonyManager.EXTRA_STATE))) {
                SettingsSyncJobService.resetCallSettleRetries(context);
                SettingsSyncJobService.scheduleCallSettleIfUnderLimit(context, 500L);
            }
            if (ClockChipManager.isStateSynced(context, SamsungClockPrefs.isAnyCallActive(context))) {
                return;
            }
        } else if (Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            SettingsSyncJobService.resetCallSettleRetries(context);
            SettingsSyncJobService.scheduleBootReverify(context);
        }

        PendingResult pending = goAsync();
        ClockChipManager.apply(context, () -> finishSafely(pending));
    }

    private static boolean isRecognizedAction(String action) {
        return action != null
                && switch (action) {
                    case ClockChipManager.ACTION_CHIP_DISMISSED,
                            TelephonyManager.ACTION_PHONE_STATE_CHANGED,
                            Intent.ACTION_LOCKED_BOOT_COMPLETED,
                            Intent.ACTION_BOOT_COMPLETED,
                            Intent.ACTION_MY_PACKAGE_REPLACED,
                            Intent.ACTION_TIME_CHANGED,
                            Intent.ACTION_TIMEZONE_CHANGED,
                            Intent.ACTION_DATE_CHANGED,
                            Intent.ACTION_LOCALE_CHANGED ->
                            true;
                    default -> false;
                };
    }

    static void finishSafely(PendingResult pending) {
        if (pending == null) return;
        try {
            pending.finish();
        } catch (Throwable ignored) {
        }
    }
}
