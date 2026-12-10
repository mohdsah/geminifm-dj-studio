# CHANGELOG — Fasa 4

## [1.3.0] — Fasa 4: Audio Encoder dan Streaming Engine

### Ditambah
- **AudioEncoder**: AAC-LC melalui MediaCodec dengan bingkai ADTS. Pengendalian EOS, ralat, dan release.
- **StreamingBuffer**: penimbal paket bounded (256 paket) dengan kiraan dropped dan underrun.
- **StreamingEngine**: pengurusan sesi dengan thread penghantar, reconnect dengan backoff, dan penghentian yang selamat.
- **StreamingTransport**: abstraction transport.
- **FileTestTransport**: transport ujian ke fail, had 20 MB.
- **ShoutcastTransport** dan **IcecastTransport**: stub yang sengaja menolak sambungan sehingga Fasa 5.
- **StreamingConfig**: konfigurasi dengan validasi. Password tidak dilog.
- **StreamingStatus** dan **StreamingStatistics**.
- **MetadataManager**: nama stesen, nama DJ, tajuk, dan artis, dengan antara muka untuk transport.
- Ujian unit: `AudioEncoderAdtsTest`, `StreamingBufferTest`, `StreamingConfigTest`.

### Diubah
- **AudioMixerEngine**: tambah `setOutputTap`. Mixing dan limiter tidak berubah.
- **AudioBuffer**: tambah `getDroppedSamples`. Tingkah laku tulis tidak berubah.
- **PlayerService**: memiliki `StreamingEngine`. Foreground kekal selagi strim aktif. Dilepaskan dalam `onDestroy`.
- **PlayerConnection**: tambah `streaming()`.
- **MusicNotificationManager**: sub-teks notifikasi menunjukkan status strim.

### Tidak diubah
- Gradle, AGP 8.5.2, dan dependency. Tiada library baharu.
- Music Library, MP3 Player, Playlist, DJ Mixer, dan Master Output Fasa 3.
- START LIVE dashboard kekal dikunci.

### Belum dilaksanakan
- UI streaming dan encoder settings.
- Protokol SHOUTcast dan Icecast (Fasa 5).
- Penyimpanan selamat dan TLS.
- MP3 encoder.
