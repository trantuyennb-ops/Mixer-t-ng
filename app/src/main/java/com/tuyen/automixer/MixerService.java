package com.tuyen.automixer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.Visualizer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

/**
 * Chạy ngầm: giữ EQ luôn bật, đo phổ 10 lần/giây, tự chỉnh âm thanh.
 */
public class MixerService extends Service {
    private static final String TAG = "AutoMixer";
    private static final String CH = "mixer";
    public static final String ACTION_RESTART_ANALYZER = "com.tuyen.automixer.RESTART_ANALYZER";

    static volatile MixerService instance;

    final AutoTuner tuner = new AutoTuner();
    private final Curve applied = new Curve();
    private final Curve target = new Curve();
    private final Map<Integer, EffectChain> sessions = new HashMap<>();
    private EffectChain global;
    private Visualizer vis;
    private byte[] fftBuf;
    private final Visualizer.MeasurementPeakRms meas = new Visualizer.MeasurementPeakRms();
    private Handler handler;
    private long lastTick;
    private boolean firstApply = true;
    volatile String status = "";
    volatile boolean analyzerOk;

    private final BroadcastReceiver sessionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context ctx, Intent i) {
            int s = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1);
            if (s <= 0) return;
            if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) {
                if (!sessions.containsKey(s)) {
                    EffectChain c = EffectChain.create(s);
                    if (c != null) {
                        sessions.put(s, c);
                        c.apply(applied);
                    }
                }
            } else {
                EffectChain c = sessions.remove(s);
                if (c != null) c.release();
            }
            updateGlobalEnabled();
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            doTick();
            handler.postDelayed(this, 100);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Settings.load(this);
        startInForeground();
        handler = new Handler(Looper.getMainLooper());

        global = EffectChain.create(0);
        IntentFilter f = new IntentFilter();
        f.addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        f.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(sessionReceiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(sessionReceiver, f);

        startAnalyzer();
        lastTick = SystemClock.elapsedRealtime();
        handler.post(tick);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_RESTART_ANALYZER.equals(intent.getAction())) {
            startAnalyzer();
        }
        return START_STICKY;
    }

    private void startInForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CH, "Auto Mixer", NotificationManager.IMPORTANCE_LOW));
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CH)
                : new Notification.Builder(this);
        Notification n = nb
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Auto Mixer đang chạy")
                .setContentText("Tự chỉnh Bass · Treble · Lời · Âm lượng")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(1, n);
        }
    }

    void startAnalyzer() {
        stopAnalyzer();
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            analyzerOk = false;
            return;
        }
        try {
            vis = new Visualizer(0);
            int[] range = Visualizer.getCaptureSizeRange();
            int size = Math.min(1024, range[1]);
            vis.setCaptureSize(size);
            vis.setScalingMode(Visualizer.SCALING_MODE_NORMALIZED);
            vis.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS);
            vis.setEnabled(true);
            fftBuf = new byte[size];
            analyzerOk = true;
        } catch (Throwable t) {
            Log.w(TAG, "Không mở được bộ đo phổ", t);
            stopAnalyzer();
            analyzerOk = false;
        }
    }

    private void stopAnalyzer() {
        if (vis != null) {
            try { vis.setEnabled(false); } catch (Throwable ignored) { }
            try { vis.release(); } catch (Throwable ignored) { }
        }
        vis = null;
    }

    private void doTick() {
        long now = SystemClock.elapsedRealtime();
        float dt = Math.min(0.5f, (now - lastTick) / 1000f);
        lastTick = now;

        if (vis != null) {
            try {
                if (vis.getFft(fftBuf) == Visualizer.SUCCESS) {
                    tuner.onFft(fftBuf, vis.getSamplingRate() / 1000, applied, dt);
                }
                if (vis.getMeasurementPeakRms(meas) == Visualizer.SUCCESS) {
                    tuner.onRms(meas.mRms / 100f, applied.inputGainDb, dt);
                }
            } catch (Throwable t) {
                Log.w(TAG, "đo phổ lỗi", t);
            }
        }

        float volDb = Settings.volumeDb(Settings.volume);
        if (Settings.auto && analyzerOk) {
            target.build(Settings.bass + tuner.bass, Settings.treble + tuner.treble,
                    Settings.vocal + tuner.vocal, tuner.mud, volDb + tuner.level);
        } else {
            target.build(Settings.bass, Settings.treble, Settings.vocal, 0f, volDb);
        }

        if (firstApply || target.differs(applied, 0.05f)) {
            applied.copyFrom(target);
            if (global != null) global.apply(applied);
            for (EffectChain c : sessions.values()) c.apply(applied);
            firstApply = false;
        }
        status = buildStatus();
    }

    /** Có app nhạc báo phiên riêng → chỉnh trên phiên đó, tắt EQ toàn hệ thống để khỏi chỉnh 2 lần. */
    private void updateGlobalEnabled() {
        if (global != null) global.setEnabled(sessions.isEmpty());
    }

    private String buildStatus() {
        StringBuilder sb = new StringBuilder();
        if (global == null && sessions.isEmpty()) {
            sb.append("⚠ Máy chưa cho chỉnh âm toàn hệ thống – mở app nhạc để kết nối");
        } else if (!sessions.isEmpty()) {
            sb.append("Đang chỉnh ").append(sessions.size()).append(" app nhạc");
        } else {
            sb.append("Đang chỉnh toàn hệ thống (").append(global.kind).append(")");
        }
        if (!analyzerOk) sb.append(" · Chưa đo được nhạc: chỉ chỉnh tay");
        else if (Settings.auto) sb.append(tuner.active ? " · Tự động: đang nghe nhạc" : " · Tự động: chờ nhạc");
        return sb.toString();
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        try { unregisterReceiver(sessionReceiver); } catch (Throwable ignored) { }
        stopAnalyzer();
        if (global != null) global.release();
        for (EffectChain c : sessions.values()) c.release();
        sessions.clear();
        instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
