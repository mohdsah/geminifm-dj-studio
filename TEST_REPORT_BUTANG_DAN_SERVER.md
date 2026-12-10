# TEST REPORT — Pembetulan butang dan pemisahan SHOUTcast / Icecast

Status: **Semakan statik sahaja. Build dan ujian peranti BELUM dijalankan.**

| Semakan | Keputusan |
|---|---|
| Kurungan Java seimbang | LULUS |
| XML well-formed | LULUS |
| Setiap R.string wujud | LULUS |
| Setiap R.id dalam aktiviti wujud dalam layoutnya | LULUS (satu bendera palsu: server_line dalam item layout) |
| Borang: kosongkan medan jenis lain semasa simpan | LULUS (semakan kod) |
| Tiada kata laluan sebenar dalam projek | LULUS |

## Ujian peranti (BELUM)
| Ujian | Status |
|---|---|
| Suis MIC: buka DJ Mixer jika mixer tidak berjalan | BELUM |
| Suis MIC: beri permission dengan penerangan | BELUM |
| Suis MUSIC: main dan jeda muzik mixer | BELUM |
| Borang SHOUTcast: hanya Stream ID kelihatan | BELUM |
| Borang Icecast: hanya Mount dan Username kelihatan | BELUM |
| Simpan SHOUTcast, buka semula: tiada mount atau username | BELUM |
| Simpan Icecast, buka semula: Stream ID = 0 | BELUM |
| Test Connection pada pelayan sebenar | BELUM (pelayan sebenar diperlukan) |
| Test Source pada pelayan sebenar | BELUM (pelayan sebenar diperlukan) |
