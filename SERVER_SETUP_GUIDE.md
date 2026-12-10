# Panduan Menyediakan Maklumat Pelayan

Panduan ini menerangkan maklumat yang diperlukan untuk menyambungkan GEMINIFM DJ STUDIO ke pelayan radio. **Jangan masukkan password sebenar dalam laporan, tangkapan skrin, atau mesej sokongan.**

## Maklumat yang diperlukan

| Maklumat | Contoh | Dari mana |
|---|---|---|
| Host atau IP | `radio.contoh.my` atau `203.0.113.10` | Penyedia hosting atau pentadbir pelayan |
| Port source | `8000` (Icecast lalai), SHOUTcast berbeza mengikut pemasangan | Konfigurasi pelayan |
| Password source | (rahsia) | Konfigurasi pelayan atau pembekal hosting |
| Username | `source` (Icecast lalai) | Konfigurasi Icecast; SHOUTcast biasanya tiada username |
| Mount point | `/live` | Konfigurasi Icecast; wajib untuk Icecast |
| Stream ID | `1`, `2`, dan seterusnya | Konfigurasi SHOUTcast v2 jika berbilang stream |
| Format audio | AAC-LC dalam ADTS | Tetap dalam aplikasi |
| Bitrate | 64, 96, 128 atau 192 kbps | Pilih berdasarkan had pelayan |

## Icecast
1. Semak fail `icecast.xml` pelayan.
2. Cari bahagian `<authentication>` dan `<source-password>`. Itulah password source.
3. Pastikan mount point wujud atau dibenarkan dibuat oleh source.
4. Pastikan `Content-Type` yang diterima termasuk AAC. Jika pelayan menolak `audio/aac`, semak sokongan AAC pada versi Icecast anda.
5. Pastikan port yang dibuka di firewall ialah port source.

## SHOUTcast
1. Semak konfigurasi DNAS: port, password, dan had bitrate.
2. Jika guna SHOUTcast v2 dengan berbilang stream, catat Stream ID.
3. Pastikan pelayan menyokong AAC (audio/aacp). Jika tidak, pilih pelayan atau format lain.

## Keselamatan
- Gunakan TLS jika pelayan menyokongnya.
- Tukar password source secara berkala.
- Jangan kongsi password melalui chat atau e-mel tanpa enkripsi.
- Jika password bocor, tukar serta-merta dalam konfigurasi pelayan dan kemas kini aplikasi.

## Menguji sambungan
1. **Test Connection** menguji DNS, TCP, dan TLS. Ia tidak menguji pengesahan.
2. **Test Source** menguji pengesahan sebenar. Lakukan ini hanya apabila tiada siaran berjalan pada mount itu, atau ketika anda bersedia.
