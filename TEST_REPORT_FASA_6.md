# Test Report — Fasa 6

Tarikh: 2026-11-25. Persekitaran kerja: Linux, OpenJDK 21 (JRE + modul `jdk.compiler`), **tiada Android SDK,
tiada Gradle, rangkaian dimatikan**. Oleh itu Gradle dan peranti tidak digunakan.

## Ringkasan
| Kategori | Bilangan |
|---|---|
| Ujian unit JVM lulus (shim JUnit) | 62 / 62 |
| Semakan enjin (harness JVM + mock TCP) lulus | 33 / 33 |
| Gradle build / unit test / APK | DIHALANGI |
| Ujian peranti | BELUM DIUJI |
| Ujian pelayan SHOUTcast/Icecast sebenar | BELUM DIUJI |

**Penting:** "shim JUnit" ialah pelari minimum buatan sendiri (`/tmp`, tidak dihantar) yang menjalankan fail ujian
sebenar terhadap kelas Java tulen. Ia bukan JUnit/Gradle sebenar. Harness enjin menjalankan `StreamingEngine`
sebenar tetapi dengan `AudioEncoder`, `AudioMixerEngine`, `Handler`, `Context` tiruan. Mock server bukan SHOUTcast/Icecast.

## SELESAI DAN DIUJI
| Ujian | Kaedah | Hasil |
|---|---|---|
| BitrateMeter (4), ReconnectPolicy (3), LiveSnapshot (4) | shim JUnit | Lulus |
| Validasi host/mount/username/password, tiada password dalam permintaan, tiada suntikan header (6) | shim JUnit | Lulus |
| Handshake + penerimaan data Icecast & Shoutcast, 401, pelayan tidak dapat dicapai, tulis gagal selepas putus + sambung semula (5) | mock TCP | Lulus |
| Ujian Fasa 4–5 sedia ada: StreamingBuffer, StreamResponses, ProtocolHeader, StreamingConfig, ServerConfig, SourceAuthentication, DJState, TimeFormat (31) | shim JUnit | Lulus |
| Engine: LIVE hanya selepas audio dihantar; snapshot (station, server, uploadKbps>0, tempoh>0) | harness + mock TCP | Lulus |
| Engine: STOP menutup soket sebenar, tiada thread encoder bocor | harness | Lulus |
| Engine: DISCONNECT semasa LIVE menutup sambungan, tiada reconnect automatik | harness | Lulus |
| Engine: sambungan diputuskan pelayan -> RECONNECTING -> sambungan baharu -> LIVE -> audio mengalir | harness | Lulus |
| Engine: had percubaan (2) -> ERROR dengan mesej jelas, boleh RECONNECT, tiada thread bocor | harness | Lulus |
| Engine: dua `startStreaming` serentak -> hanya satu sambungan | harness | Lulus |
| Engine: pelayan tidak dapat dicapai -> ERROR tanpa crash; 401 -> ERROR dengan satu percubaan | harness | Lulus |
| Engine: STOP semasa menyambung (pelayan menggantung) -> OFFLINE, 0 paket dihantar | harness | Lulus |

## SELESAI TETAPI BELUM DIUJI
- Kod Android: `PlayerService`, `MusicNotificationManager`, `MainActivity`, `LiveBroadcastActivity`, `ServerManager`.
  Semakan yang dibuat: kompilasi terhadap **stub Android buatan sendiri** menunjukkan 0 ralat dalam fail-fail ini; XML manifest,
  layout dan strings berjaya di-parse. Stub boleh berbeza daripada API sebenar, jadi ini BUKAN bukti build berjaya.
- Wake lock, keselamatan mikrofon, notifikasi ERROR dengan RECONNECT, watchdog tulis tersekat, `buffer.clear()` selepas reconnect.
- Ujian unit sedia ada yang bergantung pada Android tidak dijalankan: `AudioEncoderAdtsTest` dan ujian lain yang menggunakan
  `org.json`/`MediaCodec` (Fasa 1–5 pada peringkat Android tidak disahkan semula).

## DALAM PROSES
- Tiada.

## BELUM DIBUAT
- Ujian instrumented (Espresso/AndroidTest) untuk notifikasi, dashboard dan servis.
- Ujian automatik `ServerManager` dengan data rosak (perlu Robolectric atau instrumented).
- Mock TLS untuk mengesahkan hostname verification.
- Metadata SHOUTcast, bilangan pendengar.

## DIHALANGI
- `bash gradlew :app:testDebugUnitTest`, `bash gradlew :app:assembleDebug`, pengesahan `app-debug.apk`: Gradle 9.6.1 tidak dapat
  dimuat turun; tiada Android SDK. **APK tidak dihasilkan.**
