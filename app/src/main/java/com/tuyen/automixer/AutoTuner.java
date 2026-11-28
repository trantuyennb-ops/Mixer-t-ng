package com.tuyen.automixer;

/**
 * Bộ não của chế độ TỰ ĐỘNG.
 * Đọc phổ âm thanh (định dạng FFT của android.media.audiofx.Visualizer),
 * đo lượng bass / độ đục / giọng hát / treble so với dải giữa,
 * so với "mức cân bằng chuẩn" rồi tính ra lượng bù (dB) cho từng nút.
 * Thuần Java để test trên máy tính.
 */
public final class AutoTuner {
    // Các dải đo: 0 bass, 1 đục, 2 tham chiếu (giữa), 3 giọng hát, 4 treble
    static final float[][] BAND = {{45f, 200f}, {200f, 500f}, {500f, 1000f}, {1500f, 4000f}, {6000f, 12000f}};

    /**
     * Mức chuẩn (dB, so với dải tham chiếu, công suất trung bình mỗi bin FFT)
     * của một bài nhạc được mix cân bằng. Thứ tự: bass, đục, giọng, treble.
     * Hiệu chỉnh theo phổ trung bình dài hạn của nhạc thương mại (xem TunerTest).
     */
    public static final float[] TARGET = {12.0f, 7.1f, -11.3f, -22.8f};

    static final float TAU_AVG = 2.5f;    // giây – làm mượt phép đo
    static final float TAU_CORR = 1.5f;   // giây – tốc độ chỉnh
    static final float TAU_LEVEL = 4.0f;  // giây – tốc độ cân âm lượng
    static final float TARGET_RMS_DB = -16f;
    static final double SILENCE = 40.0;   // tổng công suất FFT dưới mức này = im lặng
    static final double EPS = 1e-6;

    final double[] avg = new double[5];
    boolean primed;

    /** Lượng bù hiện tại (dB). */
    public float bass, mud, vocal, treble, level;
    /** Mức đo được (dB so với dải giữa) của nguồn nhạc: bass, đục, giọng, treble. */
    public final float[] rel = new float[4];
    public boolean active;
    public boolean trebleReliable = true;
    /** 16 cột phổ (0..1) để vẽ lên màn hình. */
    public final float[] bars = new float[16];

    private float[] binScale;
    private int scaleN = -1, scaleRate = -1;
    private final Curve scaleCurve = new Curve();

    public void reset() {
        bass = mud = vocal = treble = level = 0f;
        primed = false;
        for (int i = 0; i < avg.length; i++) avg[i] = 0;
    }

    private void ensureScale(int n, int rateHz, Curve applied) {
        if (binScale != null && n == scaleN && rateHz == scaleRate && !applied.differs(scaleCurve, 0.01f)) return;
        int half = n / 2;
        binScale = new float[half];
        float binHz = (float) rateHz / n;
        for (int k = 1; k < half; k++) {
            // Phổ đo được là SAU EQ → chia ngược gain đã áp để ra phổ gốc của bài nhạc
            binScale[k] = (float) Math.pow(10.0, -applied.gainAt(k * binHz) / 10.0);
        }
        scaleN = n;
        scaleRate = rateHz;
        scaleCurve.copyFrom(applied);
    }

    /**
     * @param fft     mảng FFT kiểu Visualizer: [0]=DC, [1]=Nyquist, sau đó (re,im) cho k=1..n/2-1
     * @param rateHz  tần số lấy mẫu (Hz)
     * @param applied đường EQ đang áp lên âm thanh
     * @param dt      thời gian từ lần gọi trước (giây)
     */
    public void onFft(byte[] fft, int rateHz, Curve applied, float dt) {
        int n = fft.length;
        if (n < 64 || rateHz <= 0) return;
        int half = n / 2;
        ensureScale(n, rateHz, applied);
        float binHz = (float) rateHz / n;

        double[] sum = new double[5];
        int[] cnt = new int[5];
        double total = 0;
        double[] barSum = new double[bars.length];
        int[] barCnt = new int[bars.length];
        double logLo = Math.log(40.0), logHi = Math.log(16000.0);

        for (int k = 1; k < half; k++) {
            float re = fft[2 * k], im = fft[2 * k + 1];
            double p = re * re + im * im;
            total += p;
            float f = k * binHz;
            double ps = p * binScale[k];
            for (int b = 0; b < 5; b++) {
                if (f >= BAND[b][0] && f < BAND[b][1]) { sum[b] += ps; cnt[b]++; }
            }
            if (f >= 40f && f < 16000f) {
                int bi = (int) ((Math.log(f) - logLo) / (logHi - logLo) * bars.length);
                if (bi >= 0 && bi < bars.length) { barSum[bi] += p; barCnt[bi]++; }
            }
        }

        for (int i = 0; i < bars.length; i++) {
            float v = 0f;
            if (barCnt[i] > 0) v = (float) (10.0 * Math.log10(barSum[i] / barCnt[i] + 1.0) / 40.0);
            v = Curve.clamp(v, 0f, 1f);
            bars[i] = v > bars[i] ? v : bars[i] * 0.85f + v * 0.15f;
        }

        active = total > SILENCE;
        if (!active) return; // im lặng giữa 2 bài: giữ nguyên mức chỉnh

        double a = primed ? dt / (TAU_AVG + dt) : 1.0;
        for (int b = 0; b < 5; b++) {
            if (cnt[b] == 0) continue;
            double mean = sum[b] / cnt[b];
            avg[b] += a * (mean - avg[b]);
        }
        primed = true;
        if (avg[2] < 0.05) return; // dải giữa quá nhỏ, không đủ tin cậy

        int[] map = {0, 1, 3, 4};
        for (int i = 0; i < 4; i++) {
            rel[i] = (float) (10.0 * Math.log10((avg[map[i]] + EPS) / (avg[2] + EPS)));
        }
        // FFT 8-bit: treble quá nhỏ thì không đo được → không chỉnh treble
        trebleReliable = avg[4] > 0.02;

        float bDes = Curve.clamp(0.7f * (TARGET[0] - rel[0]), -6f, 4f);
        float mDes = Curve.clamp(0.6f * (TARGET[1] - rel[1]), -4f, 0f);
        float vDes = Curve.clamp(0.6f * (TARGET[2] - rel[2]), -3f, 5f);
        float tDes = trebleReliable ? Curve.clamp(0.6f * (TARGET[3] - rel[3]), -5f, 4f) : 0f;

        float c = dt / (TAU_CORR + dt);
        bass += c * (bDes - bass);
        mud += c * (mDes - mud);
        vocal += c * (vDes - vocal);
        treble += c * (tDes - treble);
    }

    /** Cân âm lượng giữa các bài. rmsDbfs: mức RMS đo được (dBFS) sau xử lý. */
    public void onRms(float rmsDbfs, float appliedInputDb, float dt) {
        if (!active || rmsDbfs < -70f) return;
        float src = rmsDbfs - appliedInputDb;
        float des = Curve.clamp(TARGET_RMS_DB - src, -6f, 6f);
        level += dt / (TAU_LEVEL + dt) * (des - level);
    }
}
