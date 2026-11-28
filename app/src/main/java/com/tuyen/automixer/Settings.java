package com.tuyen.automixer;

import android.content.Context;
import android.content.SharedPreferences;

/** Vị trí các nút gạt + công tắc, lưu lại khi tắt máy. */
public final class Settings {
    public static final float RANGE_DB = 6f;       // Bass/Treble/Lời: chỉnh tinh -6..+6 dB (tự động làm phần chính)
    public static final int VOL_DEFAULT = 80;      // 80% = 0 dB

    public static float bass = 0f, treble = 0f, vocal = 0f;
    public static int volume = VOL_DEFAULT;        // 0..100
    public static boolean auto = true;
    public static boolean startOnBoot = true;
    private static boolean loaded;

    /** 0..100% → -24..+6 dB */
    public static float volumeDb(float pct) {
        return -24f + 30f * pct / 100f;
    }

    public static float volumePct(float db) {
        return (db + 24f) / 30f * 100f;
    }

    public static synchronized void load(Context c) {
        if (loaded) return;
        SharedPreferences p = c.getSharedPreferences("mixer", Context.MODE_PRIVATE);
        bass = p.getFloat("bass", 0f);
        treble = p.getFloat("treble", 0f);
        vocal = p.getFloat("vocal", 0f);
        volume = p.getInt("volume", VOL_DEFAULT);
        auto = p.getBoolean("auto", true);
        startOnBoot = p.getBoolean("boot", true);
        loaded = true;
    }

    public static void save(Context c) {
        c.getSharedPreferences("mixer", Context.MODE_PRIVATE).edit()
                .putFloat("bass", bass)
                .putFloat("treble", treble)
                .putFloat("vocal", vocal)
                .putInt("volume", volume)
                .putBoolean("auto", auto)
                .putBoolean("boot", startOnBoot)
                .apply();
    }
}
