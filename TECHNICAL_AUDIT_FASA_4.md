# AUDIT TEKNIKAL — Fasa 4

## 1. Audit modul sedia ada

| Modul | Fakta dibaca dari kod | Implikasi |
|---|---|---|
| AudioMixerEngine | SAMPLE_RATE 44100, CHANNELS 2, CHUNK_FRAMES 1024, PCM 16-bit, `AudioTrack` MODE_STREAM | Master PCM ialah stereo 44.1 kHz 16-bit. Tiada resampling diperlukan. |
| AudioMixerEngine (output) | Mix `short[]` ditulis ke AudioTrack dalam `runLoop` | Tiada titik capaian. Ditambah `setOutputTap` selepas tulis. |
| MicrophoneEngine | AudioRecord mono 44.1 kHz 16-bit | Tidak diubah. Hanya hadir dalam mixer. |
| MusicPlayerManager | MediaPlayer, tiada akses PCM | Tidak diubah. Muzik strim tidak melalui MediaPlayer. |
| AudioMixerController | Pemilik mixer dalam PlayerService | Tidak diubah. Strim mendapat engine melalui `getEngine()`. |
| PlayerService | Pemilik mixer. Tidak memanggil stopSelf | Ditambah pemilikan `StreamingEngine` dan foreground untuk strim. |
| MusicNotificationManager | build(player) | Ditambah build(player, streamLabel). |
| AndroidManifest | RECORD_AUDIO, FOREGROUND_SERVICE_MICROPHONE, service mediaPlayback\|microphone | Tiada INTERNET, tiada perubahan permission. |
| Gradle | Tiada dependency encoder atau rangkaian | Tiada perubahan konfigurasi. |

## 2. Keputusan encoder

| Pilihan | Keputusan | Sebab |
|---|---|---|
| MP3 melalui MediaCodec | Tidak wujud | MediaCodec hanya decoder MP3. |
| MP3 melalui JNI (LAME) | Tidak dilaksanakan | Tiada NDK, tiada sumber library yang disahkan, tiada peranti untuk ujian. |
| AAC-LC melalui MediaCodec | **Dipilih** | Disokong native dari API 16 ke atas. Tiada dependency baharu. |

## 3. Keputusan transport
- Transport dipisahkan melalui interface `StreamingTransport`.
- SHOUTcast dan Icecast ialah kelas berasingan. Setiap satu akan melaksanakan handshake sendiri.
- Tiada HTTP POST generik dibuat. Ini mengikut arahan Fasa 4.
- Stub menolak sambungan dengan `IOException`, supaya status LIVE tidak dapat dicapai secara palsu.

## 4. Thread dan memori
- Encoding: thread `dj-aac-encoder`.
- Penghantaran: thread `dj-stream-sender`.
- Kawalan sesi: `ExecutorService` tunggal (`Executors.newSingleThreadExecutor`).
- Thread UI: hanya menerima callback melalui Handler.
- Buffer paket: bounded 256 paket.
- Buffer PCM tap: bounded 1 saat.
- Fail ujian: bounded 20 MB.
- `release()` memanggil `doStop`, kemudian `shutdown()`.

## 5. Semakan keselamatan
- Tiada password dalam log.
- Tiada password dalam `toString`.
- Password tidak dipersist.
- Tiada permission rangkaian diisytihar.

## 6. Risiko yang belum disahkan

| Risiko | Sebab | Cara sahkan |
|---|---|---|
| Ralat compile | Kod ditulis tanpa SDK | Build `:app:assembleDebug` |
| MediaCodec AAC gagal pada peranti | Bergantung pada codec peranti | Ujian encoder pada peranti |
| Output ADTS tidak boleh didekod | Header ditulis sendiri | Ujian dengan decoder (ffprobe atau pemain) |
| Dropout semasa encoding | Latency dan beban CPU | Ujian kestabilan 15 minit |
| Pendaftaran pengendali pada `dequeueOutputBuffer` | Logik EOS | Ujian stop dan release |
