package com.tuyen.automixer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Nút gạt dọc kiểu bàn mixer, núm to dễ bấm trên màn hình ô tô. */
public class VerticalSlider extends View {
    public interface Listener {
        void onChange(VerticalSlider s, float value, boolean fromUser);
    }

    private float min, max, value, center;
    private float marker = Float.NaN;
    private final int color;
    private Listener listener;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path tri = new Path();
    private final float dp;

    public VerticalSlider(Context c, float min, float max, float center, int color) {
        super(c);
        this.min = min;
        this.max = max;
        this.center = center;
        this.value = center;
        this.color = color;
        dp = c.getResources().getDisplayMetrics().density;
        track.setColor(0xFF2A2F36);
        fill.setColor(color);
        knob.setColor(0xFFE8EAED);
        line.setColor(color);
        line.setStrokeWidth(3 * dp);
        tick.setColor(0xFF4A515B);
        tick.setStrokeWidth(1.5f * dp);
        mark.setColor(0xFFFFC107);
    }

    public void setListener(Listener l) { listener = l; }

    public float getValue() { return value; }

    public void setValue(float v, boolean fromUser) {
        v = Curve.clamp(v, min, max);
        if (v == value) return;
        value = v;
        invalidate();
        if (listener != null) listener.onChange(this, value, fromUser);
    }

    /** Vạch vàng: vị trí thực tế sau khi chế độ tự động bù thêm. NaN = ẩn. */
    public void setMarker(float m) {
        if (Float.isNaN(m) && Float.isNaN(marker)) return;
        if (!Float.isNaN(m)) m = Curve.clamp(m, min, max);
        if (m == marker) return;
        marker = m;
        invalidate();
    }

    private float pad() { return 28 * dp; }

    private float yOf(float v) {
        float top = pad(), bot = getHeight() - pad();
        return bot - (v - min) / (max - min) * (bot - top);
    }

    private float vOf(float y) {
        float top = pad(), bot = getHeight() - pad();
        return min + (bot - y) / (bot - top) * (max - min);
    }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f;
        float tw = 10 * dp;
        float top = pad(), bot = getHeight() - pad();

        for (int i = 0; i <= 8; i++) {
            float y = top + (bot - top) * i / 8f;
            float w = (i % 4 == 0) ? 26 * dp : 16 * dp;
            c.drawLine(cx - tw - w, y, cx - tw - 6 * dp, y, tick);
            c.drawLine(cx + tw + 6 * dp, y, cx + tw + w, y, tick);
        }
        r.set(cx - tw / 2, top, cx + tw / 2, bot);
        c.drawRoundRect(r, tw, tw, track);

        float yc = yOf(center), yv = yOf(value);
        r.set(cx - tw / 2, Math.min(yc, yv), cx + tw / 2, Math.max(yc, yv));
        c.drawRoundRect(r, tw, tw, fill);

        if (!Float.isNaN(marker)) {
            float ym = yOf(marker);
            float s = 11 * dp, x0 = cx + 34 * dp;
            tri.reset();
            tri.moveTo(x0, ym);
            tri.lineTo(x0 + s, ym - s * 0.7f);
            tri.lineTo(x0 + s, ym + s * 0.7f);
            tri.close();
            c.drawPath(tri, mark);
        }

        float kw = 30 * dp, kh = 20 * dp;
        r.set(cx - kw, yv - kh, cx + kw, yv + kh);
        c.drawRoundRect(r, 6 * dp, 6 * dp, knob);
        c.drawLine(cx - kw + 6 * dp, yv, cx + kw - 6 * dp, yv, line);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                // fall through
            case MotionEvent.ACTION_MOVE:
                setValue(vOf(e.getY()), true);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                return true;
        }
        return super.onTouchEvent(e);
    }
}
