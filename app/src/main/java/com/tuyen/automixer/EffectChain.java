package com.tuyen.automixer;

import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.os.Build;
import android.util.Log;

/**
 * Bộ xử lý âm thanh gắn vào 1 phiên âm thanh (session 0 = toàn hệ thống).
 * Ưu tiên DynamicsProcessing (Android 9+: EQ 10 băng + limiter chống vỡ tiếng),
 * máy nào không hỗ trợ thì dùng Equalizer có sẵn của máy.
 */
final class EffectChain {
    private static final String TAG = "AutoMixer";
    final int session;
    private DynamicsProcessing dp;
    private Equalizer eq;
    private short eqMin, eqMax;
    private int[] eqCentersHz;
    String kind = "";

    private EffectChain(int session) {
        this.session = session;
    }

    static EffectChain create(int session) {
        EffectChain c = new EffectChain(session);
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                        true, Curve.N,   // pre-EQ 10 băng
                        false, 0,        // không dùng nén đa băng
                        false, 0,        // không dùng post-EQ
                        true)            // limiter
                        .build();
                c.dp = new DynamicsProcessing(0, session, cfg);
                for (int i = 0; i < Curve.N; i++) {
                    c.dp.setPreEqBandAllChannelsTo(i, new DynamicsProcessing.EqBand(true, Curve.CUTOFF[i], 0f));
                }
                // Limiter: chặn đỉnh ở -1.5 dB để loa ô tô không bị rè khi nhấn bass
                c.dp.setLimiterAllChannelsTo(new DynamicsProcessing.Limiter(true, true, 0, 1f, 80f, 10f, -1.5f, 0f));
                c.dp.setEnabled(true);
                c.kind = "DP";
                return c;
            } catch (Throwable t) {
                Log.w(TAG, "DynamicsProcessing không dùng được trên session " + session, t);
                if (c.dp != null) try { c.dp.release(); } catch (Throwable ignored) { }
                c.dp = null;
            }
        }
        try {
            c.eq = new Equalizer(0, session);
            short[] r = c.eq.getBandLevelRange();
            c.eqMin = r[0];
            c.eqMax = r[1];
            int n = c.eq.getNumberOfBands();
            c.eqCentersHz = new int[n];
            for (short b = 0; b < n; b++) c.eqCentersHz[b] = c.eq.getCenterFreq(b) / 1000;
            c.eq.setEnabled(true);
            c.kind = "EQ" + n;
            return c;
        } catch (Throwable t) {
            Log.w(TAG, "Equalizer không dùng được trên session " + session, t);
            if (c.eq != null) try { c.eq.release(); } catch (Throwable ignored) { }
            return null;
        }
    }

    void apply(Curve cv) {
        try {
            if (dp != null) {
                for (int i = 0; i < Curve.N; i++) {
                    dp.setPreEqBandAllChannelsTo(i, new DynamicsProcessing.EqBand(true, Curve.CUTOFF[i], cv.gains[i]));
                }
                dp.setInputGainAllChannelsTo(cv.inputGainDb);
            } else if (eq != null) {
                // Equalizer không có gain chung → dồn phần giảm âm lượng vào mọi băng
                float vol = Math.min(0f, cv.inputGainDb);
                for (short b = 0; b < eqCentersHz.length; b++) {
                    int mb = Math.round((cv.gainAt(eqCentersHz[b]) + vol) * 100f);
                    if (mb < eqMin) mb = eqMin;
                    if (mb > eqMax) mb = eqMax;
                    eq.setBandLevel(b, (short) mb);
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "apply lỗi", t);
        }
    }

    void setEnabled(boolean on) {
        try {
            if (dp != null) dp.setEnabled(on);
            if (eq != null) eq.setEnabled(on);
        } catch (Throwable ignored) { }
    }

    void release() {
        try { if (dp != null) dp.release(); } catch (Throwable ignored) { }
        try { if (eq != null) eq.release(); } catch (Throwable ignored) { }
        dp = null;
        eq = null;
    }
}
