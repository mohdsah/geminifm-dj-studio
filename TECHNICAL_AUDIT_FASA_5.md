# AUDIT TEKNIKAL — Fasa 5

## 1. Audit sebelum perubahan

| # | Perkara | Keputusan | Tindakan |
|---|---|---|---|
| A1 | Format encoder | AAC-LC dalam ADTS, bukan MP3 | Content type ditetapkan kepada audio/aac (Icecast) dan audio/aacp (SHOUTcast). Tidak dihantar sebagai MP3. |
| A2 | Konfigurasi | Tiada stream ID, nama stesen, dan metadata stesen | Ditambah. |
| A3 | ShoutcastTransport dan IcecastTransport | Stub yang menolak sambungan | Diganti dengan protokol sebenar. |
| A4 | Status LIVE | **Ditetapkan sebelum audio dihantar** (dua lokasi dalam StreamingEngine) | **Diperbetulkan.** LIVE kini hanya selepas write pertama berjaya. Dahulu ini melanggar syarat Fasa 5. |
| A5 | Thread rangkaian | Sambungan dibuka dari executor, penghantaran dari thread sender | Tidak diubah. Tiada rangkaian pada UI thread. |
| A6 | Penyimpanan kredensial | Tiada | Ditambah dengan Android Keystore. |
| A7 | Permission rangkaian | Tiada INTERNET | Ditambah. |
| A8 | minSdk 26 | KeyGenParameterSpec memerlukan API 23+, Base64 java.util memerlukan API 26+ | Serasi. |

## 2. Keputusan protokol

| Pelayan | Kaedah | Pengesahan | Sebab |
|---|---|---|---|
| Icecast | SOURCE, HTTP/1.0 | Basic | Paling luas diterima. Icecast 2.4 juga menerima PUT. PUT dengan chunked tidak dilaksanakan. |
| SHOUTcast | Login teks + header ICY | Password dalam baris pertama | Protokol DNAS legacy. Stream ID menggunakan `password:#id`. |

Alasan tidak menggunakan satu handshake generik: kedua-dua protokol berbeza dari segi kaedah, format header, dan format respons.

## 3. Semakan keselamatan

| Semakan | Keputusan |
|---|---|
| Password dalam log | Tiada. |
| Password dalam toString | Dimasked (`***`). |
| Password dalam JSON | Tidak. Disimpan sebagai ciphertext AES-GCM. |
| Kunci dieksport | Tidak. Kunci kekal dalam Keystore. |
| Injeksi header melalui nilai konfigurasi | Dicegah. CR dan LF digantikan dengan ruang (`headerSafe`). Diuji. |
| TLS hostname | Disahkan dengan HostnameVerifier lalai. Belum diuji dengan pelayan sebenar. |
| Password dalam URL | Tidak untuk Icecast. Untuk SHOUTcast metadata, ia akan dalam URL, jadi metadata SHOUTcast tidak dilaksanakan. |

## 4. Semakan ralat dan respons
- Semua respons pelayan diuji dengan pengurai tanpa I/O.
- Ralat dibezakan kepada: pelayan tidak tersedia, pengesahan gagal, dan source ditolak.
- Tamat masa dikendalikan pada sambungan, membaca header, dan membaca baris.

## 5. Thread dan sumber
- Sambungan rangkaian dibuka pada executor (`doStart`, `doConnect`).
- Penghantaran pada thread `dj-stream-sender`.
- Metadata Icecast pada executor (sambungan singkat, ditutup dalam `finally`).
- Test Connection dan Test Source dirancang untuk dipanggil dari thread latar. UI belum ada.
- Socket ditutup dalam `closeTransport` dan dalam `finally` untuk ujian.

## 6. Risiko yang belum disahkan

| Risiko | Sebab | Cara sahkan |
|---|---|---|
| Icecast menolak SOURCE | Konfigurasi versi | Test Source dengan pelayan sebenar |
| SHOUTcast menolak ADTS AAC dengan audio/aacp | Tiada dokumentasi yang disahkan | Test Source dan dengar siaran |
| TLS gagal atau hostname ditolak | Sijil pelayan | Ujian TLS pelayan sebenar |
| Metadata Icecast tidak diterima | Endpoint dan kredensial | Ujian metadata pada pelayan sebenar |
| Ralat compile | Kod ditulis tanpa SDK | Build `:app:assembleDebug` |
| Kesan Test Source kepada siaran | Mount dipegang sebentar | Hanya jalankan tanpa siaran aktif |

## 7. Kesimpulan audit
Kod protokol telah ditulis dengan cara yang boleh diuji. Ralat LIVE yang lebih awal telah dibetulkan. Tiada bukti bahawa mana-mana protokol berfungsi dengan pelayan sebenar. Itu hanya boleh disahkan dengan ujian pada pelayan.
