# Technical Audit — Fasa 6

## Keadaan asas (ZIP kedua)
Fasa 6 separa sudah wujud: butang STOP LIVE/DISCONNECT (teks hardcoded, hanya apabila `isActive()`), dashboard
membaca enjin tetapi mengira bitrate daripada delta 500 ms dan menyahsulit password setiap tik. Tiada nama stesen,
tempoh dalam notifikasi, RECONNECT, JEDA/SAMBUNG, wake lock, atau pembaikan kebolehpercayaan.

## Masalah ditemui dan status
| # | Masalah | Tindakan | Status |
|---|---|---|---|
| 1 | `joinSender` (2 s) sebelum `closeTransport`: tulis soket tersekat tidak dibebaskan | Tutup transport dahulu, kemudian join | Diuji (harness) |
| 2 | Thread penghantar lama boleh memanggil `failSession` dan menggagalkan sesi BARU (selepas reconnect manual) | "generation" + `sessionGen` | Diuji (harness: reconnect/stop) |
| 3 | Race `closeTransport`/`openTransport` antara thread penghantar dan stop (soket bocor) | `transportLock` + semak generation selepas `open` | Diuji sebahagian (harness) |
| 4 | STOP tertahan di belakang sambungan yang sedang dibuka | Generation membatalkan sambungan selepas `open` | Diuji (harness, pelayan menggantung) |
| 5 | Metadata menggunakan executor yang sama dengan stop (tertahan sehingga timeout 5 s) | Executor metadata berasingan | Selesai, belum diuji eksplisit |
| 6 | Reconnect manual menetapkan semula `reconnects` kepada 0 | `keepCounters` | Diuji (reconnectCount > 0) |
| 7 | Tulis soket tiada timeout (rangkaian hilang tanpa RST) | Watchdog 10 s menutup transport | Selesai, TIDAK diuji (sukar disimulasi) |
| 8 | Backlog 6 s audio dihantar serentak selepas reconnect | `buffer.clear()` selepas reconnect | Selesai, belum diuji eksplisit |
| 9 | Retry untuk 401 tidak berguna | `ReconnectPolicy.isRetryable` | Diuji (harness: 1 sambungan untuk 401) |
| 10 | Dua sesi LIVE | `starting`/`sessionActive` + generation | Diuji (harness) |
| 11 | `ServerManager.list()` buang SEMUA pelayan jika satu entri rosak | Per-entri try/catch | Selesai, belum diuji (perlu Android `JSONObject`) |
| 12 | Dashboard/Live menyahsulit password setiap 0.5–1 s | `getActiveSummary()` / cache dalam `onStart` | Selesai, belum diuji |
| 13 | Password Shoutcast boleh menyuntik header (CR/LF) | `headerSafe` + validasi | Diuji |
| 14 | Host/mount/username longgar | Validasi regex | Diuji |
| 15 | CPU boleh tidur ketika skrin dikunci (mixer tiada wake lock) | `PARTIAL_WAKE_LOCK` semasa strim sibuk | Selesai, TIDAK diuji di peranti |
| 16 | Mikrofon boleh terus merakam selepas siaran berhenti | Dimatikan automatik + semak izin | Selesai, belum diuji |
| 17 | Notifikasi ERROR hilang (tiada RECONNECT) | Notifikasi boleh ditutup dengan RECONNECT apabila tiada apa-apa aktif | Selesai, belum diuji |

## Audit E: audio dan metadata
- `AudioEncoder`: AAC-LC dalam ADTS (bukan MP3). Tiada perubahan; `AudioEncoderAdtsTest` sedia ada tidak dijalankan di sini.
- Icecast: `Content-Type: audio/aac` sepadan dengan ADTS.
- SHOUTcast: `content-type:audio/aacp` dikekalkan. **Tidak disahkan** terhadap DNAS sebenar; aliran sebenar ialah AAC-LC
  ADTS. Jika pelayan menolak, ini calon pertama untuk diubah.
- LIVE ditetapkan selepas penulisan paket pertama ke soket berjaya. Ini pengesahan peringkat soket sahaja; pelayan
  tidak menghantar ACK audio, jadi penerimaan sebenar hanya boleh dibuktikan dengan pendengar luar.
- Metadata Icecast: `/admin/metadata` dengan Basic auth (bukan URL), kini pada executor berasingan dan juga dihantar
  sebaik LIVE; kegagalan ditelan (tidak menghentikan siaran). Belum diuji pada Icecast sebenar.
- **Metadata SHOUTcast: BELUM DIBUAT.** Kaedah dokumentasi (`admin.cgi?pass=...`) meletakkan password dalam URL, yang dilarang;
  kata laluan admin juga berbeza daripada kata laluan source. Tiada kaedah selamat yang disahkan.
