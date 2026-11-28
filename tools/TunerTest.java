import com.tuyen.automixer.AutoTuner;
import com.tuyen.automixer.Curve;
import java.util.Random;

/**
 * Chạy thử chế độ TỰ ĐỘNG trên máy tính (không cần điện thoại).
 * Mô phỏng nhạc có phổ giống nhạc thương mại, giả lập Visualizer 8-bit,
 * chạy vòng kín (EQ áp vào âm thanh → đo lại → chỉnh tiếp) trong 15 giây.
 */
public class TunerTest {
    static final int N = 1024, RATE = 48000;
    static Random rnd = new Random(1);

    /** Phổ trung bình dài hạn (dB/bin) của nhạc cân bằng + độ lệch của từng "bài". */
    static double songDb(double f, double bassOff, double mudOff, double vocOff, double trebOff) {
        double third;
        if (f < 60) third = -12 * log2(60 / f);
        else if (f < 250) third = 0;
        else third = -3.5 * log2(f / 250);
        if (f > 14000) third -= 12 * log2(f / 14000);
        double d = third - 10 * Math.log10(f / 100.0); // 1/3 octave → mỗi bin
        if (f < 200) d += bassOff;
        else if (f < 500) d += mudOff;
        if (f >= 1500 && f < 4000) d += vocOff;
        if (f >= 6000) d += trebOff;
        return d;
    }

    static double log2(double x) { return Math.log(x) / Math.log(2); }

    static byte[] frame(double bo, double mo, double vo, double to, Curve eq) {
        double[] re = new double[N], im = new double[N];
        for (int k = 1; k < N / 2; k++) {
            double f = (double) k * RATE / N;
            double db = songDb(f, bo, mo, vo, to) + eq.gainAt((float) f);
            double amp = Math.pow(10, db / 20) * Math.sqrt(-2 * Math.log(1 - rnd.nextDouble()));
            double ph = rnd.nextDouble() * 2 * Math.PI;
            re[k] = amp * Math.cos(ph); im[k] = amp * Math.sin(ph);
            re[N - k] = re[k]; im[N - k] = -im[k];
        }
        fft(re, im, true);
        // Visualizer chế độ NORMALIZED: dạng sóng 8-bit, đỉnh ~ full scale
        double peak = 1e-12;
        for (double v : re) peak = Math.max(peak, Math.abs(v));
        double[] wr = new double[N], wi = new double[N];
        for (int i = 0; i < N; i++) wr[i] = Math.round(re[i] / peak * 127);
        fft(wr, wi, false);
        byte[] out = new byte[N];
        for (int k = 1; k < N / 2; k++) {
            out[2 * k] = clampByte(wr[k] / (N / 2.0) * 4);
            out[2 * k + 1] = clampByte(wi[k] / (N / 2.0) * 4);
        }
        return out;
    }

    static byte clampByte(double v) { long r = Math.round(v); return (byte) Math.max(-128, Math.min(127, r)); }

    static void fft(double[] re, double[] im, boolean inverse) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = 2 * Math.PI / len * (inverse ? 1 : -1);
            double wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int j = 0; j < len / 2; j++) {
                    double ur = re[i + j], ui = im[i + j];
                    double vr = re[i + j + len / 2] * cr - im[i + j + len / 2] * ci;
                    double vi = re[i + j + len / 2] * ci + im[i + j + len / 2] * cr;
                    re[i + j] = ur + vr; im[i + j] = ui + vi;
                    re[i + j + len / 2] = ur - vr; im[i + j + len / 2] = ui - vi;
                    double nr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = nr;
                }
            }
        }
    }

    static AutoTuner run(String name, double bo, double mo, double vo, double to, float manBass, float manTreb, float manVoc) {
        AutoTuner t = new AutoTuner();
        Curve applied = new Curve();
        applied.build(manBass, manTreb, manVoc, 0, 0);
        float dt = 0.1f;
        for (int i = 0; i < 150; i++) {
            t.onFft(frame(bo, mo, vo, to, applied), RATE, applied, dt);
            applied.build(manBass + t.bass, manTreb + t.treble, manVoc + t.vocal, t.mud, 0);
        }
        System.out.printf("%-34s đo(bass/đục/giọng/treble)= %6.1f %6.1f %6.1f %6.1f | BÙ: bass %+5.1f  đục %+5.1f  lời %+5.1f  treble %+5.1f%n",
                name, t.rel[0], t.rel[1], t.rel[2], t.rel[3], t.bass, t.mud, t.vocal, t.treble);
        return t;
    }

    public static void main(String[] a) {
        if (a.length > 0 && a[0].equals("calib")) {
            AutoTuner t = run("Hiệu chỉnh (bài chuẩn)", 0, 0, 0, 0, 0, 0, 0);
            System.out.printf("TARGET đề xuất = {%.1ff, %.1ff, %.1ff, %.1ff}%n", t.rel[0], t.rel[1], t.rel[2], t.rel[3]);
            return;
        }
        run("Bài chuẩn (mix cân bằng)", 0, 0, 0, 0, 0, 0, 0);
        run("Remix/EDM bass quá dày (+9dB)", 9, 2, 0, 0, 0, 0, 0);
        run("Nhạc xưa, thiếu bass (-8dB)", -8, 0, 0, 0, 0, 0, 0);
        run("Bolero, lời chìm (-7dB)", 0, 3, -7, 0, 0, 0, 0);
        run("Thu âm đục, tối (treble -9)", 0, 5, -2, -9, 0, 0, 0);
        run("Treble chói (+8dB)", 0, 0, 0, 8, 0, 0, 0);
        System.out.println("--- Nút tay không bị chế độ tự động 'cãi lại' (vòng kín) ---");
        run("Bài chuẩn + tay gạt Bass +6", 0, 0, 0, 0, 6, 0, 0);
        run("Bài chuẩn + tay gạt Lời +5", 0, 0, 0, 0, 0, 0, 5);
    }
}
