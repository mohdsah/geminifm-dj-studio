# TEST REPORT — Fasa 2

Tarikh penulisan: 24 November 2026
Status keseluruhan: **BELUM DISAHKAN PADA PERANTI**

Dokumen ini hanya merekodkan ujian yang benar-benar dijalankan. Ujian yang belum dijalankan ditandakan sebagai BELUM.

## 1. Semakan statik (dijalankan)

| # | Semakan | Keputusan |
|---|---|---|
| S1 | Kurungan `{}` dan `()` seimbang untuk semua fail Java | LULUS (20 fail Java, termasuk ujian) |
| S2 | Semua fail XML well-formed | LULUS |
| S3 | Setiap `R.id.*` dalam Java wujud dalam sekurang-kurangnya satu layout | LULUS |
| S4 | Setiap `R.string.*` dan `@string/*` wujud dalam `strings.xml` | LULUS |
| S5 | Setiap `R.color` / `@color` wujud dalam `colors.xml` | LULUS |
| S6 | Setiap `@style/*` yang digunakan wujud dalam `themes.xml` | LULUS (gaya Material diabaikan kerana datang daripada library) |
| S7 | Setiap `android:name` dalam manifest wujud sebagai kelas | LULUS |
| S8 | Tiada fail Kotlin atau rujukan Compose dalam kod | LULUS |

Amaran dari semakan S4 dan S6 yang diabaikan:
- `R.drawable.ic_media_*` dan `android.R.drawable.ic_media_*` ialah drawable framework Android.
- `Widget.Material3.Button.OutlinedButton` datang daripada library Material Components.

## 2. Ujian unit (ditulis, BELUM DIJALANKAN)

| Kelas | Kes | Status |
|---|---|---|
| `DJStateTest` | Volume dikekang 0–100; singleton | BELUM |
| `TimeFormatTest` | formatDuration (4 kes) dan formatClock (3 kes) | BELUM |
| `MusicLibrarySortTest` | Susunan A-Z dan Z-A tanpa kira huruf; nilai null jadi kosong | BELUM |

Jalankan dengan `./gradlew testDebugUnitTest` atau dari menu test dalam CoTG/Android Studio.

## 3. Build (BELUM)

| Langkah | Status |
|---|---|
| Gradle sync | BELUM |
| `:app:assembleDebug` | BELUM |
| Pemasangan APK pada peranti | BELUM |

## 4. Ujian fungsi pada peranti (BELUM)

Setiap ujian memerlukan peranti Android sebenar dengan fail MP3 dalam storan.

| # | Ujian | Langkah | Keputusan jangkaan | Status |
|---|---|---|---|---|
| T1 | Aplikasi dibuka | Lancarkan aplikasi | Dashboard dipaparkan tanpa crash | BELUM |
| T2 | Permission audio | Buka Music Library kali pertama | Dialog permission muncul | BELUM |
| T3 | Permission ditolak | Tolak permission, buka Library | Panel mesej dipaparkan, butang Beri Permission berfungsi | BELUM |
| T4 | Paparan library | Beri permission | Senarai lagu, tajuk, artis, tempoh dipaparkan | BELUM |
| T5 | Library kosong | Gunakan peranti tanpa MP3 | Mesej library kosong dipaparkan, tiada crash | BELUM |
| T6 | Carian | Taip sebahagian tajuk | Senarai ditapis | BELUM |
| T7 | Susunan | Tekan A-Z dan Z-A | Senarai disusun mengikut arah | BELUM |
| T8 | Refresh | Tambah fail MP3 baharu, tekan Refresh | Lagu baharu muncul | BELUM |
| T9 | Play | Ketuk lagu dalam Library | Muzik dimainkan, notifikasi muncul | BELUM |
| T10 | Pause / Resume | Tekan Jeda, kemudian Main | Muzik berhenti dan bersambung | BELUM |
| T11 | Next / Previous | Tekan Next, kemudian Previous | Lagu bertukar; Previous selepas 3 saat mula semula lagu | BELUM |
| T12 | Seek bar | Gerakkan seek bar di Player | Muzik melompat ke kedudukan baharu | BELUM |
| T13 | Repeat | Tekan Repeat tiga kali | Mod bertukar OFF, ONE, ALL | BELUM |
| T14 | Shuffle | Aktifkan Shuffle, tekan Next beberapa kali | Lagu tidak berulang sehingga senarai habis | BELUM |
| T15 | Tambah playlist | Tekan + My Playlist dalam Library | Mesej ditambah; lagu sama tidak ditambah dua kali | BELUM |
| T16 | Buang playlist | Tekan Buang dalam Playlist | Lagu dibuang dan senarai dikemas kini | BELUM |
| T17 | Main playlist | Tekan Mainkan Semua | Lagu dimainkan mengikut senarai | BELUM |
| T18 | Playlist kekal | Tutup aplikasi sepenuhnya, buka semula | Playlist masih mengandungi lagu yang sama | BELUM |
| T19 | Background | Keluar dari Player/Library semasa muzik dimainkan | Muzik terus berjalan | BELUM |
| T20 | Notifikasi | Semasa muzik berjalan | Notifikasi kawalan dengan Play/Pause, Next, Stop | BELUM |
| T21 | Butang notifikasi | Tekan Next, Play/Pause, Stop pada notifikasi | Tindakan dilaksanakan | BELUM |
| T22 | Audio focus | Mainkan muzik, buka aplikasi lain yang memainkan audio | Muzik dijeda; kembali apabila fokus dilepaskan (jika gangguan sementara) | BELUM |
| T23 | Fail rosak | Tambah fail audio yang rosak ke storan | Mesej "Tidak boleh dimainkan" dipaparkan; player melangkau | BELUM |
| T24 | Dashboard | Buka dashboard semasa muzik berjalan | Lagu, artis, progress, masa dan butang dikemas kini | BELUM |
| T25 | Fasa 1 dikekalkan | Periksa START LIVE, MIC, MUSIC, mixer, meter, pelayan | Semua seperti Fasa 1; START LIVE dan suis kekal dikunci | BELUM |

## 5. Masalah yang diketahui
- Build dan ujian peranti belum dijalankan. Hasil sebenar belum diketahui.
- Notifikasi tidak menggunakan MediaSession. Ia tidak mempunyai kad media penuh pada skrin kunci.
- Playlist hanya satu.

## 6. Keputusan
Kod Fasa 2 sudah lengkap pada peringkat penulisan dan lulus semakan statik. Fasa 2 **tidak** boleh diisytiharkan selesai sehingga S1–S8 disahkan semula selepas build, dan T1–T25 dijalankan pada peranti.
