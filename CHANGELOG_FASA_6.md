# Changelog Fasa 6

Asas: `BlackRadioDJStudioJava_1.zip` (Fasa 5 + Fasa 6 separa: STOP LIVE/DISCONNECT asas dan dashboard awal).

## SELESAI DAN DIUJI (JVM; bukan Gradle, bukan peranti)
- `streaming/BitrateMeter.java` (baharu): kadar upload daripada byte sebenar, tetingkap 5 s.
- `streaming/ReconnectPolicy.java` (baharu): backoff berhad, had percubaan, tiada ulang untuk 401.
- `streaming/LiveSnapshot.java` (baharu): gambaran keadaan siaran untuk UI/notifikasi.
- `streaming/StreamingConfig.java`: validasi host, mount, username, password; medan `serverName`.
- `streaming/ShoutcastTransport.java`: password dibersihkan daripada CR/LF.
- `streaming/IcecastTransport.java`, `StreamingTransport.java`: hook peringkat AUTHENTICATING.
- `streaming/StreamingEngine.java` (ditulis semula, API awam lama dikekalkan): lihat README_FASA_6.md.
- Ujian baharu: `BitrateMeterTest`, `ReconnectPolicyTest`, `ConfigSecurityValidationTest`,
  `MockServerTransportTest`, `LiveSnapshotTest`; harness enjin `tools/jvm-harness/`.

## SELESAI TETAPI BELUM DIUJI (belum dikompil Gradle, belum di peranti)
- `service/MusicNotificationManager.java`: `buildLive(...)`, saluran "Siaran LIVE", request code 0–8.
- `service/PlayerService.java`: tindakan `STOP_LIVE`, `DISCONNECT`, `RECONNECT`, `MUSIC_TOGGLE`; wake lock;
  keselamatan mikrofon; notifikasi ERROR boleh ditutup dengan RECONNECT; `getForegroundService`.
- `MainActivity.java` + `res/layout/activity_main.xml`: tiga baris baharu (nama stesen, data dihantar, paket dibuang).
- `ui/live/LiveBroadcastActivity.java`: statistik daripada enjin, STOP aktif semasa menyambung, DISCONNECT sentiasa tersedia.
- `streaming/ServerManager.java`: `list()` tahan entri rosak, `getActiveSummary()` tanpa Keystore.
- `AndroidManifest.xml`: permission `WAKE_LOCK`. `res/values/strings.xml`: string baharu.

## DALAM PROSES
- Tiada.

## BELUM DIBUAT
- Metadata SHOUTcast (lihat TECHNICAL_AUDIT_FASA_6.md).
- Bilangan pendengar sebenar.
- `stopSelf()` servis apabila benar-benar melahu (tingkah laku Fasa lama dikekalkan).
- Pendengar perubahan rangkaian (ConnectivityManager) untuk reconnect lebih awal.

## DIHALANGI
- `gradlew :app:assembleDebug`, `:app:testDebugUnitTest`, APK: tiada rangkaian untuk memuat turun Gradle 9.6.1 dan
  tiada Android SDK dalam persekitaran ini.
- Ujian peranti (skrin dikunci, notifikasi, Home) dan ujian pelayan SHOUTcast/Icecast sebenar.

## Perubahan tingkah laku yang perlu diketahui
- DISCONNECT kini boleh dipanggil semasa LIVE (dahulu ditolak); ia menghentikan sesi dan menutup sambungan.
- Selepas reconnect automatik, audio lama yang menunggu semasa terputus dibuang supaya siaran bersambung semasa.
- Mikrofon dimatikan apabila siaran berhenti.
- Pelayan dengan host/mount/username tidak sah (contoh mengandungi `/`, ruang, `:` dalam username) kini ditolak semasa simpan/mula.

## Pembetulan selepas build pertama pengguna
- Build `:app:assembleDebug` gagal pada `mergeDebugResources`: `label_station` dan `label_data_sent` ditakrif dua kali dalam
  `strings.xml` (saya menambah entri yang sudah wujud). Salinan pendua dibuang. Semakan skrip: tiada nama string pendua,
  tiada rujukan `@string/`, `R.string`, `R.id`, `R.drawable`, `R.color` yang tidak wujud.

## Pembetulan SHOUTcast (selepas ujian peranti pertama pengguna)
Laporan peranti: `uk17freenew.listen2myradio.com:34684`, DNS OK, TCP OK, START LIVE -> ERROR "Tiada respons daripada pelayan SHOUTcast".
- **Punca (disahkan daripada sumber awam, belum disahkan pada pelayan pengguna):** login source SHOUTcast dihantar ke port
  pendengar (34684). Protokol source menggunakan port pendengar + 1 (34685). Port pendengar menutup sambungan tanpa respons.