- Bitrate dikira daripada byte sebenar (`BitrateMeter`). Nombor pada LiveBroadcastActivity "bitrate sasaran" ialah tetapan encoder.

## Audit F: keselamatan
- `CredentialCipher`: AES-GCM 256, kunci Android Keystore tidak boleh dieksport, IV rawak per enkripsi. Tiada perubahan.
- Tiada `Log`/`printStackTrace` dalam projek; `toString()` `StreamingConfig`/`ServerConfig` menyembunyikan password.
- Password tidak dalam URL/permintaan baris pertama (diuji, mock server).
- TLS hostname verification dikekalkan (`NetworkSockets`). Tidak diuji terhadap pelayan TLS (tiada mock TLS).
- Perlu diketahui: `ServerManager.persist` menyulit semula semua entri; entri yang password-nya gagal dinyahsulit akan menjadi kosong.

## Batasan Android yang perlu diuji pada peranti
- Android 14/15: jenis foreground `microphone` mesti dimulakan ketika app dalam keadaan dibenarkan; kod menangkap penolakan
  dan jatuh balik ke `mediaPlayback`.
- `POST_NOTIFICATIONS`: hanya diminta dalam `LibraryActivity`. Jika pengguna tidak pernah melaluinya, notifikasi LIVE
  mungkin tidak dipaparkan pada Android 13+ walaupun servis foreground berjalan. **Belum diperbaiki** (perlu keputusan UI).
- Servis tidak memanggil `stopSelf()` (tingkah laku lama) dan akan kekal hidup sehingga dimatikan sistem.
- Wi-Fi power save ketika skrin dikunci tidak ditangani (tiada WifiLock); perlu diuji.

## Tambahan: port source SHOUTcast
Sebelum ini `ShoutcastTransport` menyambung ke port yang dimasukkan pengguna (port pendengar). DNAS menerima sambungan source pada
PortBase+1, jadi login legacy (`password[:#sid]`) ke PortBase tidak mendapat respons. Pembetulan dan sempadan:
- Dibuktikan: mock yang meniru tingkah laku ini lulus (`ShoutcastSourcePortTest`).
- Tidak dibuktikan: pelayan pengguna sebenar (belum diuji selepas pembetulan). Jika n+1 juga gagal, port pendengar dicuba;
  jika kedua-duanya gagal, semak password, stream ID (`stream 0` bermakna tiada `:#sid` dihantar) dan sama ada hos menyediakan
  port source yang berbeza.
- Respons DNAS v2 yang berjaya ialah `OK2` diikuti `icy-caps:11`; hanya baris pertama dibaca, selebihnya diabaikan.
- Pertimbangan keselamatan fallback: password dihantar juga ke port pendengar jika n+1 gagal (hos yang sama).

## Pembetulan audit port source SHOUTcast
Bahagian "Tambahan: port source SHOUTcast" di atas terlalu menyamaratakan. Bukti peranti (Test Source OK, v2, stream ID 1, port asas,
kod lama) menunjukkan DNAS v2 menerima source ber-stream-ID pada port asas. Port n+1 ialah laluan legacy v1. Susunan percubaan port
kini bergantung pada protokol (lihat CHANGELOG). Belum diketahui: sama ada port 10645 pada hos ini menerima atau menolak
`password:#1`; kod kini tidak bergantung pada jawapannya.

## Kemas kini audit (senarai keutamaan pengguna)
| Item | Status sebenar |
|---|---|
| Izin POST_NOTIFICATIONS | **Sudah dibaiki** (dakwaan usang): Beranda (pelancaran pertama + START LIVE), Live, Mixer, Library |
| Metadata SHOUTcast | Dibuat untuk **v2** sahaja (Basic auth + password admin); v1 tidak disokong dengan sengaja; belum disahkan pada pelayan sebenar |
| Bilangan pendengar | Dibuat (statistik awam); belum disahkan pada pelayan sebenar |
| stopSelf apabila melahu | Dibuat (45 s; 10 min selepas ERROR); belum diuji di peranti |
| WifiLock | Dibuat untuk Android <=13 sahaja; tidak berkesan pada Android 14+ (lihat CHANGELOG) |
| Pendengar rangkaian | Dibuat dan diuji logik enjinnya di JVM; panggilan balik sistem belum diuji di peranti |
| Ikon aplikasi | Dibuat (adaptif) |
| Release build / ProGuard | Belum (dengan sengaja) |
Risiko baharu: stopSelf boleh menghentikan servis semasa UI tidak terikat jika pengguna menjeda muzik lalu menutup aplikasi; keadaan PAUSED dikira aktif sehingga dihentikan.
