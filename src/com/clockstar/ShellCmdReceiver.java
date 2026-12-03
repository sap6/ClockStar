package com.clockstar;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class ShellCmdReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String op = intent.getStringExtra("op");
        if ("ensure_channel".equals(op)) {
            ClockChipManager.ensureChannelExists(context);
            return;
        }
        if ("restore".equals(op)) {
            ClockChipManager.restoreStockAndPrepareUninstall(context);
            return;
        }
        PendingResult pending = goAsync();
        ClockChipManager.apply(
                context,
                () -> {
                    try {
                        pending.finish();
                    } catch (Throwable ignored) {
                    }
                });
    }
}
