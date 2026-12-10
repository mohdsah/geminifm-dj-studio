# GEMINIFM DJ STUDIO — Fasa 5: Integrasi Pelayan SHOUTcast dan Icecast (Java)

## Ringkasan
Fasa 5 melaksanakan protokol source untuk SHOUTcast dan Icecast, pengesahan, pengendalian respons pelayan, TLS dengan pengesahan hostname, penyimpanan kredensial dalam Android Keystore, ujian sambungan berperingkat, dan status LIVE yang hanya dicapai selepas audio dihantar.

## Status
**Kod protokol telah ditulis dan disemak secara statik. Tiada ujian terhadap pelayan sebenar dijalankan.** Persekitaran pembangunan tidak mempunyai rangkaian, pelayan SHOUTcast, pelayan Icecast, atau peranti. Kod ini belum pernah dikompil dan belum pernah berhubung dengan mana-mana pelayan.

**UI Fasa 5 belum dibina.** Skrin Server Configuration, halaman LIVE dengan status penuh, dan butang Test Connection pada UI ialah NOT STARTED. Logik di sebaliknya sudah wujud dan boleh dipanggil daripada UI.

Lihat `TEST_REPORT_FASA_5.md` untuk senarai ujian yang benar-benar dijalankan.

## Pembetulan penting
- **LIVE sebelum ini ditetapkan terlalu awal.** Fasa 4 menetapkan status LIVE semasa sesi dibuka, sebelum sebarang audio dihantar. Ini sudah dibetulkan. Status kini berurutan: CONNECTING, AUTHENTICATING, SOURCE CONNECTED, dan LIVE. LIVE hanya ditetapkan selepas `transport.write()` pertama berjaya untuk transport rangkaian.

## Protokol

### Icecast (`IcecastTransport`)
- Kaedah: **SOURCE** dengan HTTP/1.0 gaya ICY. Audio dihantar sebagai aliran mentah selepas respons 200 OK.
- Pengesahan: HTTP Basic (`Authorization: Basic base64(username:password)`).
- Header: `Content-Type: audio/aac`, `ice-name`, `ice-description`, `ice-url`, `ice-genre`, `ice-bitrate`, `ice-audio-info`, `ice-public`.
- Respons:
  - 200: source diterima.
  - 401: pengesahan gagal.
  - 403 dengan "in use": mount sedang digunakan.
  - 403 lain: sambungan ditolak.
  - 404: mount tidak tersedia.
  - 400 atau 415: format audio ditolak.
  - 5xx: pelayan tidak tersedia.
- Metadata lagu: `GET /admin/metadata?mode=updinfo&mount=...&song=...` dengan kredensial source. Best effort. **Belum disahkan dengan pelayan sebenar.** Kegagalan tidak menghentikan audio.
- **Catatan:** Icecast 2.4 menerima SOURCE dan PUT. Kaedah SOURCE dipilih kerana ia paling luas diterima. Jika pelayan anda menolaknya, PUT dengan `Transfer-Encoding: chunked` boleh dicuba. Ini belum dilaksanakan.

### SHOUTcast (`ShoutcastTransport`)
- Urutan: hantar `password` (atau `password:#streamId` jika stream ID > 0), kemudian header ICY (`content-type`, `icy-name`, `icy-br`, dan lain-lain), baris kosong.
- Respons baris pertama:
  - `OK` atau `OK2`: source diterima.
  - `invalid password`: pengesahan gagal.
  - `already` atau `in use`: stream sedang digunakan.
  - Lain-lain: ditolak.
- Content type: **audio/aacp** untuk AAC. Ini tidak disahkan dengan DNAS sebenar.
- **Metadata SHOUTcast belum dilaksanakan (NOT STARTED).** API admin lama memerlukan password dalam URL, dan ini tidak selamat tanpa pengesahan pelayan.
- **Belum disahkan:** sama ada DNAS sebenar menerima ADTS AAC-LC dengan content type audio/aacp. Ini mesti diuji dengan pelayan sebenar.

### TLS
- Sambungan TLS menggunakan `SSLSocketFactory` lalai.
- Hostname disahkan dengan `HttpsURLConnection.getDefaultHostnameVerifier()`. Sijil yang tidak sepadan ditolak.
- Protokol SOURCE Icecast dan SHOUTcast melalui TLS **belum diuji**. Ia bergantung pada sama ada pelayan menyokongnya.

## Ujian sambungan (`ServerConnectionTester`)
Ujian dipisahkan kepada peringkat, supaya keputusan tidak dilabel berlebihan:

| Peringkat | Fungsi | Mengganggu siaran? |
|---|---|---|
| Hostname (DNS) | `testReachability` | Tidak |
| TCP (dan TLS jika diaktifkan) | `testReachability` | Tidak |
| Pengesahan dan source handshake | `testSourceHandshake`, hanya jika pengguna mengesahkan | Mungkin, jika mount kosong dan dipegang sebentar |

**Test Connection tidak mendakwa berjaya hanya kerana TCP berjaya.** Peringkat pengesahan sentiasa ditandakan belum diuji sehingga pengguna menjalankan Test Source.