- `ShoutcastTransport`: mencuba port n+1 dahulu, kemudian port n (untuk hos yang memaparkan port source terus). Port yang berjaya
  diingat dalam sesi (`sourcePortHint`). Password ditolak (`invalid password`/`bad password`) tidak dicuba pada port lain.
  Mesej gagal menyenaraikan port yang dicuba.
- `ServerConnectionTester`: menguji port source n+1 untuk SHOUTcast; langkah "handshake" yang tidak dijalankan kini dipaparkan
  **BELUM DIUJI** (sebelum ini salah dipaparkan GAGAL). Mesej TLS gagal menyarankan mematikan TLS.
- Skrin pertama (TCP + TLS: GAGAL, "connection closed") ialah tingkah laku dijangka: TLS diaktifkan pada port yang tidak menyokong TLS.
- Ujian baharu: `ShoutcastSourcePortTest` (5), semuanya lulus di JVM (mock). BELUM disahkan pada pelayan pengguna.

## Pembetulan kepada pembetulan SHOUTcast (bukti peranti kedua)
Konfigurasi baharu pengguna: `uk6freenew.listen2myradio.com:10644`, stream ID 1, SHOUTcast v2. **Test Source: OK** pada peranti,
menggunakan APK yang dibina SEBELUM pembetulan port n+1 (skrin Test Connection masih memaparkan label lama "GAGAL").
Maknanya handshake berjaya pada port 10644 sendiri dengan `password:#1`.
- Dakwaan saya sebelum ini ("source mesti ke port n+1") **terlalu umum**. Ia benar untuk login legacy v1 (password biasa),
  tetapi source v2 ber-stream-ID diterima pada port asas. Ralat asal pengguna lebih mungkin disebabkan stream ID 0 dan
  host/port lama, bukan port semata-mata.
- `StreamingConfig.shoutcastSourcePorts()`: v2 (stream ID > 0) -> port asas dahulu, kemudian n+1; v1 (stream ID <= 0) -> n+1 dahulu, kemudian asas.
- `ShoutcastTransport`: penolakan password pada satu port tidak lagi menghentikan percubaan pada port lain
  (protokol v1/v2 berbeza); jika semua port menolak, `AuthFailedException` dilaporkan.
- `ServerConnectionTester`: langkah "port source n+1" hanya untuk v1.
- Ujian: `ShoutcastSourcePortTest` kini 8 ujian; keseluruhan 70 / 70 lulus (JVM), harness enjin 33 / 33.

## UI premium dan DJ Mixer live (permintaan pengguna)
**Punca "lagu tidak boleh live" (ditemui melalui audit kod):**
1. Skrin DJ Mixer tiada kawalan siaran; teks lamanya menyatakan "Tiada siaran dihantar".
2. START LIVE hanya menghidupkan enjin; muzik tidak dimulakan, jadi strim senyap.
3. Giliran lagu mixer hanya disalin daripada pemain sekali (jika kosong); pilihan baharu tidak masuk.
4. Lagu terakhir menghentikan muzik; kehilangan fokus audio sementara menjeda muzik dan tidak pernah menyambungnya.
5. Tajuk/artis lagu tidak pernah dihantar ke `MetadataManager`, jadi metadata strim tidak berubah.

**Pembetulan (kod; BELUM diuji pada peranti, tiada ujian unit kerana bergantung pada Android):**
- `AudioMixerController`: giliran dimuat semula apabila tiada lagu dimuatkan; ulang semua (lalai HIDUP, boleh ditukar); pengendalian
  ralat lagu tidak berulang tanpa henti; jeda fokus sementara disambung semula; semasa siaran sibuk kehilangan fokus diabaikan
  (siaran tidak terhenti apabila aplikasi lain dibuka); `hasMusicQueue()`, `isRepeatAll()`, `setIgnoreFocusLoss()`.
- `service/LiveSessionStarter` (baharu): satu laluan memulakan siaran, dikongsi skrin Live dan DJ Mixer; memulakan muzik jika ada giliran.
- `PlayerService`: tajuk/artis lagu dihantar ke metadata strim apabila lagu bertukar; fokus diabaikan semasa siaran.
- `DjMixerActivity`: kad SIARAN (status, kadar upload, tempoh, mesej) dengan GO LIVE / STOP LIVE, dan butang Ulang semua.
- `LiveBroadcastActivity`: kawalan muzik (Main/Jeda, Seterusnya), tajuk lagu semasa, START LIVE memulakan muzik.

