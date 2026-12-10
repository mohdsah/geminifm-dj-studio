# v1.4.0: Request pendengar untuk AutoDJ (separa-automatik)

Lihat `../PANDUAN_REQUEST_PENDENGAR.md` untuk penyediaan penuh.

## Baharu
- **Tetapan Request pendengar** (Mixer > Request > AutoDJ > "Request pendengar"): URL Worker, token DJ (disulitkan),
  "benarkan tukar serta-merta" dan jarak minimum antara pertukaran. Butang **Uji sambungan** dan status langsung.
- **RequestBridge** (dalam `PlayerService`): setiap ±8 saat (±20 saat jika AutoDJ tidak aktif) melapor keadaan, menyegerakkan
  senarai lagu AutoDJ (hanya apabila berubah, dihantar berkeping 250 lagu) dan mengambil request pendengar.
- **Giliran request dalam mixer** (`AutoDjRequestQueue`): FIFO, maksimum 5, tiada duplikasi, tiada lagu semasa.
  Dimainkan dahulu apabila lagu tamat, termasuk **apabila crossfade aktif** (`peekNext`/`commitAdvance`), dan pelan AutoDJ diteruskan selepasnya.
- **Tukar serta-merta**: `submitRequest(track, true)` menggantikan lagu semasa (hanya jika muzik sedang main dan DJ membenarkan).
- Lagu disisip pada giliran mixer DAN giliran pemain (cermin), supaya tajuk pada notifikasi/metadata siaran betul.

## Keselamatan dan peraturan
- Request hanya diterima jika lagu **masih ada dalam senarai AutoDJ semasa** (disemak semula pada app DJ).
- AutoDJ mesti sedang disiarkan; jika DJ manusia mengambil alih, request ditutup.
- `Ack` dihantar semula tanpa memainkan dua kali jika rangkaian gagal (keputusan diingati 200 request).

## Fail baharu
`music/AutoDjRequestQueue`, `request/{RemoteRequest,CatalogBuilder,RequestDispatcher,RequestApi,RequestSettings,RequestBridge}`,
`ui/request/ListenerRequestActivity`, `res/layout/activity_listener_request.xml`.
Diubah: `AudioMixerController`, `PlayerService`, `DjMixerActivity`, `AndroidManifest`, `strings.xml`, `activity_dj_mixer.xml`.

## Ujian
Baharu: `AutoDjRequestQueueTest`, `CatalogBuilderTest`, `RequestDispatcherTest`, `RequestApiTest` (28 ujian, lulus di JVM).
Jalankan dengan Gradle seperti biasa (`./gradlew testDebugUnitTest`).

## Belum diuji / had
- Penyisipan dalam mixer tidak diuji pada peranti (hanya semakan kompilasi dan bacaan semula).
- Giliran request tidak disimpan jika servis dimatikan sistem (request ialah permintaan sementara; pendengar boleh request semula).
- Selang semak ±8 saat bermakna request mengambil sehingga ±8 saat untuk sampai ke AutoDJ.
