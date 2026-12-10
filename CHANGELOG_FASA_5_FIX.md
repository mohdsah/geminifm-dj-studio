# CHANGELOG — Pembetulan Fasa 5 (UI pelayan dan LIVE)

## Ditambah
- **ServerConfigActivity**: senarai pelayan tersimpan. Klik = jadikan aktif. Tekan lama = Edit, Test Connection, Test Source, atau Padam (dengan pengesahan).
- **ServerEditActivity**: borang tambah dan edit pelayan (SHOUTcast atau Icecast, host, port, TLS, mount, stream ID, username, password, bitrate, nama stesen). Validasi sebelum simpan.
- **LiveBroadcastActivity**: halaman LIVE. Mula siaran, Stop, Reconnect, Disconnect. Status, upload bitrate, data dihantar, tempoh, percubaan semula, buffer, dan paket dibuang dibaca daripada StreamingEngine sebenar.
- **ServerManager.getActive / getActiveId / setActiveId**: pelayan aktif disimpan dalam SharedPreferences.
- 53 string dan 4 layout baharu.

## Diubah
- **Dashboard**: butang START LIVE tidak lagi dikunci. Ia membuka halaman LIVE. Teks nota dikemas kini (teks lama Fasa 4 telah dibuang).
- **MainActivity**: sambung butang START LIVE ke halaman LIVE. Buang kod alpha yang mengunci butang.
- **AndroidManifest**: daftar tiga aktiviti baharu.

## Dibetulkan
- Halaman LIVE tidak mempunyai butang Kembali. Ditambah. Kesilapan ini ditemui melalui semakan per-layout.

## Tingkah laku LIVE
- Mula siaran: mixer dimulakan jika belum berjalan, kemudian `StreamingEngine.startStreaming` dipanggil.
- LIVE hanya dipaparkan apabila enjin melaporkan LIVE (selepas audio dihantar ke soket).
- Upload bitrate dikira daripada bait sebenar yang dihantar, bukan nilai tetap.

## Belum dibina
- Pemaparan status LIVE pada dashboard utama (Pelayan dan Status radio masih teks Fasa 1).
- Notifikasi LIVE dengan butang Stop (Fasa 6).
- Ujian dengan pelayan sebenar.