- Ujian peranti (butang notifikasi, Home, skrin dikunci, aplikasi lain di hadapan, Activity ditutup).
- Ujian SHOUTcast/Icecast sebenar dan pendengar luar.

## Pemetaan kepada ujian minimum dalam spesifikasi
| # | Ujian | Status |
|---|---|---|
| 1 | Gradle build | DIHALANGI |
| 2 | Unit test | Sebahagian: 62 lulus di JVM; Gradle DIHALANGI |
| 3 | Dashboard memaparkan status betul | BELUM DIUJI (data enjin diuji; paparan UI tidak) |
| 4 | Notifikasi muncul semasa siaran | BELUM DIUJI |
| 5 | STOP LIVE menghentikan stream sebenar | Enjin: diuji. Butang notifikasi: BELUM DIUJI |
| 6 | DISCONNECT menutup sambungan | Enjin: diuji. Butang notifikasi: BELUM DIUJI |
| 7 | Reconnect selepas putus | Enjin: diuji (mock). Peranti/rangkaian sebenar: BELUM DIUJI |
| 8 | Kekal berjalan semasa skrin dikunci | BELUM DIUJI |
| 9 | Tiada dua sesi serentak | Diuji (harness) |
| 10 | Tiada crash jika server tidak dapat dicapai | Diuji (harness) |
| 11 | Fasa 1–5 masih berfungsi | Sebahagian (logik tulen); selebihnya BELUM DIUJI |

## Cara menguji (Code On The Go / peranti)
1. `bash gradlew :app:testDebugUnitTest` kemudian `bash gradlew :app:assembleDebug`; sahkan `app/build/outputs/apk/debug/app-debug.apk`.
   Jika ralat kompilasi muncul, laporkan ralat pertama; kemungkinan besar di fail-fail yang disenaraikan sebagai "belum diuji".
2. Pasang APK, benarkan izin notifikasi (melalui skrin Library) dan mikrofon, pilih pelayan sebenar, mula siaran.
3. Pastikan status bergerak CONNECTING -> AUTHENTICATING -> SOURCE CONNECTED -> LIVE dan notifikasi memaparkan nama stesen + kronometer.
4. Tekan Home, kunci skrin 5+ minit; sahkan pendengar luar masih mendengar dan dashboard menunjukkan tempoh/bitrate yang bergerak.
5. Tekan JEDA muzik pada notifikasi; STOP LIVE; mulakan semula; DISCONNECT. Sahkan mikrofon dimatikan apabila siaran berhenti.
6. Matikan Wi-Fi 10 s dan hidupkan semula: status RECONNECTING kemudian LIVE. Matikan lama: ERROR + butang RECONNECT.
7. Harness enjin: `tools/jvm-harness/README.md`.

## Kesimpulan
Logik enjin dan keselamatan konfigurasi telah diuji di JVM. Fasa 6 **belum boleh dilabel SELESAI** kerana build Gradle,
APK, ujian notifikasi/latar belakang pada peranti dan ujian pelayan sebenar belum dibuat.

## Kemas kini: pengesahan pengguna di peranti dan pembetulan SHOUTcast
**Bukti daripada peranti pengguna (tangkapan skrin, bukan ujian saya):** aplikasi berjaya dibina dan dipasang; skrin Konfigurasi
Pelayan, Test Connection dan Siaran LIVE berfungsi; DNS dan TCP ke pelayan SHOUTcast berjaya; START LIVE menghasilkan ERROR
"Tiada respons" (tiada crash, status ERROR dan mesej dipaparkan dengan betul).
- Ujian JVM selepas pembetulan: 67 / 67 lulus (termasuk `ShoutcastSourcePortTest` 5/5). Harness enjin 33 / 33 lulus.
- **BELUM DIUJI:** START LIVE ke `uk17freenew.listen2myradio.com` selepas pembetulan port n+1. Hasilnya perlu dilaporkan pengguna.

## Kemas kini: bukti peranti (Test Source)
- **Dilihat pengguna di peranti:** Test Source: OK dengan `uk6freenew.listen2myradio.com:10644`, stream 1 (handshake sebenar diterima
  pelayan; tiada audio dihantar dalam ujian ini). Dibuat dengan APK sebelum pembetulan port, jadi ia membuktikan handshake pada port asas.
- **BELUM DIUJI:** START LIVE sehingga status LIVE, audio didengar oleh pendengar luar, notifikasi, latar belakang/skrin dikunci, reconnect pada rangkaian sebenar.
- JVM: 70 / 70 lulus; harness enjin 33 / 33 lulus.