**UI premium (sumber sahaja, tiada perubahan ID sedia ada):**
- Palet baharu, latar skrin gradien, kad bergaris gradien (hero), chip status (LIVE merah, ERROR kuning, OFFLINE neutral),
  butang bulat dengan gaya utama/LIVE/outline, meter VU hijau-kuning-merah, seekbar gradien, tipografi (angka berlebar sama).
- Skrin Live disusun semula (pemasa besar, kawalan muzik, jubin statistik); DJ Mixer ada kad siaran; dashboard ada pengepala
  dan kad hero baharu. Semua skrin lain mewarisi gaya melalui tema.
- Butang gradien sengaja TIDAK digunakan: gabungan `MaterialButton` dan latar tersuai boleh menyebabkan butang lutsinar dan tidak dapat diuji di sini.
- Semakan skrip: tiada pendua sumber, tiada rujukan `@style/@drawable/@color/@string` atau `R.*` yang tidak wujud; semua XML boleh di-parse;
  kompilasi terhadap stub: 0 ralat dalam fail yang disentuh.

## Paparan penuh-skrin (insets) dan notifikasi (berdasarkan tangkapan skrin pengguna)
**Masalah dilihat pada peranti:** pengepala bertindih dengan jam/ikon bar status ("BLACK RADIO", "Music Library", "DJ Mixer"), dan kandungan
bawah (contoh kad KAWALAN) tertutup bar navigasi. Punca: aplikasi menyasarkan SDK 35, jadi Android memaksa edge-to-edge dan layout tidak memberi ruang
kepada bar sistem.
- `utils/SystemBars` (baharu), dipanggil selepas `setContentView` dalam kelapan-lapan skrin: paparan penuh-skrin dengan ruang (padding) mengikut
  bar status, bar navigasi, potongan skrin (notch) dan papan kekunci; bar sistem lutsinar dengan ikon cerah. Gradien latar dilukis penuh di
  belakang bar sistem (latar akar layout dibuang supaya hanya satu gradien berterusan).
- Izin notifikasi: baris "Notifikasi" dan butang "Aktifkan notifikasi siaran" pada dashboard (hanya kelihatan jika belum diberi); diminta automatik
  pada pelancaran pertama dan semasa GO LIVE (skrin Live dan DJ Mixer); jika dialog sudah ditolak, butang membuka tetapan notifikasi aplikasi.
- Notifikasi amaran heads-up (saluran "Amaran siaran", keutamaan tinggi) apabila siaran masuk status ERROR, dengan butang RECONNECT; dibatalkan
  apabila status berubah. Notifikasi LIVE sedia ada tidak berubah.
- Semakan skrip: tiada pendua sumber, tiada rujukan hilang, XML sah; kompilasi terhadap stub: 0 ralat dalam fail yang disentuh; 70/70 ujian JVM lulus.
- **BELUM DIUJI di peranti:** rupa selepas pembetulan insets (terutama peranti dengan notch, navigasi 3 butang vs gestur, dan papan kekunci pada skrin
  Edit Pelayan), dialog izin notifikasi, dan paparan amaran heads-up.
- Tidak dibuat: mod imersif (menyembunyikan bar sistem sepenuhnya). Yang dibuat ialah paparan penuh-skrin dengan bar sistem kelihatan.

## Lagu dari Library/Player tidak masuk strim (bukti pelayan sebenar dan pembetulan)
**Bukti peranti dan pelayan (pengguna):** `uk2freenew.listen2myradio.com:16129`, stream ID 0. Halaman N.A.S. Status pelayan menunjukkan
"Server is currently up and public", "Stream is up at 128 kbps", "Content Type: audio/aacp"; aplikasi memaparkan LIVE, tempoh bergerak,
kadar upload sebenar ~123-125 kbps dan data dihantar meningkat. Maknanya sambungan SHOUTcast sebenar dan penghantaran AAC-LC ADTS (label `audio/aacp`)
**berfungsi dan diterima pelayan**. Ini menggantikan status "tidak disahkan" bagi `audio/aacp` dalam audit sebelum ini (disahkan pada satu pelayan sahaja).

**Masalah:** lagu yang dimainkan dari Library/Playlist/Player hanya kedengaran dalam aplikasi, tidak pada pelayan; skrin Live memaparkan "Tiada lagu dimuatkan".
**Punca:** Library, Player, dashboard dan notifikasi menggunakan `MusicPlayerManager` (MediaPlayer tempatan, hanya keluar pembesar suara), manakala strim
hanya membawa campuran `AudioMixerController`. Dua laluan main yang berasingan.
**Pembetulan:**
- `MusicPlayerManager.BroadcastDelegate` (baharu): apabila enjin mixer berjalan, `setQueue/play/pause/togglePlayPause/next/previous/stop` dialihkan kepada mixer,
  dan `getState/getIndex/getCurrentTrack/getPositionMs/getDurationMs/isPlaying` membaca daripada mixer. Maka Library, Playlist, Player, dashboard dan butang
  notifikasi semuanya menyiarkan tanpa mengubah UI mereka. `seekTo` diabaikan semasa mod siaran.
