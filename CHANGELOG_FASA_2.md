# CHANGELOG — Fasa 2

## [1.1.0] — Fasa 2: Music Library dan MP3 Player

### Ditambah
- Music Library berasaskan MediaStore dengan carian, susunan A-Z / Z-A, Refresh, dan mesej library kosong.
- `AudioPermissionHelper`: READ_MEDIA_AUDIO (Android 13+) dan READ_EXTERNAL_STORAGE (versi lama). Mesej jelas apabila ditolak.
- `MusicPlayerManager` berasaskan MediaPlayer: Play, Pause, Stop, Next, Previous, seek, repeat (OFF/ONE/ALL), shuffle, audio focus, dan pengendalian fail rosak.
- `PlaylistManager`: My Playlist yang disimpan kekal dalam SharedPreferences.
- `PlayerService`: Foreground service `mediaPlayback` dengan ACTION_START, PLAY_PAUSE, NEXT, STOP.
- `MusicNotificationManager`: notifikasi kawalan dengan Play/Pause, Next dan Stop.
- `PlayerConnection`: pengikat Activity ke service.
- Skrin baharu: LibraryActivity, PlaylistActivity, PlayerActivity.
- `TrackAdapter` untuk senarai lagu.
- Dashboard: bahagian "Sedang dimainkan", butang Play/Pause dan Next, jumlah lagu, status player, jumlah playlist, dan pautan ke skrin baharu.
- `TimeFormat.formatClock` untuk masa M:SS atau H:MM:SS.
- Ujian unit: `TimeFormatTest` (tambah kes formatClock) dan `MusicLibrarySortTest`.

### Diubah
- Dashboard tidak lagi meminta permission mikrofon semasa dibuka. Mikrofon akan diminta pada Fasa 3 apabila diperlukan.
- Manifest: dibuang INTERNET dan RECORD_AUDIO (tidak diperlukan dalam Fasa 2). Ditambah READ_MEDIA_AUDIO, READ_EXTERNAL_STORAGE (maxSdk 32), POST_NOTIFICATIONS, FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK, serta activity dan service baharu.
- `strings.xml`: ditambah string Fasa 2. Semua string Fasa 1 dikekalkan.
- Label "Izin mikrofon" dalam dashboard ditukar kepada "Izin audio".

### Tidak diubah
- Gradle dan AGP (8.5.2), minSdk 26, compileSdk 35, targetSdk 35.
- Tema hitam dan ungu, dan kawalan siaran yang dikunci (START LIVE, MIC, MUSIC).
- `PermissionHelper.java` dikekalkan untuk Fasa 3 walaupun tidak lagi digunakan pada Fasa 2.

### Diketahui
- Build APK dan ujian peranti belum dijalankan. Lihat TEST_REPORT_FASA_2.md.
- Penggunaan dan had yang belum disokong: lihat README_FASA_2.md.
