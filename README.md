# Auto Mixer – Mixer tự điều chỉnh âm thanh cho đầu Android ô tô

- **Tự động**: đo phổ nhạc 10 lần/giây, tự cân Bass / độ đục / Lời / Treble và âm lượng giữa các bài.
- **4 nút gạt chỉnh tinh**: Bass, Treble, Lời (±6 dB), Âm lượng (0–100%).
- Limiter chống rè loa, tự chạy khi bật xe, Android 6 trở lên.

## Build APK
Vào tab **Actions → Build APK → Run workflow**. APK nằm ở mục **Releases** (chỉ giữ 3 bản mới nhất).

## Chạy thử phần tự động trên máy tính
```
javac -d /tmp/t app/src/main/java/com/tuyen/automixer/{Curve,AutoTuner}.java tools/TunerTest.java
java -cp /tmp/t TunerTest
```