- `AudioMixerController` melaksanakan delegasi; panggilan dalaman kepada pemain tempatan menggunakan `pauseLocal()/isLocallyPlaying()/getLocalIndex()` supaya tiada gelung rekursi.
- Apabila enjin dimulakan sambil pemain tempatan sedang memainkan lagu, lagu diserahkan kepada mixer (bermula dari awal lagu).
- `previousMusic`: ulang lagu semasa jika sudah >3 saat, selain itu lagu sebelumnya.
- `PlayerService`: memasang delegasi, dan memberitahu UI pemain apabila mixer berubah.
- Skrin Live dan DJ Mixer: butang "Pilih lagu dari Library".
**Diuji:** harness JVM 17/17 pada `MusicPlayerManager` sebenar dengan delegasi palsu (penghalaan, keadaan, tiada gelung, tiada pengalihan apabila tidak aktif); 70/70 ujian lain.
**BELUM DIUJI di peranti:** lagu sebenar sampai ke pendengar luar selepas dipilih dari Library semasa LIVE; kelakuan butang Player/dashboard semasa siaran.
**Had yang diketahui:** seek dan shuffle tidak berfungsi semasa mod siaran; apabila enjin dihentikan, pemain tempatan kembali menunjukkan keadaan lamanya.
**Masih BELUM DIBUAT:** metadata SHOUTcast. Medan "Current Song" pada halaman pelayan akan kekal kosong walaupun lagu bermain, kerana kaedah standard
(`admin.cgi?pass=...`) meletakkan password dalam URL (dilarang spesifikasi). Pilihan selamat yang boleh dilaksanakan kemudian: tetapan "password admin" berasingan
dan permintaan HTTP dengan pengepala Basic auth (bukan dalam URL), belum disahkan terhadap Listen2MyRadio.

## Mikrofon bising dan lagu jadi perlahan semasa mikrofon hidup (laporan pengguna)
**Aduan:** apabila mikrofon dihidupkan sangat bising sehingga sukar berDJ, dan lagu latar menjadi perlahan; apabila mikrofon dimatikan lagu kuat semula.

**Punca (daripada audit kod; belum disahkan di peranti kerana tiada rakaman audio):**
1. Mixer memainkan campuran pada pembesar suara (monitor) sementara mikrofon telefon yang sama merakam: gelung maklum balas (gema/bising).
2. Campuran menggunakan limiter yang **menurunkan gain keseluruhan campuran** setiap kali puncak melebihi skala penuh. Maklum balas dan bunyi bilik mencetuskannya,
   jadi lagu turut direndahkan semasa mikrofon hidup dan kembali apabila mikrofon dimatikan. Mixer tidak mempunyai ducking; ini kesan limiter.
3. Mikrofon tanpa penapis (gemuruh rendah, bunyi bilik), tanpa noise gate; dan `AudioBuffer.read` tidak menunggu, jadi bacaan separa diisi sifar di tengah ketulan
   (suara putus-putus) dan kelewatan mikrofon boleh bertambah.

**Pembetulan:**
- `AudioMixerEngine`: limiter dibuang; diganti `SoftClipper` (lagu di bawah lutut 80% tidak diubah, jadi tidak lagi direndahkan oleh puncak mikrofon).
- `MicProcessor` (baharu): high-pass 80 Hz dan noise gate (histeresis, hold 120 ms, serangan 3 ms, lepasan 120 ms, tanpa klik); boleh dimatikan.
- `MicFeed` (baharu): priming, pudar keluar semasa underrun, dan pembuangan sampel lama apabila kelewatan >4 ketulan (tiada sifar di tengah aliran, kelewatan terhad).
- `AudioBuffer.discard()`; penimbal mikrofon 4096 -> 8192 supaya MicFeed yang mengawal limpahan.
- **Monitor:** AudioTrack volume 0 apabila dimatikan (strim dan pengawalan masa tidak terjejas). Monitor dimatikan AUTOMATIK apabila mikrofon hidup tanpa fon telinga
  (`HeadsetDetector`: berwayar, Bluetooth, USB; dipantau melalui `AudioDeviceCallback`), dengan mesej dan nota pada skrin; dipulihkan apabila fon telinga dipasang atau mikrofon dimatikan.