## Kemas kini: UI premium dan DJ Mixer live
- **SELESAI TETAPI BELUM DIUJI:** semua perubahan UI (tampilan sebenar tidak dilihat oleh saya), GO LIVE dari DJ Mixer, kawalan muzik pada
  skrin Live, ulang semua, fokus audio, metadata lagu ke strim. Hanya semakan statik dibuat (rujukan sumber, parse XML, kompilasi stub).
- JVM: 70 / 70 lulus (tiada perubahan kod yang diliputi ujian ini).
- **Untuk diuji di peranti:** (1) pilih lagu di Library, buka DJ Mixer, tekan GO LIVE: status hingga LIVE dan lagu didengar pendengar luar;
  (2) tekan Seterusnya sehingga lagu terakhir: bermula semula dari awal; (3) buka aplikasi lain berbunyi semasa siaran: lagu tidak berhenti;
  (4) semak tajuk lagu pada pemain luar; (5) tekan STOP LIVE, mikrofon dimatikan; (6) semak rupa semua skrin (kontras, saiz teks, butang ter-potong).

## Kemas kini: insets dan notifikasi
- **Dilihat pengguna (tangkapan skrin):** UI premium berjalan; pengepala bertindih bar status dan bahagian bawah tertutup bar navigasi (masalah yang dibaiki).
- **SELESAI TETAPI BELUM DIUJI:** pembetulan insets, izin dan amaran notifikasi. Semakan statik sahaja (rujukan sumber, XML, kompilasi stub). JVM: 70 / 70 lulus.
- **Untuk diuji:** (1) setiap skrin: tajuk di bawah jam, butang paling bawah boleh disentuh; (2) pasang baharu: dialog izin notifikasi muncul;
  (3) tolak izin: butang "Aktifkan notifikasi siaran" muncul dan membuka tetapan; (4) putuskan Wi-Fi semasa siaran sehingga ERROR: amaran heads-up muncul
  dengan butang RECONNECT; (5) buka Edit Pelayan dan tunjukkan papan kekunci: medan input tidak tertutup.

## Kemas kini: pengesahan pelayan sebenar dan penyatuan pemain dengan mixer
- **DILIHAT PENGGUNA pada peranti dan pelayan SHOUTcast sebenar (bukan ujian saya):** START LIVE -> LIVE, tempoh dan kadar upload bergerak, data dihantar meningkat;
  halaman status pelayan: stream up, 128 kbps, audio/aacp. Ini menutup sebahagian "Ujian SHOUTcast sebenar" (satu hos, v1 stream ID 0 dan v2 stream ID 1 pada hos lain).
- **Gagal pada peranti (dilaporkan pengguna):** lagu dari Library/Player tidak sampai ke pelayan. Dibaiki dalam kod (lihat CHANGELOG); BELUM DIUJI selepas pembetulan.
- JVM: 70 / 70 + harness delegasi 17 / 17 + harness enjin 33 / 33.
- **Untuk diuji:** (1) LIVE, buka Library, pilih lagu, Main: kedengaran pada pendengar luar dan skrin Live memaparkan tajuknya; (2) Next/Previous dari Player dan notifikasi;
  (3) STOP LIVE kemudian Main: lagu kembali dimainkan tempatan; (4) lagu terakhir: bermula semula dari awal (Ulang semua).

## Kemas kini: mikrofon bising / lagu perlahan
- **Dilaporkan pengguna:** mikrofon sangat bising; lagu perlahan semasa mikrofon hidup. Pembetulan dalam kod (lihat CHANGELOG); **BELUM DIUJI di peranti**.
- JVM: 87 / 87 (termasuk 17 ujian DSP), harness delegasi 17 / 17, harness enjin 33 / 33.
- **Untuk diuji:** (1) tanpa fon telinga, hidupkan mikrofon: mesej "Monitor dimatikan" muncul dan tiada gema; strim masih berjalan; (2) dengan fon telinga: monitor kekal hidup dan tiada gema;
  (3) lagu semasa mikrofon hidup: kekuatan sama seperti mikrofon mati; (4) bercakap perlahan: jika terpotong, matikan Noise gate dan laporkan; (5) bunyi bilik/hiss: dengan gate hidup patut senyap ketika tidak bercakap;
  (6) dengar strim pada peranti lain untuk menilai kualiti sebenar.

