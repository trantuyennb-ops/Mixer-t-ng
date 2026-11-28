package com.tuyen.automixer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Cột phổ nhạc nhảy theo bài hát. */
public class SpectrumView extends View {
    private final float[] bars = new float[16];
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;

    public SpectrumView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        bg.setColor(0xFF1E2329);
    }

    public void setBars(float[] src) {
        System.arraycopy(src, 0, bars, 0, Math.min(src.length, bars.length));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        r.set(0, 0, w, h);
        c.drawRoundRect(r, 10 * dp, 10 * dp, bg);
        int n = bars.length;
        float gap = 4 * dp, pad = 8 * dp;
        float bw = (w - 2 * pad - gap * (n - 1)) / n;
        for (int i = 0; i < n; i++) {
            float v = Math.max(0.03f, bars[i]);
            float x = pad + i * (bw + gap);
            float t = (float) i / (n - 1);
            // bass cam → giữa xanh lá → treble xanh ngọc
            int col = t < 0.5f ? mix(0xFFFF8F00, 0xFF43A047, t * 2) : mix(0xFF43A047, 0xFF00ACC1, (t - 0.5f) * 2);
            p.setColor(col);
            r.set(x, h - pad - v * (h - 2 * pad), x + bw, h - pad);
            c.drawRoundRect(r, 3 * dp, 3 * dp, p);
        }
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
}
