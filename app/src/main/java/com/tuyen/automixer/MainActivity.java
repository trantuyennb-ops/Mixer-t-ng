package com.tuyen.automixer;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int C_BASS = 0xFFFF8F00, C_TREB = 0xFF00ACC1, C_VOC = 0xFF43A047, C_VOL = 0xFF0097A7;

    private VerticalSlider sBass, sTreb, sVoc, sVol;
    private TextView vBass, vTreb, vVoc, vVol, aBass, aTreb, aVoc, aVol, status, btnAuto;
    private SpectrumView spectrum;
    private final Handler h = new Handler(Looper.getMainLooper());
    private float dp;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            updateLive();
            h.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Settings.load(this);
        dp = getResources().getDisplayMetrics().density;
        setContentView(buildUi());
        syncFromSettings();
        Intent svc = new Intent(this, MixerService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);
        askPermissions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        h.post(refresh);
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(refresh);
        super.onPause();
    }

    // ---------------- Giao diện ----------------

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF121519);
        int p = px(14);
        root.setPadding(p, p, p, p);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("AUTO MIXER", 22, 0xFF26C6DA, true);
        top.addView(title);
        status = text("", 14, 0xFF9AA0A6, false);
        status.setPadding(px(16), 0, px(8), 0);
        top.addView(status, new LinearLayout.LayoutParams(0, -2, 1f));
        btnAuto = button("TỰ ĐỘNG: BẬT", 0xFF00897B);
        btnAuto.setOnClickListener(v -> {
            Settings.auto = !Settings.auto;
            Settings.save(this);
            syncFromSettings();
        });
        top.addView(btnAuto);
        TextView reset = button("VỀ GIỮA", 0xFF37474F);
        reset.setOnClickListener(v -> {
            Settings.bass = Settings.treble = Settings.vocal = 0f;
            Settings.volume = Settings.VOL_DEFAULT;
            Settings.save(this);
            syncFromSettings();
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
        rp.leftMargin = px(10);
        top.addView(reset, rp);
        root.addView(top);

        spectrum = new SpectrumView(this);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, px(80));
        sp.topMargin = px(10);
        sp.bottomMargin = px(6);
        root.addView(spectrum, sp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        float R = Settings.RANGE_DB;
        sBass = new VerticalSlider(this, -R, R, 0f, C_BASS);
        sTreb = new VerticalSlider(this, -R, R, 0f, C_TREB);
        sVoc = new VerticalSlider(this, -R, R, 0f, C_VOC);
        sVol = new VerticalSlider(this, 0f, 100f, 0f, C_VOL);
        TextView[] t;
        t = column(row, "BASS", C_BASS, sBass); vBass = t[0]; aBass = t[1];
        t = column(row, "TREBLE", C_TREB, sTreb); vTreb = t[0]; aTreb = t[1];
        t = column(row, "LỜI", C_VOC, sVoc); vVoc = t[0]; aVoc = t[1];
        t = column(row, "ÂM LƯỢNG", C_VOL, sVol); vVol = t[0]; aVol = t[1];
        root.addView(row, new LinearLayout.LayoutParams(-1, 0, 1f));

        VerticalSlider.Listener l = (s, val, fromUser) -> {
            if (!fromUser) return;
            if (s == sBass) Settings.bass = round(val);
            else if (s == sTreb) Settings.treble = round(val);
            else if (s == sVoc) Settings.vocal = round(val);
            else if (s == sVol) Settings.volume = Math.round(val);
            Settings.save(this);
            updateValues();
        };
        sBass.setListener(l);
        sTreb.setListener(l);
        sVoc.setListener(l);
        sVol.setListener(l);
        return root;
    }

    private TextView[] column(LinearLayout row, String label, int color, VerticalSlider s) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF1A1F25);
        g.setCornerRadius(px(12));
        col.setBackground(g);
        col.setPadding(0, px(8), 0, px(8));
        TextView name = text(label, 18, color, true);
        name.setGravity(Gravity.CENTER);
        col.addView(name, new LinearLayout.LayoutParams(-1, -2));
        col.addView(s, new LinearLayout.LayoutParams(-1, 0, 1f));
        TextView val = text("", 18, 0xFFFFFFFF, true);
        val.setGravity(Gravity.CENTER);
        col.addView(val, new LinearLayout.LayoutParams(-1, -2));
        TextView auto = text("", 13, 0xFFFFC107, false);
        auto.setGravity(Gravity.CENTER);
        col.addView(auto, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        lp.leftMargin = lp.rightMargin = px(5);
        row.addView(col, lp);
        return new TextView[]{val, auto};
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView button(String s, int color) {
        TextView t = text(s, 16, 0xFFFFFFFF, true);
        t.setPadding(px(18), px(12), px(18), px(12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(10));
        t.setBackground(g);
        t.setClickable(true);
        return t;
    }

    // ---------------- Cập nhật ----------------

    private void syncFromSettings() {
        sBass.setValue(Settings.bass, false);
        sTreb.setValue(Settings.treble, false);
        sVoc.setValue(Settings.vocal, false);
        sVol.setValue(Settings.volume, false);
        btnAuto.setText(Settings.auto ? "TỰ ĐỘNG: BẬT" : "TỰ ĐỘNG: TẮT");
        ((GradientDrawable) btnAuto.getBackground()).setColor(Settings.auto ? 0xFF00897B : 0xFF5F6368);
        updateValues();
    }

    private void updateValues() {
        vBass.setText(db(Settings.bass));
        vTreb.setText(db(Settings.treble));
        vVoc.setText(db(Settings.vocal));
        vVol.setText(Settings.volume + "%");
    }

    private void updateLive() {
        MixerService s = MixerService.instance;
        if (s == null) {
            status.setText("Đang khởi động…");
            return;
        }
        status.setText(s.status);
        spectrum.setBars(s.tuner.bars);
        AutoTuner t = s.tuner;
        boolean on = Settings.auto && s.analyzerOk;
        autoLine(aBass, sBass, on, Settings.bass, t.bass, false);
        autoLine(aTreb, sTreb, on, Settings.treble, t.treble, false);
        autoLine(aVoc, sVoc, on, Settings.vocal, t.vocal, false);
        autoLine(aVol, sVol, on, Settings.volume, t.level, true);
    }

    private void autoLine(TextView tv, VerticalSlider s, boolean on, float manual, float corr, boolean isVol) {
        if (!on) {
            tv.setText(" ");
            s.setMarker(Float.NaN);
            return;
        }
        tv.setText("Tự bù " + db(corr));
        if (isVol) s.setMarker(Settings.volumePct(Settings.volumeDb(manual) + corr));
        else s.setMarker(manual + corr);
    }

    // ---------------- Quyền ----------------

    private void askPermissions() {
        java.util.ArrayList<String> need = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        Intent i = new Intent(this, MixerService.class);
        i.setAction(MixerService.ACTION_RESTART_ANALYZER);
        startService(i);
    }

    // ---------------- Tiện ích ----------------

    private int px(float d) { return Math.round(d * dp); }

    private static float round(float v) { return Math.round(v * 2f) / 2f; }

    private static String db(float v) {
        if (Math.abs(v) < 0.05f) return "0 dB";
        return String.format(Locale.US, "%+.1f dB", v);
    }
}
