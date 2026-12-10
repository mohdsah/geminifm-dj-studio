# GEMINIFM DJ STUDIO v1.1.0 (Java Edition)

Aplikasi Android studio radio DJ mudah alih untuk memainkan muzik dan mikrofon serentak, kemudian menyiarkan secara langsung ke SHOUTcast v2 atau Icecast.

## Spesifikasi

| Perkara | Nilai |
|---|---|
| Bahasa | Java 17 |
| UI | XML Layout (tanpa Compose, tanpa Kotlin) |
| Package | `com.black.radiodj` |
| Minimum SDK | 26 |
| Compile / Target SDK | 35 |
| Android Gradle Plugin | 8.5.2 (versi yang dikesan dalam cache CoTG) |
| IDE | Code On The Go (CoTG) |

## Status: Fasa 1 (asas projek, dashboard, tema, permission)

**Sudah ada:**
- Konfigurasi Gradle Groovy (`build.gradle`, `settings.gradle`, AGP 8.5.2, Java 17) yang serasi dengan Gradle 8.6 CoTG.
- `AndroidManifest.xml` dengan permission `RECORD_AUDIO` dan `INTERNET`.
- Tema gelap studio (`#100D16`, `#211A2C`, `#9B5CFF`, `#FF405D`, teks putih).
- Dashboard XML: header GEMINIFM, lencana LIVE/OFFLINE, panel status siaran, butang START LIVE, suis MIC/MUSIC, mixer dengan slider volume, audio meter, pemilih pelayan SHOUTcast v2 / Icecast, dan panel playlist.
- `DJState`: keadaan dashboard dalam memori. Slider volume dan pemilih pelayan menyimpan nilai ke dalam keadaan ini. *(Dibuang kemudian: tidak lagi digunakan oleh mana-mana skrin.)*
- `PermissionHelper` dan permintaan izin mikrofon menggunakan ActivityResult API. Status izin dipaparkan dan dikemas kini setiap kali aplikasi kembali ke depan.
- Ujian unit: `DJStateTest` (dibuang bersama `DJState`), `TimeFormatTest`, dan `MusicLibrarySortTest`. Lihat `README_FASA_2.md` untuk Fasa 2.

**Belum berfungsi (dilabel jelas dalam UI):**
- START LIVE: dikunci sehingga Fasa 4.
- Suis MIC dan MUSIC: dikunci sehingga Fasa 3.
- Audio meter: kekal pada 0 sehingga audio sebenar wujud (Fasa 3).
- Playlist dan import MP3: Fasa 2.
- Sambungan SHOUTcast / Icecast: Fasa 5.
- Foreground Service, notification, reconnect: Fasa 6.
- Folder `audio/`, `streaming/`, `music/`, `service/`, `settings/` belum dicipta kerana tiada fail untuk Fasa 1.

## Pemasangan di Code On The Go

1. Salin folder `GeminiFMDJStudioJava` ke storan CoTG, atau buka zip ini dalam CoTG.
2. Buka folder projek. Tunggu Gradle sync.
3. Jika build gagal kerana plugin atau versi tidak dijumpai, buat satu projek **Empty Activity** dengan bahasa **Java** dan **Minimum SDK API 26** dalam CoTG. Bandingkan `build.gradle.kts` daripada templat itu dengan fail projek ini, kemudian hantar kedua-dua versi untuk penyelarasan.
4. Bina APK debug.

## Ujian (Fasa 1)

- [ ] Gradle sync dan build debug berjaya.
- [ ] `./gradlew test` lulus (`TimeFormatTest`; `DJStateTest` sudah dibuang).
- [ ] Aplikasi dibuka dengan latar hitam dan ungu.
- [ ] Dialog izin mikrofon muncul pada pelancaran pertama dan status izin dikemas kini.
- [ ] Slider volume mengemas kini nilai peratus.
- [ ] Pemilih pelayan bertukar antara SHOUTcast v2 dan Icecast.
- [ ] START LIVE dan suis MIC/MUSIC kekal dikunci.

## Keselamatan

- Tiada password pelayan dalam kod. Password akan disimpan pada Fasa 5 menggunakan penyimpanan selamat.
- Password tidak akan dilog.
- Permission mikrofon diminta semasa runtime.