## Kemas kini: library manual, folder dan pemilih lagu
- **Dilihat pengguna:** LIVE 8 minit, lagu dari playlist dimainkan melalui mixer dengan tajuk pada dashboard dan kad Siaran; 18 lagu dalam My Playlist.
- **SELESAI TETAPI BELUM DIUJI di peranti:** semua ciri library manual/folder dan pemilih request (lihat CHANGELOG).
- JVM: 100 / 100 (13 ujian library baharu); harness delegasi 20 / 20; harness enjin 33 / 33.
- **Untuk diuji:** (1) Music Library: + Folder, buat "Lagu Dusun"; (2) Tambah lagu, pilih beberapa fail dari folder telefon; (3) tutup dan buka semula aplikasi: lagu masih boleh dimain;
  (4) nota suara WhatsApp tidak muncul melainkan dipilih; (5) tekan lama lagu: pindah ke folder lain; (6) Urus folder: tukar nama, padam; (7) DJ Mixer semasa LIVE: ketuk lagu
  pada kad Pilih lagu, kedengaran pada pendengar luar; (8) Seterusnya pada lagu lain, kemudian biarkan lagu semasa tamat; (9) skrol senarai dalam kad tidak menggerakkan seluruh halaman.

## Kemas kini: build pengguna selepas library manual
- **Dilihat pengguna:** `assembleDebug` gagal pada `compileDebugJavaWithJavac` (satu ralat, `TrackImporter.java:88`). Sumber/resource (`mergeDebugResources`, `processDebugResources`) lulus.
- Dibaiki (lihat CHANGELOG). Semakan statik ditambah baik (analisis aliran dipaksa). **Build Gradle selepas pembetulan: BELUM DISAHKAN.**

## Kemas kini: menu navigasi
- **SELESAI TETAPI BELUM DIUJI di peranti:** laci "Main Menu" pada dashboard. JVM 100/100; semakan sumber dan kompilasi stub bersih untuk fail yang disentuh.
- **Untuk diuji:** (1) ketuk ikon menu di kiri atas dashboard: laci terbuka; (2) ketuk setiap tiga item: skrin betul terbuka dan laci tertutup apabila kembali;
  (3) buka laci kemudian tekan Back: laci tutup, aplikasi tidak keluar; (4) leret dari tepi kiri membuka laci (jika gerak isyarat sistem bercanggah, guna butang menu).

## Kemas kini: halaman berasingan dan bar tab
- **SELESAI TETAPI BELUM DIUJI di peranti:** semua perubahan UI/navigasi (lihat CHANGELOG). JVM 100/100; semakan statik bersih.
- **Untuk diuji:** (1) Beranda muat dalam satu skrin tanpa skrol panjang; (2) setiap tab membuka halaman betul dan penunjuk tab berubah; (3) Back dari Mixer/Library/Playlist/Pelayan kembali ke Beranda,
  dan Back di Beranda keluar; (4) Mixer: ketuk Muzik/Request/Mikrofon/Master; Request memaparkan senarai lagu; (5) START LIVE di Beranda memulakan siaran dan menukar butang kepada STOP LIVE;
  (6) bar tab tidak tertutup bar navigasi sistem (butang 3 atau gestur); (7) banner notifikasi muncul hanya jika izin belum diberi.

## Kemas kini: rangkaian, pendengar, metadata
- JVM: 120 ujian unit (12 ListenerStats, 8 metadata SHOUTcast baharu); harness enjin 51/51 (18 semakan baharu: rangkaian + pendengar); harness delegasi 20/20.
- **BELUM DIUJI di peranti/pelayan sebenar:** panggilan balik rangkaian sistem, `stopSelf`, `WifiLock`, statistik pendengar pada Listen2MyRadio, metadata admin SHOUTcast v2, rupa ikon.
- **Untuk diuji:** (1) semasa LIVE matikan Wi-Fi 10 s lalu hidupkan: status RECONNECTING kemudian LIVE; (2) bertukar Wi-Fi ke data: reconnect segera; (3) hentikan siaran dan tutup aplikasi: servis hilang selepas ~45 s
  (tiada notifikasi tersangkut); (4) semasa LIVE: Beranda/Live memaparkan bilangan pendengar yang sepadan dengan halaman status pelayan; (5) SHOUTcast v2: isi Password admin, putar lagu, semak "Current Song" pada
  halaman pelayan; (6) ikon pada skrin utama dan senarai aplikasi.

## Kemas kini: AutoDJ
- JVM: 131 / 131 (11 ujian AutoDJ baharu); harness enjin 51/51; harness delegasi 20/20; 0 ralat dalam fail yang disentuh terhadap stub.
- **BELUM DIUJI di peranti:** AutoDJ (kad, giliran, jingle). **Untuk diuji:** (1) buat folder "Lagu Promo" dengan 2-3 jingle pendek dan folder lagu; (2) tab Request: pilih folder lagu, tetapkan Jingle setiap 3 lagu, tekan Mulakan AutoDJ;
  (3) pastikan jingle muncul tepat selepas 3 lagu dan tidak dimainkan sebagai lagu biasa; (4) semak tiada lagu sama berturutan; (5) tekan Next beberapa kali dan semak notifikasi/metadata mengikut.
