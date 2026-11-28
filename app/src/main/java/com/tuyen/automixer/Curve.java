package com.tuyen.automixer;

/**
 * Đường cong EQ 10 băng tần + gain đầu vào.
 * Được dựng từ 4 nút gạt tay + phần bù của chế độ tự động.
 * Thuần Java (không phụ thuộc Android) để test được trên máy tính.
 */
public final class Curve {
    /** Tần số cắt trên (Hz) của từng băng – dùng cho DynamicsProcessing pre-EQ. */
    public static final float[] CUTOFF = {60f, 150f, 300f, 600f, 1200f, 2500f, 4500f, 8000f, 12000f, 20000f};
    public static final int N = CUTOFF.length;

    // Trọng số: mỗi nút gạt tác động lên băng nào, mạnh bao nhiêu
    static final float[] BASS_W  = {1.0f, 0.9f, 0.3f, 0f, 0f, 0f, 0f, 0f, 0f, 0f};
    static final float[] TREB_W  = {0f, 0f, 0f, 0f, 0f, 0f, 0.3f, 0.7f, 1.0f, 1.0f};
    // Lời: nhấn dải hiện diện giọng hát 1.2–4.5 kHz, giảm nhẹ dải đục 300–600 Hz
    static final float[] VOC_W   = {0f, 0f, -0.15f, -0.25f, 0.45f, 1.0f, 0.7f, 0f, 0f, 0f};
    // Độ đục (chỉ chế độ tự động dùng): dải 150–600 Hz
    static final float[] MUD_W   = {0f, 0f, 0.7f, 1.0f, 0.2f, 0f, 0f, 0f, 0f, 0f};

    public static final float MAX_BAND_DB = 15f;

    public final float[] gains = new float[N];
    public float inputGainDb;

    public void build(float bassDb, float trebleDb, float vocalDb, float mudDb, float volumeDb) {
        float maxBoost = 0f;
        for (int i = 0; i < N; i++) {
            float g = bassDb * BASS_W[i] + trebleDb * TREB_W[i] + vocalDb * VOC_W[i] + mudDb * MUD_W[i];
            g = clamp(g, -MAX_BAND_DB, MAX_BAND_DB);
            gains[i] = g;
            if (g > maxBoost) maxBoost = g;
        }
        // Chừa khoảng trống: khi nhấn băng nào lên thì hạ gain chung một nửa lượng đó để đỡ vỡ tiếng
        inputGainDb = volumeDb - 0.5f * maxBoost;
    }

    /** Gain (dB) tại một tần số bất kỳ. */
    public float gainAt(float hz) {
        for (int i = 0; i < N; i++) if (hz <= CUTOFF[i]) return gains[i];
        return gains[N - 1];
    }

    public boolean differs(Curve o, float eps) {
        if (Math.abs(inputGainDb - o.inputGainDb) > eps) return true;
        for (int i = 0; i < N; i++) if (Math.abs(gains[i] - o.gains[i]) > eps) return true;
        return false;
    }

    public void copyFrom(Curve o) {
        System.arraycopy(o.gains, 0, gains, 0, N);
        inputGainDb = o.inputGainDb;
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
