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
        boolean enabled = ClockChipManager.isEnabled(context);

        if (ClockChipManager.ACTION_CHIP_DISMISSED.equals(action)) {
            if (!enabled) return;
        } else if (TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(action)) {
            if (!enabled) return;
            if (TelephonyManager.EXTRA_STATE_IDLE.equals(
                    intent.getStringExtra(TelephonyManager.EXTRA_STATE))) {
                SettingsSyncJobService.resetCallSettleRetries(context);
                SettingsSyncJobService.scheduleCallSettleIfUnderLimit(context, 500L);
            }
            String sig = SamsungClockPrefs.computeStateSignature(context);
            String last =
                    ClockChipManager.getPrefs(context)
                            .getString(SamsungClockPrefs.KEY_LAST_SIGNATURE, "");
            if (sig.equals(last)
                    && (SamsungClockPrefs.isAnyCallActive(context)
                            || ClockChipManager.isChipNotificationActive(context))) {
                return;
            }
        } else if (Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            SettingsSyncJobService.resetCallSettleRetries(context);
            if (enabled) {
                SettingsSyncJobService.scheduleBootReverify(context);
            }
        }

        PendingResult pending = goAsync();
        ClockChipManager.apply(context, pending::finish);
    }
}
