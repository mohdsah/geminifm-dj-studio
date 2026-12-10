# Versi 1.1.0 (versionCode 2): penjenamaan GEMINIFM

- Nama app: **GEMINIFM DJ STUDIO**. Tajuk skrin utama, notifikasi dan nama stesen asal: **GEMINIFM**.
- Profil pelayan lama yang masih menyimpan nama stesen "BLACK RADIO" ditukar kepada "GEMINIFM" semasa dimuat (nama lain yang anda tetapkan sendiri tidak diubah).
- User-Agent, nama wake lock dan tema dinamakan semula (GeminiFM).
- `applicationId`/pakej **kekal `com.black.radiodj`** supaya app boleh dikemas kini di atas versi lama tanpa kehilangan profil pelayan, playlist dan tetapan.
  (Menukar applicationId menjadikannya app berasingan.)
- Termasuk: playlist berbilang, AutoDJ berterusan 24 jam, AutoDJ mengalah kepada DJ, Mod DJ ambil alih (lihat `CHANGELOG_PLAYLIST_AUTODJ.md`).
- Folder projek dan zip: GeminiFMDJStudioJava.

# Versi 1.2.0 (versionCode 3): splash screen, semakan versi, isi awal pelayan

- **Profil pelayan baharu** diisi awal: SHOUTcast, `uk2freenew.listen2myradio.com`, port `16129`, stream ID 0, 128 kbps, nama stesen GEMINIFM.
  Hanya katasandi perlu dimasukkan (katasandi tidak disimpan dalam app). Profil sedia ada tidak diubah. Nilai lalai boleh diubah dalam `strings.xml` (`default_server_host`, `default_server_port`).
- **Splash screen** dengan logo, bar memuatkan dan nombor versi; ia menjadi skrin pembuka app (SplashActivity), kemudian membuka skrin utama.
- **Semakan versi**: ketika splash, app memuat turun fail `version.json` (HTTPS sahaja, tamat masa 4 saat) dan membandingkan `versionCode`.
  - Tetapkan URL dalam `strings.xml` pada `version_check_url`. **Kosong = tiada semakan** (splash tetap dipaparkan).
  - Format fail: `{"versionCode":4,"versionName":"1.3.0","url":"https://.../GeminiFM.apk","message":"Apa baharu","force":false}`
  - Ada versi lebih tinggi: dialog Kemas kini / Kemudian (versi yang ditolak tidak ditanya lagi). `"force":true` = tiada butang Kemudian.
  - Tiada rangkaian, ralat atau fail rosak: app terus dibuka; semakan tidak pernah menyekat penggunaan. Pautan bukan-HTTPS diabaikan.
- Naik versi: 1.2.0 (versionCode 3).
- Ujian: 8 ujian VersionChecker (JVM) lulus. Skrin splash tidak diuji di peranti.

# Versi 1.3.0 (versionCode 4): crossfade AutoDJ dan AutoDJ bermula semula sendiri

## Crossfade antara lagu (Mixer > AutoDJ > butang "Crossfade")
- Pilihan: MATI (asal), 2, 4 atau 6 saat. **Lalai MATI**; hidupkan dan uji dahulu pada peranti.
- Penghujung lagu ditahan sepanjang tempoh crossfade; apabila lagu tamat, lagu seterusnya dibuka pada decoder yang sama dan dicampur
  (kuasa sama: lagu lama cos, lagu baharu sin). Tiada penghentian/permulaan sumber, jadi **tiada jeda senyap**.
- Lagu lebih pendek daripada tempoh crossfade (contoh jingle) disambung tanpa jeda tetapi tanpa pertindihan.
- Hanya untuk AutoDJ. Main manual kekal potong terus (DJ yang kawal). Pada penghujung satu pusingan AutoDJ (perancangan semula) ada jeda biasa sekali.
- Jika lagu seterusnya gagal dibuka, kembali kepada kelakuan biasa (lagu ditandakan rosak dan dilangkau seperti sebelum ini).
- Perubahan tempoh berkuat kuasa pada lagu seterusnya yang dimulakan.

## AutoDJ bermula semula sendiri
- App mengingati bahawa AutoDJ sedang berjalan (sumber, kocok, jingle, crossfade dan sama ada siaran ke pelayan). Niat ini **dipadam apabila anda sendiri
  menghentikan** AutoDJ (butang Hentikan AutoDJ, mematikan enjin, menukar giliran secara manual, atau Stop Live untuk siaran).
- **Servis dimatikan Android**: servis kini START_STICKY semasa AutoDJ aktif; jika sistem memulakannya semula, AutoDJ dan siaran disambung semula.
- **Pemantau 30 saat** dalam servis: jika AutoDJ mahu siaran tetapi sambungan gagal/terputus (contoh percubaan sambung semula telah habis, atau DJ baru habis),
  ia menyemak `/7.html` dan menyambung semula hanya jika tiada sumber lain di pelayan.
- **Telefon dihidupkan semula**: BootReceiver menyambung semula AutoDJ pada Android 12-14. **Android 15 menyekat** servis audio dimulakan dari boot,
  jadi app memaparkan notifikasi "AutoDJ terhenti, ketuk untuk sambung".
- **Membuka app**: jika AutoDJ sepatutnya berjalan tetapi tidak, splash mengira 5 saat (butang Batal) kemudian menyambungnya.
- Butang **Bateri**: membuka tetapan penjimatan bateri supaya Android tidak mematikan app. Sangat disyorkan untuk siaran 24 jam; pada sesetengah jenama (Samsung, Xiaomi, Oppo)
  juga hidupkan "Auto-start" / "Benarkan berjalan di latar belakang" dalam tetapan telefon.

## Had
- Tiada cara bagi Android membenarkan app audio bermula sendiri sepenuhnya dari boot pada Android 15+; notifikasi ketuk ialah satu-satunya laluan sah.
- Jika pengguna menutup paksa (Force stop) app, Android tidak membenarkan apa-apa bermula semula sehingga app dibuka lagi.
- Diuji: 59 ujian JVM lulus, termasuk simulasi crossfade dengan MediaCodec palsu (`tools/jvm-harness/crossfade-sim`). Belum diuji pada MediaCodec/peranti sebenar.
