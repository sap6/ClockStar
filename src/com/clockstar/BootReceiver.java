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
        if (!isRecognizedAction(action)) return;
        if (!ClockChipManager.isEnabled(context)) return;

        if (TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(action)) {
            if (TelephonyManager.EXTRA_STATE_IDLE.equals(
                    intent.getStringExtra(TelephonyManager.EXTRA_STATE))) {
                SettingsSyncJobService.resetCallSettleRetries(context);
                SettingsSyncJobService.scheduleCallSettleIfUnderLimit(context, 500L);
            }
            boolean inCall = SamsungClockPrefs.isAnyCallActive(context);
            String sig = SamsungClockPrefs.computeStateSignature(context);
            String last =
                    ClockChipManager.getPrefs(context)
                            .getString(SamsungClockPrefs.KEY_LAST_SIGNATURE, "");
            if (sig.equals(last)
                    && SamsungClockPrefs.isSecureStateHealthy(context, inCall)
                    && (inCall || ClockChipManager.isChipNotificationActive(context))) {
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
        if (action == null) return false;
        switch (action) {
            case ClockChipManager.ACTION_CHIP_DISMISSED:
            case TelephonyManager.ACTION_PHONE_STATE_CHANGED:
            case Intent.ACTION_LOCKED_BOOT_COMPLETED:
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_MY_PACKAGE_REPLACED:
            case Intent.ACTION_TIME_CHANGED:
            case Intent.ACTION_TIMEZONE_CHANGED:
            case Intent.ACTION_DATE_CHANGED:
            case Intent.ACTION_LOCALE_CHANGED:
                return true;
            default:
                return false;
        }
    }

    private static void finishSafely(PendingResult pending) {
        if (pending == null) return;
        try {
            pending.finish();
        } catch (Throwable ignored) {
        }
    }
}
