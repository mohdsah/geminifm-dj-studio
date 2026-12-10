# TEST REPORT — Pembetulan Fasa 5

Status: **BELUM DIBUILD. Hanya semakan statik.**

## Semakan statik (dijalankan)
| Semakan | Keputusan |
|---|---|
| Kurungan `{}` dan `()` seimbang untuk semua fail Java | LULUS |
| XML well-formed | LULUS |
| Setiap `R.string` yang dirujuk wujud | LULUS |
| Setiap `R.color` yang dirujuk wujud | LULUS |
| Setiap `R.id` dalam aktiviti wujud dalam layout yang disetkan (per-layout) | LULUS selepas pembetulan btn_back |
| Setiap kelas aktiviti dan servis dalam manifest wujud | LULUS |
| `ServerManager.getActive` wujud dan dipanggil dengan betul | LULUS |

## Build (BELUM)
- `:app:assembleDebug`: BELUM
- Pemasangan pada peranti: BELUM

## Ujian peranti (BELUM)
| Ujian | Status |
|---|---|
| Dashboard: butang START LIVE membuka halaman LIVE | BELUM |
| Halaman LIVE tanpa pelayan: mesej dan butang Konfigurasi | BELUM |
| Tambah pelayan Icecast, simpan, pelayan aktif dipilih | BELUM |
| Edit pelayan, password kekal selepas edit | BELUM |
| Padam pelayan dengan pengesahan | BELUM |
| Test Connection: hasil DNS dan TCP dipaparkan | BELUM |
| Test Source: amaran dipaparkan, hanya selepas pengesahan | BELUM |
| START LIVE: mixer dimulakan, status berubah ke SOURCE CONNECTED | BELUM |
| LIVE hanya selepas audio pertama dihantar | BELUM |
| STOP LIVE: resource dilepaskan | BELUM |

Semua ujian siaran ke pelayan sebenar masih BELUM. Sebelum ujian itu, ujian tanpa pelayan (T1 hingga T10 di atas) perlu lulus pada peranti.