- `MicrophoneEngine`: peredam bising dan pembatal gema perkakasan dipasang jika tersedia (kegagalan diabaikan).
- DJ Mixer: butang "Monitor: HIDUP/MATI" dan "Noise gate: HIDUP/MATI".
**Diuji (JVM):** 17 ujian baharu (MicProcessor, SoftClipper, MicFeed); keseluruhan 87/87; harness delegasi 17/17; harness enjin 33/33.
**BELUM DIUJI di peranti:** kualiti bunyi sebenar. Ambang noise gate (buka ~-41 dBFS, tutup ~-45 dBFS) ialah anggaran, boleh terlalu ketat bagi suara perlahan atau terlalu longgar bagi
mikrofon bising; butang Noise gate boleh mematikannya. Kesan perkakasan (NS/AEC) berbeza antara peranti.
**Had:** tanpa fon telinga, pengguna tidak mendengar campuran pada telefon semasa mikrofon hidup (dengan sengaja, untuk elak gema); strim tidak terjejas.

## Library manual, folder, dan pemilih lagu (request) dalam DJ Mixer (permintaan pengguna)
**Permintaan:** (1) tambah lagu secara manual kerana imbasan automatik turut memasukkan nota suara WhatsApp; (2) folder buatan sendiri (contoh Lagu Dusun,
Lagu Melayu, Lagu Murut, Lagu English, Lagu AutoDJ, Lagu GeminiFM, Lagu AI Sendiri, Lagu Promo), boleh dicipta kosong; (3) DJ Mixer ada pilihan lagu untuk main
terus (permintaan pendengar), bukan Next sahaja.

**Library manual (tiada imbasan MediaStore lagi):**
- `music/LibraryModel` (tulen, diuji): folder + lagu, pengesahan nama (tidak kosong, maks 40 aksara, tiada aksara kawalan, tiada pendua tanpa mengira huruf besar/kecil,
  ruang dinormalkan), tambah/pindah/buang lagu, padam folder (lagu kekal sebagai "Tanpa folder"), folder cadangan (lapan nama di atas, dilangkau jika sudah ada).
- `music/LibraryStore`: simpanan JSON dalam SharedPreferences; data rosak tidak menyebabkan crash (satu entri rosak dilangkau; keseluruhan rosak = library kosong).
- `music/TrackImporter`: membaca tajuk/artis/album/tempoh/saiz daripada fail yang dipilih (thread latar); fail bukan audio dilangkau; tajuk jatuh balik kepada nama fail.
- `LibraryActivity` ditulis semula: jubin folder (Semua, Tanpa folder, folder anda, + Folder), butang **Tambah lagu** (pemilih fail sistem, boleh pilih banyak fail,
  masuk ke folder yang sedang dipilih), **Urus folder** (tukar nama, padam), tekan lama pada lagu: tambah ke My Playlist / pindah ke folder / buang dari library
  (fail tidak dipadam). Carian dan susunan A-Z/Z-A dikekalkan. Tiada izin storan diperlukan untuk menambah lagu; akses fail disimpan dengan `takePersistableUriPermission`.
- Dashboard: "Jumlah lagu dalam library" kini mengira library manual.

**Pemilih lagu dalam DJ Mixer:** kad "Pilih lagu (request)" dengan jubin folder, carian, dan senarai. Ketuk lagu = main sekarang (enjin mixer dimulakan jika belum, jadi lagu
disiarkan); giliran ialah senarai yang dipaparkan, maka Next kekal dalam folder itu. Butang **Seterusnya** menyisipkan lagu selepas lagu semasa (jika tiada lagu dimainkan, lagu
terus dimainkan). `MusicPlayerManager.insertNext` dan `BroadcastDelegate.insertNext` (mixer menyisip pada kedudukan sama).

**Diuji (JVM):** 13 ujian `LibraryModel`; harness delegasi 20/20 (termasuk `insertNext`); keseluruhan 100/100; harness enjin 33/33. Semakan sumber: tiada pendua/rujukan hilang;
kompilasi terhadap stub: 0 ralat dalam fail yang disentuh.
**BELUM DIUJI di peranti:** pemilih fail sistem (pelbagai fail), keizinan berterusan selepas aplikasi dibuka semula, pembacaan metadata fail sebenar, dialog folder, senarai request
semasa LIVE (ketuk dan Seterusnya), skrol senarai di dalam skrin DJ Mixer, rupa jubin folder.
**Perlu diketahui:** library lama (hasil imbasan) tidak lagi dipaparkan; lagu dalam My Playlist kekal. Lagu lama dalam playlist yang menggunakan URI MediaStore masih memerlukan izin audio
untuk dimain. Fail yang dipilih daripada penyedia tertentu (contoh sesetengah aplikasi awan) mungkin tidak boleh dikekalkan akses; aplikasi memberi amaran jika `takePersistableUriPermission` gagal.
Pelbagai folder untuk satu lagu tidak disokong (satu lagu, satu folder).

