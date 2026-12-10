# Upgrade Playlist berbilang + AutoDJ 24 jam

## Playlist (tab Playlist)
- Beberapa playlist: **My Playlist**, **AutoDJ** (tetap) dan playlist kategori buatan sendiri (contoh Dusun, Iban, Melayu) melalui chip **+ Playlist**.
  Setiap playlist ada senarai lagunya sendiri, jadi lagu tidak bercampur.
- Urus: namakan semula, padam, kosongkan. My Playlist dan AutoDJ tidak boleh dipadam/dinamakan semula.
- **+ Folder**: tambah semua lagu daripada satu folder Library ke playlist terpilih (lagu sedia ada dilangkau).
- Tekan lama pada lagu: Naik, Turun, Pindah, Salin ke playlist lain, Buang.
- Kocok & Main. Library: "Tambah ke playlist…" kini bertanya playlist sasaran.
- Data lama (satu My Playlist) dimigrasi automatik; kunci lama tidak dipadam.

## AutoDJ (tab Mixer > Request)
- Sumber: playlist **AutoDJ** jika ada lagu, jika tidak folder yang dipilih (kelakuan lama).
- **Berterusan**: apabila giliran habis, dijana semula (dikocok semula jika Kocok HIDUP), senarai sumber dibaca semula
  (lagu baharu masuk), dan lagu pertama tidak sama dengan lagu terakhir sebelumnya.
- Lagu yang gagal dimainkan ditandakan dan dilangkau pada pusingan seterusnya; AutoDJ berhenti hanya selepas 10 kegagalan berturutan.
- Butang **Hentikan AutoDJ**. Menukar giliran secara manual (contoh main dari playlist kategori) menghentikan AutoDJ dengan mesej.

## Belum dibuat / had
- Crossfade/gapless: masih ada jeda singkat antara lagu (decoder dimulakan selepas lagu tamat).
- AutoDJ tidak bermula semula sendiri jika servis dimatikan oleh sistem atau aplikasi ditutup paksa.
- Tidak diuji di peranti. Logik model/planner diuji di JVM (semua lulus); kod UI/mixer disemak kompilasi terhadap stub sahaja.

# Perkongsian pelayan: AutoDJ 24 jam + ramai DJ (SHOUTcast)

## Cara guna
- **Telefon AutoDJ**: profil pelayan biasa. Jangan aktifkan "Mod DJ". Mulakan AutoDJ seperti biasa.
- **Telefon DJ**: edit profil pelayan, isi **Password admin** (pengguna `admin`) dan aktifkan **Mod DJ: ambil alih daripada AutoDJ**.
  Tekan Start Live seperti biasa; jika ada sumber lain, ia diputuskan dahulu melalui `admin.cgi?mode=kicksrc` (Basic auth, password tidak dalam URL).
- Selepas DJ Stop Live, AutoDJ menyambung semula sendiri (muzik AutoDJ terus berjalan di telefonnya sepanjang masa itu).

## Cara ia berfungsi
- AutoDJ yang terputus semasa AutoDJ aktif **tidak terus merebut semula**. Ia membaca `/7.html` (streamstatus) setiap 5 saat; selagi ada sumber lain ia menunggu
  (tidak dikira sebagai percubaan sambung semula). Ia menyambung hanya selepas **dua bacaan kosong berturutan (4 saat)** supaya tidak merebut pada saat DJ baru memutuskannya.
- Jika status pelayan tidak dapat dibaca (contoh rangkaian putus), AutoDJ guna sambung semula biasa.
- DJ: jika sumber sedia ada, kick, tunggu 1.5 saat, semak semula (maksimum 4 kick) kemudian sambung. Jika DJ terputus dan AutoDJ sempat merebut, DJ mengambil alih semula pada percubaan sambung semula.

## Had
- Tidak dapat membezakan AutoDJ daripada DJ lain: DJ yang Start Live akan memutuskan **sesiapa** yang sedang siaran. Sepakat dalam kumpulan DJ.
- Setiap DJ memegang password admin pelayan; tukar katasandi jika seorang DJ berhenti.
- Diuji dengan pelayan SHOUTcast palsu di JVM (11 ujian lulus). Belum diuji pada Listen2MyRadio sebenar dan peranti.
