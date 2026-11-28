package com.tuyen.automixer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Bật xe (khởi động đầu Android) → tự chạy mixer. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        Settings.load(ctx);
        if (!Settings.startOnBoot) return;
        try {
            ctx.startForegroundService(new Intent(ctx, MixerService.class));
        } catch (Throwable ignored) {
        }
    }
}