## Pembetulan ralat build: TrackImporter (selepas build pengguna)
- Build `:app:compileDebugJavaWithJavac` gagal: `TrackImporter.java:88: unreported exception IOException` pada `MediaMetadataRetriever.release()`.
  Pada compileSdk 35 `release()` melempar `IOException`. Dalam pusingan sebelumnya saya membuang `catch (IOException)` berdasarkan ingatan yang salah; kini dipulihkan
  (`catch (RuntimeException | IOException)`).
- **Kelemahan kaedah semakan saya (dibaiki):** semakan kompilasi terhadap stub Android hanya melaporkan ralat atribusi (simbol/jenis). `javac` melangkau analisis aliran
  (pengecualian tidak ditangkap, `return` hilang, pembolehubah belum diinisialisasi) apabila ada ralat simbol di tempat lain, jadi kategori ini tidak pernah disemak.
  Kini semakan menggunakan `-XDshould-stop.ifError=FLOW` pada semua fail sumber. Diuji: ralat asal dimasukkan semula dalam salinan sementara dan dikesan pada baris yang sama
  dengan ralat build; versi yang dibetulkan bersih. Satu laporan tinggal ialah `AudioEncoder.java:69` (kod Fasa 5 yang sudah dibina dengan jayanya): positif palsu kerana stub
  tidak mengisytiharkan `IOException` pada `MediaCodec.create...ByType`.
- **Batasan yang kekal:** stub ialah anggaran saya terhadap API Android sebenar; tandatangan atau pengecualian yang tersilap dalam stub boleh menyembunyikan ralat. Build Gradle anda
  tetap pengesah sebenar.

## Menu navigasi (laci) pada dashboard (permintaan pengguna)
**Permintaan:** menu nav bertajuk "Main Menu", kumpulan "Playlist": My Playlist, DJ Mixer, Music Library.
- Dashboard dibungkus dalam `DrawerLayout` (tersedia melalui Material 1.11, tiada perubahan Gradle). Butang menu (ikon tiga garis) di sebelah kiri pengepala atau leret dari tepi kiri
  membuka laci "Main Menu" dengan seksyen "Playlist" dan tiga item beserta ikon (My Playlist, DJ Mixer, Music Library).
- Memilih item menutup laci dan membuka skrin berkenaan. Butang Back menutup laci dahulu sebelum keluar; laci ditutup apabila skrin ditinggalkan.
- Sumber baharu: ikon vektor (`ic_menu`, `ic_nav_playlist`, `ic_nav_mixer`, `ic_nav_library`; sintaks `pathData` disahkan dengan penghurai), `bg_drawer`, `bg_nav_item`, gaya `Widget_BRDJ_NavItem`.
- Butang sedia ada dalam kad Playlist pada dashboard dikekalkan (tiada yang dibuang).
- **Semakan:** tiada pendua/rujukan sumber hilang, semua ID `MainActivity` wujud dalam layout, XML sah, 0 ralat dalam `MainActivity` terhadap stub (analisis aliran dipaksa), 100/100 ujian JVM.
- **BELUM DIUJI di peranti:** rupa dan gerak laci, leret tepi kiri (boleh bercanggah dengan gerak isyarat kembali sistem pada peranti tertentu; butang menu sentiasa berfungsi), butang Back,
  jarak laci dengan bar status (laci berada di dalam ruang selamat bar sistem).
- **Tidak dibuat:** laci pada skrin lain (Library, Mixer, Playlist, Live masih guna butang Kembali); item lain (Siaran LIVE, Player, Konfigurasi Pelayan) tidak dimasukkan kerana tidak diminta.

## Struktur halaman baharu: bar tab bawah, halaman berasingan (permintaan pengguna)
**Masalah (tangkapan skrin):** dashboard ialah satu halaman sangat panjang yang menggabungkan status, pemain, suis, volum, meter, pilihan pelayan dan playlist; sukar skrol.
**Penyelesaian:** lima halaman berasingan dengan bar tab bawah (`view_bottom_nav`, `ui/nav/BottomNav`), setiap satu dengan kandungan dan pengepalanya sendiri:
- **Beranda** (`MainActivity` ditulis semula): status siaran (LIVE/OFFLINE, tempoh, kadar upload, data), butang START/STOP LIVE terus (memulakan mixer dan muzik), butiran siaran,
  pemain mini, empat jubin ringkasan (pelayan, stesen, library, playlist), dan banner izin notifikasi (hanya jika belum diberi). Suis mic/muzik, volum, meter dan pilihan pelayan dibuang
  daripada Beranda (cuma menduplikasi Mixer/Pelayan; volum dashboard sebelum ini hanya kosmetik).
