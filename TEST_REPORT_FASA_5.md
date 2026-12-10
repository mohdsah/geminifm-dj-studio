# TEST REPORT — Fasa 5

Tarikh penulisan: 24 November 2026
Status keseluruhan: **BELUM DISAHKAN. Tiada build dan tiada ujian terhadap pelayan sebenar.**

Persekitaran pembangunan tidak mempunyai Android SDK, Gradle, rangkaian, peranti, pelayan SHOUTcast, atau pelayan Icecast. Oleh itu tiada sambungan ke mana-mana pelayan berjaya dibuat, dan tiada siaran radio dibuktikan.

## 1. Semakan statik (dijalankan)

| # | Semakan | Keputusan |
|---|---|---|
| S1 | Kurungan `{}` dan `()` seimbang untuk semua fail Java | LULUS |
| S2 | Semua XML well-formed | LULUS |
| S3 | Setiap `R.string` yang dirujuk wujud | LULUS |
| S4 | Setiap panggilan `streaming.*` dari service wujud | LULUS |
| S5 | `LIVE` ditetapkan hanya di satu lokasi, selepas tulis berjaya | LULUS (baris 323, dalam senderLoop) |
| S6 | Permission yang diisytihar termasuk INTERNET | LULUS |
| S7 | Tiada Kotlin atau Compose | LULUS |

## 2. Build (BELUM)

| Langkah | Status |
|---|---|
| Gradle sync | BELUM |
| `:app:assembleDebug` | BELUM |
| Pemasangan APK | BELUM |

## 3. Ujian unit pure-Java (ditulis, BELUM dijalankan)

| Kelas | Kes | Status |
|---|---|---|
| `StreamResponsesTest` | Icecast 200, 401, 403 in-use, 403, 404, 400, 503, tidak dikenali; SHOUTcast OK, OK2, invalid password, kosong, lain-lain | BELUM |
| `SourceAuthenticationTest` | Vektor Basic auth yang diketahui | BELUM |
| `ServerConfigTest` | Pemetaan ke StreamingConfig, validasi nama, password tidak dalam toString | BELUM |
| `ProtocolHeaderTest` | SOURCE line dan Basic auth dalam header Icecast; suntikan header disekat; baris login SHOUTcast dengan stream ID | BELUM |

Jalankan dengan `./gradlew testDebugUnitTest`.

## 4. Ujian protokol terhadap pelayan (BELUM — tiada pelayan)

| # | Ujian | Pelayan | Status |
|---|---|---|---|
| T1 | Konfigurasi SHOUTcast | — | BELUM |
| T2 | Konfigurasi Icecast | — | BELUM |
| T3 | Network reachability (DNS) | Sebenar | BELUM |
| T4 | TCP connection | Sebenar | BELUM |
| T5 | SHOUTcast source authentication dan handshake | Sebenar | BELUM |
| T6 | Icecast source authentication dan handshake | Sebenar | BELUM |
| T7 | Hantar encoded audio sebenar | Sebenar | BELUM |
| T8 | Server menerima audio | Sebenar | BELUM |
| T9 | Pendengar boleh memainkan stream | Sebenar | BELUM |
| T10 | Metadata lagu | Sebenar | BELUM |
| T11 | Stop dan Disconnect | Mana-mana | BELUM |
| T12 | Network loss dan reconnect | Mock atau sebenar | BELUM |
| T13 | Background LIVE 15 minit | Sebenar | BELUM |
| T14 | Fasa 1 hingga 4 masih berfungsi | Peranti | BELUM |

## 5. Ujian mock server (TIDAK DIJALANKAN)
Mock server tidak ditulis dalam fasa ini. Ujian T5 hingga T8 boleh diuji dengan mock server TCP yang menghantar `HTTP/1.0 200 OK` atau `OK2`, kemudian menerima bait audio. Ini belum dibuat.

## 6. Masalah yang diketahui
- Tiada pengesahan bahawa mana-mana protokol berfungsi dengan pelayan sebenar.
- Build belum dijalankan. Ralat compile masih mungkin berlaku.
- Protokol SOURCE Icecast dan SHOUTcast belum diuji. Kaedah dan content type dipilih berdasarkan pengetahuan protokol, bukan ujian.
- TLS belum diuji.
- Metadata SHOUTcast belum dilaksanakan.
- Metadata Icecast belum diuji.
- UI Server Configuration dan halaman LIVE belum dibina.
- Penyimpanan kredensial belum diuji pada peranti.

## 7. Keputusan
Fasa 5 **belum boleh diisytiharkan selesai**. Kod protokol telah ditulis dan lulus semakan statik. Tiada ujian pelayan sebenar, tiada build, dan UI belum wujud. Siaran radio sebenar **belum terbukti**.

Fasa 5 hanya boleh diisytiharkan selesai selepas:
1. Build berjaya dan ujian unit lulus.
2. Mock server membuktikan respons dan aliran data.
3. Pelayan sebenar menerima audio dan pendengar boleh memainkan stream.
