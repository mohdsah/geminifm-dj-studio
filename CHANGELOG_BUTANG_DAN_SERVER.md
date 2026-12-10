# CHANGELOG — Pembetulan butang dan pemisahan SHOUTcast / Icecast

## Dibetulkan
- **Suis MIC dan MUSIC di dashboard** sebelum ini dikunci dan tiada logik. Kini disambungkan ke DJ Mixer:
  - MIC ON: mikrofon dihidupkan dalam mixer. Jika permission belum diberikan atau mixer belum berjalan, halaman DJ Mixer dibuka supaya pengguna boleh memberi permission dengan penerangan.
  - MUSIC ON: muzik mixer dimainkan. Jika mixer belum berjalan, halaman DJ Mixer dibuka.
  - Suis mengikut keadaan sebenar mixer dan dikemas kini apabila keadaan berubah.

## Dipisahkan: SHOUTcast dan Icecast
- Borang pelayan kini hanya menunjukkan medan jenis yang dipilih:
  - **SHOUTcast:** Stream ID sahaja.
  - **Icecast:** Mount point dan Username sahaja.
- Medan yang sepunya: nama pelayan, jenis, host, port, TLS, password, bitrate, nama stesen.
- Semasa simpan, medan jenis lain dikosongkan:
  - SHOUTcast disimpan dengan mount dan username kosong.
  - Icecast disimpan dengan Stream ID = 0.
- Senarai pelayan dan halaman LIVE memaparkan "stream N" untuk SHOUTcast, dan mount point untuk Icecast.
- Isi lalai Icecast (`/live`, `source`) hanya diisi untuk Icecast.

## Semakan butang
Setiap butang dalam setiap layout disemak dengan listener Java-nya. Butang yang kelihatan tiada listener dalam semakan automatik ternyata positif palsu, kerana ID yang sama muncul dalam banyak fail. Semakan manual mengesahkan semuanya disambungkan.

## Belum diuji
- Build APK dan ujian pada peranti belum dijalankan.
- Protokol SHOUTcast dan Icecast belum diuji dengan pelayan sebenar.