- **Mixer**: kad Siaran dan Enjin kekal di atas; di bawahnya tab dalaman **Muzik | Request | Mikrofon | Master** (satu bahagian pada satu masa, jadi halaman tidak panjang).
- **Library**, **Playlist**, **Pelayan**: pengepala halaman baharu dan bar tab; butang Kembali dibuang (kini tab). Beranda sentiasa akar susunan skrin: Back dari tab lain kembali ke Beranda;
  menukar tab menggantikan tab semasa (tiada penimbunan skrin).
- Menu laci (Main Menu) digantikan oleh tab, kerana ketiga-tiga itemnya kini tab sendiri. Sumber laci (ikon, `bg_drawer`) masih ada tetapi tidak digunakan.
- Halaman Siaran (Live), Player dan Edit Pelayan kekal sebagai halaman terperinci dengan butang Kembali (tidak disusun semula dalam pusingan ini).
**Semakan:** tiada pendua/rujukan sumber hilang; setiap aktiviti menemui semua ID dalam layoutnya sendiri; 0 ralat dalam fail yang disentuh terhadap stub (analisis aliran dipaksa); 100/100 ujian JVM.
**BELUM DIUJI di peranti:** rupa dan jarak setiap halaman, bar tab (penunjuk terpilih, kedudukan di atas bar navigasi sistem), tab dalaman mixer, kelakuan Back, dan butang START/STOP LIVE di Beranda.

## Keutamaan tinggi daripada senarai pengguna: rangkaian, servis, pendengar, metadata, ikon
**Semakan dakwaan dalam ringkasan sebelum bertindak:** dakwaan "izin notifikasi hanya diminta di LibraryActivity" **sudah usang**: ia diminta pada pelancaran pertama dan START LIVE di Beranda,
serta di Live, Mixer dan Library (tiada perubahan diperlukan). Dakwaan lain disahkan benar (tiada stopSelf, WifiLock, pendengar rangkaian, metadata SHOUTcast, ikon; `minifyEnabled false`).

**1. Pendengar rangkaian (`ConnectivityManager`) + sambung semula lebih awal**
- `PlayerService` memantau rangkaian utama selagi siaran sibuk (permission baharu `ACCESS_NETWORK_STATE`, permission biasa). `StreamingEngine` mendapat `onNetworkLost()`, `onNetworkChanged()`, `onNetworkAvailable()`:
  rangkaian hilang atau bertukar menutup sambungan lama serta-merta (tidak menunggu tulis gagal/watchdog 10 s) dan percubaan seterusnya tidak menunggu backoff; jika siaran sudah ERROR kerana putus
  (bukan ralat pengesahan, dan pengguna tidak menekan STOP) ia disambung semula sendiri apabila rangkaian pulih.
- **Diuji (harness JVM, 11 semakan baharu):** pulih dalam 26-227 ms selepas isyarat rangkaian walaupun backoff berikutnya 8 saat; ERROR -> LIVE sendiri; 401 semasa reconnect tidak diulang oleh isyarat rangkaian.
  **BELUM DIUJI:** panggilan balik `ConnectivityManager` sebenar pada peranti (Wi-Fi mati/hidup, bertukar ke data mudah alih).

**2. `stopSelf()` apabila benar-benar melahu:** selepas 45 saat tanpa muzik, mixer, mikrofon atau siaran, servis berhenti (jika UI masih terikat ia dimusnahkan apabila UI melepaskan ikatan). Selepas ERROR dengan butang
RECONNECT pada notifikasi, servis dikekalkan sehingga 10 minit. BELUM DIUJI di peranti.

**3. `WifiLock`:** diambil semasa siaran sibuk pada Android 13 ke bawah (`FULL_HIGH_PERF`). **Pada Android 14 ke atas tiada kunci diambil** kerana mod itu tidak lagi berfungsi dan mod latensi rendah hanya berkesan
semasa skrin hidup; jadi di sana perlindungan skrin-dikunci bergantung pada foreground service dan `PARTIAL_WAKE_LOCK`. Keberkesanan pada skrin dikunci lama belum diuji.

