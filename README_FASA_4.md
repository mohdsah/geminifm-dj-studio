# GEMINIFM DJ STUDIO — Fasa 4: Audio Encoder dan Streaming Engine (Java)

## Ringkasan
Fasa 4 membina rantaian penstriman lengkap di peringkat kod, dari Master PCM Output Fasa 3 hingga abstraction transport:

```
Master PCM (AudioMixerEngine, 44.1 kHz, stereo, 16-bit)
   │  setOutputTap (tidak menjejaskan mixing)
   ▼
AudioBuffer (1 saat, drop-oldest, dikira)
   │
   ▼
AudioEncoder (MediaCodec AAC-LC, bingkai ADTS)
   │
   ▼
StreamingBuffer (bounded, 256 paket, dropped/underrun dikira)
   │
   ▼
StreamingTransport
   ├── FileTestTransport   (ujian dalaman: fail .aac)     ← berfungsi
   ├── ShoutcastTransport  (belum dilaksanakan, Fasa 5)   ← menolak sambungan
   └── IcecastTransport    (belum dilaksanakan, Fasa 5)   ← menolak sambungan
```

**Fasa 4 tidak menyiarkan audio ke pelayan radio.** Tiada handshake SHOUTcast atau Icecast dilaksanakan. Status LIVE tidak boleh dicapai dalam fasa ini.

## Status
Kod Fasa 4 ditulis dan disemak secara statik. **Build APK, ujian encoder pada peranti, dan ujian pelayan belum dijalankan.** Lihat `TEST_REPORT_FASA_4.md`.

## Encoder: AAC, bukan MP3
- Android `MediaCodec` menyediakan **encoder AAC** (`audio/mp4a-latm`), bukan MP3. Tiada library MP3 dimasukkan kerana tiada persekitaran pembangunan untuk mengesahkan library itu di peranti.
- Output dibungkus dengan **header ADTS** (AAC-LC, tanpa CRC) supaya setiap paket boleh didekod sendiri.
- Format yang sebenar dihasilkan: **AAC-LC dalam ADTS**, 44100 Hz, stereo atau mono (mono ialah downmix), bitrate 64, 96, 128 atau 192 kbps.
- **Server destinasi mesti menyokong AAC/ADTS.** Jangan hantar paket ini sebagai MP3. Pada Fasa 5, setiap protokol akan menyatakan content type yang betul.

## Komponen

| Kelas | Peranan |
|---|---|
| `audio/AudioEncoder` | Encoder AAC-LC melalui MediaCodec. Pengendalian input, output, EOS, ralat dan release. Fungsi `buildAdtsHeader` public. |
| `audio/AudioMixerEngine` (diubah) | Tambah `setOutputTap`. Mixing tidak berubah. |
| `audio/AudioBuffer` (diubah) | Tambah kiraan sampel yang dibuang. |
| `streaming/StreamingEngine` | Thread dan executor khusus. `connect`, `startStreaming`, `stopStreaming`, `disconnect`, `reconnect`, `release`. Thread penghantar dan reconnect dengan backoff. |
| `streaming/StreamingBuffer` | Penimbal paket bounded. Dropped, underrun dan saiz dikira. Tiada peningkatan memori tanpa had. |
| `streaming/StreamingTransport` | Interface transport. `isNetwork()`, `open`, `write`, `close`, `updateMetadata`. |
| `streaming/FileTestTransport` | Tulis ke fail ujian dalam storan app. Had 20 MB. |
| `streaming/ShoutcastTransport` | Stub. `open` melempar `IOException`: protokol belum dilaksanakan. |
| `streaming/IcecastTransport` | Stub. Sama seperti di atas. |
| `streaming/StreamingConfig` | Konfigurasi dengan `validate()`. Password tidak dipaparkan dalam `toString`. |
| `streaming/StreamingStatus` | OFFLINE, CONNECTING, LIVE, RECONNECTING, ERROR, UJIAN FAIL. |
| `streaming/StreamingStatistics` | Snapshot: buffer, dropped, underrun, paket, bait dihantar, reconnect, dropped PCM. |
| `streaming/MetadataManager` | Nama stesen, nama DJ, tajuk, artis. Dimaklumkan kepada transport melalui `updateMetadata`. |
| `service/PlayerService` (diubah) | Memiliki `StreamingEngine`. Foreground kekal selagi strim aktif. |
| `service/MusicNotificationManager` (diubah) | Sub-teks notifikasi menunjukkan status strim. |
| `service/PlayerConnection` (diubah) | Tambah `streaming()`. |

