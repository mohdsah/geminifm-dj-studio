# CHANGELOG — Fasa 3

## [1.2.0] — Fasa 3: Microphone Input dan Live DJ Audio Mixer

### Ditambah
- **AudioBuffer**: ring buffer PCM selamat untuk dua thread, dengan tulis menunggu (muzik) dan tulis buang-lama (mikrofon).
- **AudioLevelMeter**: meter puncak sebenar dengan susutan.
- **MicrophoneEngine**: AudioRecord mono 44.1 kHz 16-bit pada thread khusus. Ralat dilaporkan sebagai mesej.
- **PcmMusicSource**: decoder MP3 dan format audio lain kepada PCM stereo 44.1 kHz menggunakan MediaExtractor dan MediaCodec. Menyokong format PCM 16-bit dan float. Resampling linear.
- **AudioMixerEngine**: campuran muzik dan mikrofon dengan volume, mute, master, limiter, dan meter. Menulis ke AudioTrack.
- **AudioMixerController**: pengawal yang menyelaraskan enjin, mikrofon, decoder muzik, dan queue daripada MusicPlayerManager. Mengendalikan audio focus.
- **DjMixerActivity** dengan saluran MUSIC, MICROPHONE, MASTER, serta meter sebenar.
- Dialog penerangan sebelum permission mikrofon.
- Pautan DJ Mixer dari dashboard.
- Permission `RECORD_AUDIO` dan `FOREGROUND_SERVICE_MICROPHONE`.

### Diubah
- **PlayerService**: memiliki AudioMixerController. Jenis foreground ialah `mediaPlayback`, dan `microphone` ditambah apabila mikrofon merakam. Foreground dikekalkan selagi pemain atau mixer aktif.
- **MusicPlayerManager**: tambah `getQueue()`. Tiada perubahan pada logik MediaPlayer.
- **PlayerConnection**: tambah `mixer()`.
- **Dashboard**: teks `controls_note` dikemas kini. Suis MIC dan MUSIC kekal dikunci.

### Tidak diubah
- Gradle dan AGP 8.5.2, minSdk 26, compileSdk 35, targetSdk 35.
- Music Library, MP3 Player, Playlist, dan kawalan Fasa 2.
- Kawalan START LIVE kekal dikunci. Siaran belum tersedia.

### Diketahui
- Build APK dan ujian pada peranti belum dijalankan. Lihat TEST_REPORT_FASA_3.md.
- Output ialah monitor tempatan sahaja.
- Tiada seek dan tiada shuffle/repeat dalam mixer.
- Tiada pembatalan gema. Gunakan fon telinga.
- Lihat README_FASA_3.md untuk had yang lengkap.
