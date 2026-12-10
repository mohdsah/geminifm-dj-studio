# GEMINIFM DJ STUDIO — Fasa 2: Music Library dan MP3 Player (Java)

## Ringkasan
Fasa 2 menambah Music Library berasaskan MediaStore, MP3 Player berasaskan `MediaPlayer`, playlist yang kekal, background playback melalui Foreground Service, dan notifikasi kawalan muzik. Dashboard Fasa 1 dikekalkan dan dikemas kini dengan bahagian "Sedang dimainkan".

## Status
Kod Fasa 2 telah ditulis dan disemak secara statik (kurungan, XML, rujukan resource, manifest). **Build APK dan ujian pada peranti belum dijalankan oleh pembangun dalam persekitaran ini.** Lihat `TEST_REPORT_FASA_2.md`.

## Fungsi

### Music Library (`ui/library/LibraryActivity`)
- Senarai lagu daripada `MediaStore.Audio.Media` (`IS_MUSIC != 0`).
- Paparan tajuk, artis, album, tempoh dan saiz fail.
- Carian mengikut tajuk, artis atau album.
- Susunan A-Z dan Z-A.
- Refresh library.
- Mesej apabila library kosong atau carian tiada padanan.
- Tambah lagu ke My Playlist.

### Permission
| Versi Android | Permission | Bila diminta |
|---|---|---|
| 13 ke atas | `READ_MEDIA_AUDIO` | Apabila Library dibuka |
| 12 ke bawah | `READ_EXTERNAL_STORAGE` (maxSdk 32) | Apabila Library dibuka |
| 13 ke atas | `POST_NOTIFICATIONS` | Sekali, apabila lagu pertama dimainkan dari Library |

Jika permission ditolak, panel mesej dipaparkan dengan butang "Beri Permission". Jika ditolak dengan kekal, butang membuka tetapan aplikasi.

Permission `RECORD_AUDIO` dan `INTERNET` **dibuang** daripada manifest kerana tiada fungsi Fasa 2 yang memerlukannya. Ia akan ditambah semula pada Fasa 3 (mikrofon) dan Fasa 5 (rangkaian).

### MP3 Player (`music/MusicPlayerManager`)
- Play, Pause, Stop, Next, Previous.
- Seek bar, masa semasa dan jumlah durasi.
- Repeat: OFF, ONE, ALL.
- Shuffle: lagu dipilih rawak tanpa ulangan sehingga senarai habis.
- Previous: jika lebih 3 saat, mula semula lagu; jika tidak, kembali ke lagu sebelumnya.
- Audio focus: dijeda apabila hilang fokus. Dimainkan semula selepas fokus kembali jika gangguan bersifat sementara.
- Fail rosak atau tidak boleh dimainkan: dimaklumkan dengan mesej, dan player melangkau ke lagu seterusnya. Jika semua lagu gagal, player berhenti.

### Playlist (`music/PlaylistManager`)
- Playlist lalai bernama **My Playlist**.
- Tambah dan buang lagu.
- Mainkan semua atau mainkan dari lagu tertentu.
- Disimpan dalam `SharedPreferences` sebagai JSON, supaya kekal selepas aplikasi ditutup.

### Background Playback (`service/PlayerService`)
- Foreground service dengan jenis `mediaPlayback`.
- Dimulakan hanya oleh tindakan pengguna dalam aplikasi (`startForegroundService` dengan `ACTION_START`) atau butang notifikasi.
- Service tidak dimulakan secara automatik dari background.
- Notifikasi dengan butang Play/Pause, Next dan Stop. Ketuk notifikasi untuk membuka Player.
- Muzik terus berjalan apabila pengguna keluar dari skrin Player atau Library.
- Service tidak dihentikan sendiri selepas Stop, supaya player kekal tersedia. Ia dimusnahkan oleh sistem atau apabila aplikasi ditamatkan sepenuhnya.

### Player Screen (`ui/player/PlayerActivity`)
- Maklumat lagu, artis, album dan kedudukan dalam senarai.
- Seek bar dan masa semasa / jumlah.
- Butang Play/Pause, Previous, Next, Stop, Repeat, Shuffle.
- Tambah atau buang lagu semasa daripada My Playlist.

### Dashboard (`MainActivity`)
- Lagu sedang dimainkan, artis, progress dan masa.
- Butang Play/Pause dan Next. Dikunci jika tiada lagu.
- Jumlah lagu dalam library, status Music Player, dan jumlah lagu dalam My Playlist.
- Pautan ke Library, Playlist dan Player.
- START LIVE, MIC, MUSIC, mixer, audio meter dan pemilih pelayan dikekalkan seperti Fasa 1. Kawalan siaran kekal dikunci.

## Struktur fail baharu / diubah
```
app/src/main/java/com/black/radiodj/
├── MainActivity.java                    (diubah: dashboard + now playing)
├── music/
│   ├── AudioTrack.java                  (baharu)
│   ├── MusicLibraryManager.java         (baharu)
│   ├── MusicPlayerManager.java          (baharu)
│   └── PlaylistManager.java             (baharu)
├── service/
│   ├── PlayerService.java               (baharu)
│   ├── PlayerConnection.java            (baharu)
│   └── MusicNotificationManager.java    (baharu)
├── ui/
│   ├── PlayerText.java                  (baharu)
│   ├── library/LibraryActivity.java     (baharu)
│   ├── library/TrackAdapter.java        (baharu)
│   ├── playlist/PlaylistActivity.java   (baharu)
│   └── player/PlayerActivity.java       (baharu)
└── utils/
    ├── AudioPermissionHelper.java       (baharu)
    └── TimeFormat.java                  (diubah: tambah formatClock)

app/src/main/res/layout/
├── activity_main.xml                    (diubah)
├── activity_library.xml                 (baharu)
├── activity_playlist.xml                (baharu)
├── activity_player.xml                  (baharu)
└── item_audio_track.xml                 (baharu)

app/src/main/res/values/strings.xml      (diubah, ditambah string Fasa 2)
app/src/main/AndroidManifest.xml         (diubah)
```

Gradle tidak diubah. Tiada dependency baharu. Fasa 2 menggunakan `MediaPlayer` dan `MediaStore` dari framework Android, dan `ListView` supaya tidak bergantung pada RecyclerView.

## Had yang diketahui
- Playlist hanya satu (My Playlist). Penciptaan banyak playlist belum disokong.
- Notifikasi tidak menggunakan `MediaSession`. Ia tidak muncul pada skrin kunci sebagai kad media penuh.
- `MediaPlayer` tidak menyokong semua format audio secara sempurna. Fail yang tidak disokong akan dilangkau dengan mesej.
- Tiada kawalan volume muzik sebenar dalam Fasa 2. Slider volume Fasa 1 kekal sebagai nilai UI untuk Fasa 3.
- Tiada integrasi dengan butang kawalan fizikal atau Bluetooth (Fasa 6).
- Playlist dan library dibaca daripada storan. Tiada fungsi edit tag.

## Fasa seterusnya
- Fasa 3: mikrofon (`RECORD_AUDIO`), audio mixer, dan pemprosesan PCM.