**4. Bilangan pendengar sebenar (`ListenerStats`):** titik akhir awam tanpa password: SHOUTcast v1 `/7.html` (dengan User-Agent Mozilla), SHOUTcast v2 `/stats?sid=N&json=1` (jatuh balik ke `/7.html`), Icecast `/status-json.xsl`.
Dipungut setiap 15 saat (pertama 3 saat selepas LIVE) pada thread daemon; tiga kegagalan berturut-turut = tidak diketahui; tidak menjejaskan siaran. Dipaparkan pada Beranda ("N pendengar") dan halaman Live.
**Diuji:** 12 ujian unit (penghurai, pelanggan HTTP terhadap pelayan palsu, jatuh balik, status ICY, pelayan tidak dapat dicapai) + 3 semakan harness enjin. **BELUM DIUJI** terhadap pelayan sebenar; titik akhir v2
(`/stats?sid=N&json=1`) dan format `/7.html` pada Listen2MyRadio belum disahkan. Halaman status hos `uk2freenew` ialah N.A.S. v1, jadi `/7.html` paling mungkin berfungsi di sana.

**5. Metadata SHOUTcast v2:** `admin.cgi?sid=N&mode=updinfo&song=...` dengan pengepala **Authorization: Basic** (pengguna `admin`); password admin TIDAK dalam URL. Medan baharu "Password admin (pilihan)" pada skrin Edit Pelayan,
disulitkan dengan Android Keystore seperti password source (`adminPasswordEnc`). Tajuk dikodkan URL (tiada suntikan header). **Tidak disokong pada SHOUTcast v1 (stream ID 0)** kerana v1 hanya menerima
password dalam URL (dilarang spesifikasi); tidak dihantar jika password admin kosong. **Diuji:** 8 ujian (pembinaan permintaan, penyulitan URL, hujung-ke-hujung dengan pelayan palsu, kegagalan ditelan).
**BELUM DIUJI** terhadap pelayan sebenar; sama ada Listen2MyRadio menerima Basic auth pada `admin.cgi` belum disahkan.

**6. Ikon aplikasi:** ikon adaptif (latar gradien, simbol siaran putih; lapisan monokrom untuk ikon bertema Android 13+) ditetapkan pada `android:icon` dan `roundIcon`. `minSdk 26` jadi PNG tidak diperlukan. Rupa belum dilihat di peranti.

**Tidak dibuat (keputusan atau skop):** release build dengan ProGuard/R8 (`minifyEnabled` kekal false; menghidupkannya tanpa ujian peranti berisiko merosakkan aplikasi); metadata SHOUTcast v1 (perlu keputusan anda
tentang password dalam URL); EQ, mod AutoDJ, splash screen.
**Semakan:** 120 ujian unit lulus, harness enjin 51/51, harness delegasi 20/20; tiada pendua/rujukan sumber hilang; setiap aktiviti menemui ID dalam layoutnya; 0 ralat dalam fail yang disentuh terhadap stub (analisis aliran dipaksa).

## Mod AutoDJ (item "AutoDJ mode" daripada senarai; dipilih sebagai lalai kerana berkait dengan folder Lagu AutoDJ/Lagu Promo anda)
- `music/AutoDjPlanner` (tulen, diuji): merancang giliran daripada satu kumpulan lagu. Setiap pusingan memainkan semua lagu sekali (dikocok jika dipilih); tiada lagu sama berturutan, termasuk pada
  sempadan pusingan; jingle disisip selepas setiap N lagu (dikira berterusan merentasi pusingan) dan diputar melalui semua jingle sebelum mengulang, tanpa jingle sama berturutan; panjang giliran sekurang-kurangnya
  300 item (automatik) dan dihadkan 2000.
- DJ Mixer, tab **Request**: kad **AutoDJ** di atas senarai lagu. "Mulakan AutoDJ: <folder>" menggunakan folder yang dipilih pada jubin folder (Semua, Tanpa folder atau folder anda); **Kocok** HIDUP/MATI; **Jingle**
  MATI/3/5/8 lagu. Folder bernama **Lagu Promo** (tanpa mengira huruf besar/kecil) ialah sumber jingle dan tracknya tidak dimainkan sebagai lagu biasa. Tetapan disimpan. Enjin mixer dimulakan jika belum, supaya disiarkan.
- Mulakan AutoDJ memuatkan giliran melalui pemain (`playQueue`), jadi Next, notifikasi dan metadata lagu berfungsi seperti biasa. Apabila giliran habis, "Ulang semua" (lalai HIDUP) mengulang dari awal giliran yang sama.
- **Diuji (JVM):** 11 ujian `AutoDjPlannerTest` (300 benih untuk ulangan serta-merta, selang jingle tepat, putaran jingle, had, penentuan benih); keseluruhan 131/131. **BELUM DIUJI di peranti:** kad AutoDJ, giliran sebenar,
  dan kelakuan pada penghujung giliran.
- **Had:** ini bukan AutoDJ tanpa pengawasan (tiada mula siaran automatik, tiada penjadualan waktu); ia merancang dan memainkan giliran apabila anda menekan butang. Tiada "henti AutoDJ" berasingan: gunakan jeda/henti muzik.
