# TEST REPORT — Fasa 4

Tarikh penulisan: 24 November 2026
Status keseluruhan: **BELUM DISAHKAN. Build dan ujian peranti belum dijalankan.**

Persekitaran pembangunan tidak mempunyai Android SDK, peranti, rangkaian, atau pelayan SHOUTcast atau Icecast. Oleh itu tiada ujian encoder pada peranti, tiada ujian transport sebenar, dan tiada ujian pelayan radio dijalankan di sini.

## 1. Semakan statik (dijalankan)

| # | Semakan | Keputusan |
|---|---|---|
| S1 | Kurungan `{}` dan `()` seimbang untuk semua fail Java (utama dan ujian) | LULUS |
| S2 | Semua fail XML well-formed | LULUS (tiada XML baharu) |
| S3 | Setiap `R.string` yang dirujuk wujud | LULUS |
| S4 | Setiap panggilan `streaming.*` dari service wujud dalam StreamingEngine | LULUS |
| S5 | Tiada Kotlin atau Compose | LULUS |
| S6 | Tiada dependency Gradle baharu | LULUS |
| S7 | Semakan header ADTS secara bebas (Python) untuk payload 300 dan 2000 | LULUS |

## 2. Build (BELUM)

| Langkah | Status |
|---|---|
| Gradle sync | BELUM |
| `:app:assembleDebug` | BELUM |
| Pemasangan APK | BELUM |

## 3. Ujian unit pure-Java (ditulis, BELUM dijalankan)

| Kelas | Kes | Status |
|---|---|---|
| `AudioEncoderAdtsTest` | Header stereo 44100, header mono, panjang dua bait, kadar tidak disokong, saluran tidak disokong | BELUM |
| `StreamingBufferTest` | FIFO, overflow buang tertua, underrun, tutup tidak kira underrun, reopen set semula kiraan | BELUM |
| `StreamingConfigTest` | Konfigurasi default sah, kadar salah, bitrate salah, host diperlukan, password tidak dalam toString | BELUM |

Jalankan dengan `./gradlew testDebugUnitTest`.

## 4. Ujian encoder (BELUM)

| # | Ujian | Jenis | Status |
|---|---|---|---|
| E1 | AudioMixer menghasilkan PCM tap | Peranti | BELUM |
| E2 | AudioEncoder menerima PCM dan menghasilkan paket ADTS | Peranti | BELUM |
| E3 | Simpan sampel encoded ke fail ujian (FileTestTransport) | Peranti | BELUM |
| E4 | Decode fail ujian dengan decoder luaran (ffprobe atau pemain) | Luaran | BELUM |

## 5. Ujian transport dan buffer (BELUM)

| # | Ujian | Jenis | Status |
|---|---|---|---|
| B5 | Buffer normal: paket mengalir, underrun sifar | Peranti | BELUM |
| B6 | Overflow dan network slowdown: dropped meningkat, memori stabil | Peranti | BELUM |
| B7 | Network disconnect: status RECONNECTING, kemudian ERROR jika gagal | Mock server | BELUM |
| B8 | Reconnect berjaya: bilangan reconnect meningkat | Mock server | BELUM |
| B9 | STOP STREAM: thread tamat, transport ditutup, status OFFLINE | Peranti | BELUM |

Nota: B7 dan B8 memerlukan transport rangkaian yang boleh disambungkan. Transport SHOUTcast dan Icecast belum dilaksanakan, jadi ujian ini hanya boleh dibuat dengan mock transport dalam Fasa 5.

## 6. Ujian background (BELUM)

| # | Ujian | Status |
|---|---|---|
| T10 | Streaming berterusan apabila skrin ditutup | BELUM |
| T11 | Kestabilan 15 minit | BELUM |

## 7. Ujian pelayan radio sebenar

**TIDAK DIJALANKAN.** Tiada pelayan SHOUTcast atau Icecast tersedia, dan protokol belum dilaksanakan. Siaran radio sebenar belum berjaya dibuktikan.

## 8. Masalah yang diketahui
- Build belum dijalankan.
- Encoder belum diuji pada peranti.
- Output encoder belum disahkan dengan decoder.
- UI streaming belum dibina.
- Penyimpanan selamat dan TLS belum dilaksanakan.
- MP3 tidak disokong.
- SHOUTcast dan Icecast belum disambungkan.

## 9. Keputusan
Fasa 4 **belum boleh diisytiharkan selesai**. Kod telah ditulis dan lulus semakan statik. Ujian unit, build, ujian encoder dan transport belum dijalankan. Fasa 4 hanya boleh diisytiharkan selesai selepas build berjaya, ujian unit lulus, dan encoder menghasilkan output yang boleh didekod pada peranti.
