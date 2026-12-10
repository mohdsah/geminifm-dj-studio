# CHANGELOG — Fasa 5

## [1.4.0] — Fasa 5: Integrasi SHOUTcast dan Icecast

### Ditambah
- **IcecastTransport**: SOURCE dengan Basic auth, header ice-*, respons 200/401/403/404/400/503 dipetakan kepada ralat yang jelas. Metadata lagu (best effort).
- **ShoutcastTransport**: login source dengan password (dan stream ID), header ICY, respons OK/OK2/invalid password.
- **NetworkSockets**: TCP dengan timeout, TLS, pengesahan hostname, pembacaan header dengan had saiz.
- **StreamResponses**: pengurai respons tanpa I/O, diuji unit.
- **SourceAuthentication**: Basic auth, diuji dengan vektor yang diketahui.
- **StreamErrors**: ServerUnavailableException, AuthFailedException, SourceRejectedException.
- **ServerConfig** dan **ServerManager**: beberapa konfigurasi pelayan.
- **CredentialCipher**: AES-GCM dengan Android Keystore untuk password.
- **ServerConnectionTester**: ujian DNS, TCP/TLS, dan Test Source yang berasingan.
- Status AUTHENTICATING dan SOURCE CONNECTED.
- Ujian unit: `StreamResponsesTest`, `SourceAuthenticationTest`, `ServerConfigTest`, `ProtocolHeaderTest`.

### Diubah
- **StreamingEngine**: LIVE hanya selepas `transport.write()` pertama berjaya. Sebelum ini LIVE ditetapkan semasa sesi dibuka. Ralat ini dibetulkan.
- **StreamingConfig**: tambah streamId, stationName, description, genre, url.
- **StreamingStatus**: tambah AUTHENTICATING dan SOURCE_CONNECTED.
- **ServerManager**: tangkap `IllegalArgumentException` apabila data rosak.
- **AndroidManifest**: tambah INTERNET.

### Tidak diubah
- Gradle, AGP 8.5.2, dan dependency.
- AudioMixerEngine, AudioEncoder, dan fungsi Fasa 1 hingga 4.

### Belum dilaksanakan
- UI Server Configuration dan halaman LIVE.
- Metadata SHOUTcast.
- Pengesahan dengan pelayan sebenar.
- MP3 encoder.