## Status dan bila LIVE dicapai
- Status **LIVE** hanya ditetapkan apabila `transport.isNetwork()` true **dan** transport berjaya dibuka.
- Dalam Fasa 4, tiada transport rangkaian berjaya dibuka. Oleh itu LIVE tidak boleh dicapai.
- Mod ujian `FileTestTransport` menetapkan status **UJIAN FAIL**, bukan LIVE, supaya tidak mengelirukan dengan siaran.

## Reconnect dan network loss
- Jika penulisan ke transport gagal, sender cuba sambung semula sehingga `reconnectMaxAttempts` kali dengan backoff 1 s, 2 s, 4 s, 8 s (maks).
- Jika semua percubaan gagal, sesi ditamatkan dengan status ERROR dan mesej.
- Jika rangkaian perlahan, `StreamingBuffer` mengumpul paket sehingga 256. Apabila penuh, paket paling lama dibuang dan dikira sebagai `droppedPackets`.

## Keselamatan
- Password tidak hardcoded. Password dipegang dalam memori sahaja.
- Password tidak dilog dan tidak dipaparkan dalam `toString`.
- **Penyimpanan selamat belum dilaksanakan.** Konfigurasi tidak dipersist. Ini ditandakan NOT STARTED.
- **TLS belum dilaksanakan.** Flag `tlsEnabled` disediakan, tetapi tiada transport TLS. Ini ditandakan NOT STARTED.

## Permission dan background
- `INTERNET` belum diisytiharkan kerana tiada socket dibuka dalam Fasa 4. Ia akan ditambah pada Fasa 5.
- Strim berjalan dalam `PlayerService` (foreground). Jenis foreground kekal `mediaPlayback|microphone`.
- Jenis `dataSync` tidak ditambah. Ini perlu disemak semula pada Fasa 5 dengan sambungan rangkaian sebenar.

## Metadata
- Antara muka `updateMetadata(title, artist)` ada pada `StreamingTransport`. Lalai tidak melakukan apa-apa.
- Metadata **tidak** dihantar bersama audio secara automatik. Setiap protokol Fasa 5 akan menentukan cara penghantarannya.

## Yang belum dibina dalam Fasa 4
- **UI streaming:** skrin LIVE streaming, paparan encoder settings, dan butang START/STOP STREAM. Status: NOT STARTED.
- **Pelayan dan transport sebenar:** SHOUTcast v2 dan Icecast. Status: NOT STARTED (Fasa 5).
- **Penyimpanan selamat konfigurasi** (Keystore). Status: NOT STARTED.
- **TLS.** Status: NOT STARTED.
- **MP3 encoder.** Status: NOT STARTED. Memerlukan library JNI yang disahkan.

## Had yang diketahui
- Encoder belum diuji pada peranti. Kualiti dan kestabilan belum diketahui.
- Latency belum diukur.
- Tiada pembatalan gema. Gunakan fon telinga semasa monitor.
- Resampling mixer tidak diperlukan kerana Master Output sudah 44.1 kHz.
- Tamat fail ujian dihadkan 20 MB, dan fail ujian tidak dipadam secara automatik.

## Fasa seterusnya
- **Fasa 5:** transport SHOUTcast v2 dan Icecast, handshake sebenar, metadata mengikut protokol, dan ujian dengan pelayan sebenar atau mock server.
