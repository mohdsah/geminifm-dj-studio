# TEST REPORT — Fasa 3

Tarikh penulisan: 24 November 2026
Status keseluruhan: **BELUM DISAHKAN. Build APK dan ujian peranti belum dijalankan.**

Persekitaran pembangunan tidak mempunyai Android SDK, Gradle, peranti Android, mikrofon fizikal, atau pembesar suara. Oleh itu tiada ujian audio sebenar yang dijalankan di sini. Semua ujian audio berikut ditandakan BELUM.

## 1. Semakan statik (dijalankan)

| # | Semakan | Keputusan |
|---|---|---|
| S1 | Kurungan `{}` dan `()` seimbang untuk semua fail Java | LULUS |
| S2 | Semua fail XML well-formed | LULUS |
| S3 | Setiap `R.id.*` dalam Java wujud dalam layout | LULUS |
| S4 | Setiap `R.string.*` dan `@string/*` wujud | LULUS |
| S5 | Setiap `@color/*` wujud | LULUS |
| S6 | Setiap gaya projek yang digunakan wujud | LULUS |
| S7 | Setiap kelas dalam manifest wujud | LULUS |
| S8 | Setiap panggilan `mixer.*` dan `engine.*` dari UI wujud | LULUS |
| S9 | Tiada Kotlin atau Compose | LULUS |
| S10 | Tiada dependency Gradle baharu | LULUS |

Amaran yang diabaikan: `R.drawable.ic_media_*` dalam grep ialah `android.R.drawable`, bukan drawable projek.

## 2. Build (BELUM)

| Langkah | Status |
|---|---|
| Gradle sync | BELUM |
| `:app:assembleDebug` | BELUM |
| Pemasangan APK pada peranti | BELUM |

## 3. Ujian unit (BELUM)

Tiada ujian unit baharu untuk Fasa 3. Ujian Fasa 1 dan 2 (`DJStateTest`, `TimeFormatTest`, `MusicLibrarySortTest`) belum dijalankan.

## 4. Ujian fungsi Fasa 3 (BELUM)

Ujian ini memerlukan peranti Android sebenar dengan mikrofon dan pembesar suara. **Tidak boleh dilakukan dalam persekitaran ini.**

| # | Ujian | Langkah | Keputusan jangkaan | Status |
|---|---|---|---|---|
| T1 | Masuk DJ Mixer | Tekan DJ Mixer dari dashboard | Skrin dipaparkan, tiada crash | BELUM |
| T2 | Permission mikrofon | Tekan MIC: OFF, lalui dialog penerangan | Dialog penerangan muncul sebelum dialog sistem | BELUM |
| T3 | Input mikrofon | Bercakap ke mikrofon dengan MIC ON | Meter mikrofon bergerak mengikut suara | BELUM |
| T4 | Muzik MP3 | Mula Audio Engine, tekan Main pada muzik | Muzik kedengaran dari peranti; meter muzik bergerak | BELUM |
| T5 | Muzik dan suara serentak | Ulangi T4 dengan MIC ON, bercakap | Kedua-dua kedengaran dalam campuran | BELUM |
| T6 | Volume muzik | Gerakkan slider muzik ke atas dan ke bawah | Aras muzik berubah secara sebenar | BELUM |
| T7 | Volume mikrofon | Gerakkan slider mikrofon | Aras suara berubah secara sebenar | BELUM |
| T8 | Mute mikrofon | Tekan Mute pada saluran mikrofon | Suara hilang; meter mikrofon masih menunjukkan tahap tangkapan | BELUM |
| T9 | Mute muzik | Tekan Mute pada saluran muzik | Muzik hilang; meter muzik turun | BELUM |
| T10 | Master | Ubah Master Volume dan tekan Master Mute | Keseluruhan output berubah | BELUM |
| T11 | Background | Keluar dari DJ Mixer semasa mixer berjalan | Audio berterusan; notifikasi kekal | BELUM |
| T12 | Kestabilan 10 minit | Jalankan muzik dan mikrofon selama 10 minit | Tiada crash, tiada henti mengejut, tiada crackle berterusan | BELUM |

Ujian tambahan yang disyorkan:
- Telefon berdering semasa mixer berjalan (audio focus).
- Mula mikrofon tanpa permission (mesej, tiada crash).
- Next dan Previous dalam mixer.
- Fail MP3 yang rosak dalam queue (mesej, langkau).
- Mikrofon dan pembesar tanpa fon (dokumentasikan feedback).

## 5. Masalah yang diketahui
- Build belum dijalankan. Ralat compile masih mungkin berlaku.
- Tiada AEC. Feedback berlaku jika tidak menggunakan fon telinga.
- Latency belum diukur.
- Tiada seek dan tiada shuffle/repeat dalam mixer.
- Output hanya monitor tempatan.

## 6. Keputusan
Fasa 3 **belum boleh diisytiharkan selesai**. Kod telah ditulis dan lulus semakan statik. Ujian T1–T12 belum dijalankan. Fasa 3 hanya boleh diisytiharkan selesai apabila build berjaya dan ujian T1–T12 dilakukan pada peranti sebenar dengan keputusan dicatat.
