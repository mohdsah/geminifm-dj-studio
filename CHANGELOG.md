# CHANGELOG

## [1.0.0-java-phase1] - Fasa 1: asas projek dan dashboard (Java)

### Ditambah
- Projek Java baharu `BlackRadioDJStudioJava` (tanpa Kotlin dan tanpa Compose).
- Gradle: AGP 8.5.2, Java 17, compileSdk 35, targetSdk 35, minSdk 26.
- Dependencies: AppCompat 1.6.1, Core 1.12.0, Material 1.11.0, JUnit 4.13.2 (test).
- `AndroidManifest.xml` dengan `RECORD_AUDIO` dan `INTERNET`.
- Tema gelap Material 3 dan gaya TextView (`Widget.BRDJ.*`).
- Dashboard XML `activity_main.xml` dengan bahagian: header, status siaran, START LIVE (dikunci), kawalan MIC/MUSIC (dikunci), mixer, audio meter, pemilih pelayan, playlist.
- `MainActivity.java`: pengikat view, pendengar slider dan pemilih pelayan, paparan status, permintaan izin mikrofon.
- `DJState.java`: keadaan dashboard dengan had volume 0 hingga 100.
- `PermissionHelper.java`: semakan izin mikrofon.
- `TimeFormat.java`: penukaran saat kepada HH:MM:SS.
- Ujian unit `DJStateTest` dan `TimeFormatTest`.

### Diketahui
- Kod belum dibina atau diuji di CoTG atau peranti. Persekitaran pembangunan tiada Android SDK dan Gradle.
- Ikon aplikasi belum disediakan.
- Gradle wrapper belum disertakan. CoTG menggunakan Gradle sendiri.
- START LIVE, MIC, MUSIC dan audio meter belum berfungsi. Semuanya dikunci dan dilabel dalam UI.

### Seterusnya
- Fasa 2: Music Library, MP3 Player dan Playlist.

## [1.0.0-java-phase1-fix1] - Pembetulan versi AGP untuk CoTG

### Diubah
- Android Gradle Plugin ditukar daripada 8.2.2 kepada 8.5.2. Log CoTG menunjukkan 8.5.2 ialah versi yang berjaya diambil daripada cache. Versi 8.2.2 dan 8.6.1 tidak dijumpai.
- AGP 8.5.2 memerlukan Gradle 8.7 atau lebih baru. CoTG kini menjalankan Gradle 8.7.

### Diketahui
- Spesifikasi asal meminta AGP 8.2.2. Versi itu tidak tersedia dalam cache CoTG peranti ini, jadi ia tidak boleh digunakan.
- Folder CoTG mesti mempunyai satu set skrip sahaja: sama ada `.kts` daripada projek ini, atau `build.gradle` dan `settings.gradle` daripada templat. Jika kedua-duanya ada, Gradle akan gagal.

## [1.0.0-java-phase1-fix2] - Skrip Gradle ditukar kepada Groovy

### Diubah
- Semua skrip Gradle ditukar daripada Kotlin DSL (`.kts`) kepada Groovy (`.gradle`). CoTG membaca `build.gradle` dan `settings.gradle` daripada templatnya, jadi versi `.kts` tidak pernah digunakan.
- AGP kekal pada 8.5.2.

### Diketahui
- Log build yang dihantar kemudian masih menunjukkan versi lama. Fail baharu belum disalin ke folder CoTG.
