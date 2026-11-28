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
            Intent svc = new Intent(ctx, MixerService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(svc);
            else ctx.startService(svc);
        } catch (Throwable ignored) {
        }
    }
}