## Penyimpanan konfigurasi dan kredensial
- Beberapa konfigurasi pelayan disimpan dalam SharedPreferences sebagai JSON (`ServerManager`).
- Password disulitkan dengan **AES-GCM** dengan kunci dalam **Android Keystore** (`CredentialCipher`). Kunci tidak boleh dieksport.
- Jika kunci hilang atau data rosak, password kosong dan pengguna perlu memasukkannya semula. Aplikasi tidak crash.
- Password tidak pernah dilog dan tidak dipaparkan dalam `toString`.
- Jika penyulitan tidak tersedia, konfigurasi **tidak** disimpan, dan pengguna dimaklumkan.

## Status dan bila LIVE dicapai

| Status | Bila |
|---|---|
| OFFLINE | Tiada sesi |
| CONNECTING | Sambungan TCP/TLS sedang dibuat |
| AUTHENTICATING | Source login sedang dihantar |
| SOURCE CONNECTED | Pelayan menerima source, belum ada audio |
| LIVE | Selepas `transport.write()` pertama berjaya |
| RECONNECTING | Penulisan gagal, percubaan semula sedang berjalan |
| ERROR | Gagal dan tidak boleh diteruskan |
| UJIAN FAIL | Mod fail ujian dalaman (bukan siaran) |

**LIVE menunjukkan bahawa data dihantar ke soket.** Ia tidak membuktikan pelayan sudah memainkannya kepada pendengar. Pengesahan itu hanya boleh dibuat dengan pendengar sebenar.

## Reconnect dan network loss
- Penulisan gagal: sender cuba sambung semula sehingga `reconnectMaxAttempts` (lalai 5, maksimum 20).
- Backoff: 1 s, 2 s, 4 s, 8 s (maksimum 8 s).
- Had percubaan mencegah reconnect tanpa henti.
- Percubaan gagal akhir menetapkan status ERROR dan mesej yang jelas.
- Buffer paket tetap bounded (256 paket). Jika rangkaian perlahan, paket lama dibuang dan dikira.

## Background
- Strim berjalan dalam `PlayerService` (foreground). Notifikasi menunjukkan status strim melalui sub-teks.
- Jenis foreground: `mediaPlayback|microphone`. Strim belum menggunakan jenis `dataSync` (perlu disemak dengan rangkaian sebenar).
- Mikrofon tidak dimulakan dari background.

## Permission
- `INTERNET` ditambah kerana sambungan rangkaian kini benar-benar dibuka.
- Cleartext: sambungan soket mentah tidak tertakluk pada sekatan HTTP cleartext Android. Jika TLS tidak digunakan, data source dihantar tanpa penyulitan. Gunakan TLS apabila pelayan menyokongnya.

## Format audio yang dihantar
- Encoder Fasa 4 menghasilkan **AAC-LC dalam ADTS**, 44100 Hz, stereo atau mono, 64 hingga 192 kbps.
- Ia **bukan MP3**. Jangan hantar sebagai `audio/mpeg`.
- Icecast: `audio/aac`.
- SHOUTcast: `audio/aacp` (belum disahkan).
- Server mesti menyokong AAC/ADTS. Jika tidak, pilih pelayan lain atau tambah encoder MP3 pada fasa berikutnya.

## Fail baharu / diubah
```
streaming/
├── StreamErrors.java           (baharu) pengecualian ralat yang dibezakan
├── StreamResponses.java        (baharu) pengurai respons, tanpa I/O
├── SourceAuthentication.java   (baharu) Basic auth
├── NetworkSockets.java         (baharu) TCP, TLS, timeout, pembacaan header
├── IcecastTransport.java       (diubah) SOURCE sebenar, metadata best effort
├── ShoutcastTransport.java     (diubah) login SHOUTcast sebenar
├── ServerConfig.java           (baharu) satu konfigurasi pelayan
├── ServerManager.java          (baharu) simpan dan muat beberapa konfigurasi
├── CredentialCipher.java       (baharu) AES-GCM dengan Android Keystore
├── ServerConnectionTester.java (baharu) ujian berperingkat
├── StreamingConfig.java        (diubah) streamId, stationName, description, genre, url
├── StreamingStatus.java        (diubah) AUTHENTICATING, SOURCE_CONNECTED
└── StreamingEngine.java        (diubah) LIVE selepas audio pertama dihantar

AndroidManifest.xml             (diubah) INTERNET
```

## Yang belum dibina dalam Fasa 5
- **UI Server Configuration** (senarai, tambah, edit, padam, butang Test Connection). NOT STARTED.
- **Halaman LIVE** dengan status penuh, statistik, dan butang Connect, Start LIVE, Stop LIVE, Disconnect, Reconnect. NOT STARTED.
- **Metadata SHOUTcast.** NOT STARTED.
- **Pengesahan dengan pelayan sebenar** untuk kedua-dua protokol. NOT STARTED.
- **TLS dengan pelayan sebenar.** NOT STARTED.
- **Metadata Icecast dengan pelayan sebenar.** Ditulis, belum disahkan.
- **Encoder MP3.** NOT STARTED.
