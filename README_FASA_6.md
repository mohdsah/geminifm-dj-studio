# GEMINIFM DJ STUDIO — Fasa 6
Production Readiness, Background LIVE & Notification Control

> **Status keseluruhan: BELUM BOLEH DILABEL "SELESAI".** Build Gradle, APK dan ujian peranti belum dapat
> dijalankan (lihat TEST_REPORT_FASA_6.md). Syarat penerimaan Fasa 6 belum dipenuhi sepenuhnya.

## Apa yang berubah
- **Notifikasi LIVE sebenar** (`MusicNotificationManager.buildLive`): nama stesen, status (CONNECTING,
  AUTHENTICATING, SOURCE CONNECTED, LIVE, RECONNECTING, ERROR), tempoh siaran (kronometer sistem, dikira dari
  audio pertama dihantar), nama pelayan, serta butang **STOP LIVE**, **DISCONNECT**, **RECONNECT** (hanya ketika
  ERROR/RECONNECTING) dan **JEDA/SAMBUNG muzik** (mixer). Android memaparkan maksimum 3 butang: STOP LIVE dan
  DISCONNECT sentiasa ada semasa sibuk; butang ketiga ialah RECONNECT atau JEDA/SAMBUNG.
- Setiap butang ialah `PendingIntent.getForegroundService` (request code 4–7, `FLAG_UPDATE_CURRENT|FLAG_IMMUTABLE`)
  ke `PlayerService`, yang memanggil `StreamingEngine.stopStreaming()/disconnect()/reconnect()` dan
  `AudioMixerController.toggleMusic()` sebenar.
- **Background LIVE**: servis kekal foreground selagi strim sibuk; `PARTIAL_WAKE_LOCK` dipegang semasa strim
  sibuk (permission `WAKE_LOCK` ditambah, tiada dialog); kegagalan `startForeground` (SecurityException /
  IllegalStateException) ditangkap.
- **Keselamatan mikrofon**: mikrofon dimatikan automatik apabila siaran berhenti atau izin `RECORD_AUDIO`
  ditarik balik. Jenis foreground `microphone` hanya digunakan ketika mikrofon benar-benar merakam.
- **Dashboard** (`MainActivity`): status radio, pelayan aktif, nama stesen, LIVE/OFFLINE, upload bitrate sebenar
  (purata 5 saat daripada byte yang ditulis), tempoh siaran, data dihantar, paket dibuang. Kemas kini automatik
  melalui listener enjin dan tik 500 ms. Pendengar kekal "—" (tiada sumber data sebenar).
- **StreamingEngine**: pembatalan berasaskan "generation", kunci transport, penutupan soket sebelum menunggu
  thread penghantar, watchdog tulis tersekat (10 s), executor metadata berasingan, polisi reconnect berhad
  (backoff 1/2/4/8/8 s), reconnect tidak diulang untuk ralat pengesahan, pencegahan dua sesi LIVE, API
  `snapshot()`, `isBusy()`, `canReconnect()`.
- **Keselamatan data**: validasi host/mount/username/password, password Shoutcast dibersihkan daripada CR/LF,
  satu entri konfigurasi rosak tidak lagi menghapuskan semua pelayan, dashboard tidak lagi menyahsulit password
  setiap 500 ms.

## Cara bina dan uji (Code On The Go)
    bash gradlew :app:testDebugUnitTest
    bash gradlew :app:assembleDebug
APK: `app/build/outputs/apk/debug/app-debug.apk` (belum dihasilkan; lihat laporan ujian).

## Perkara yang TIDAK dilakukan / dihalang
Lihat bahagian "BELUM DIBUAT" dan "DIHALANGI" dalam TEST_REPORT_FASA_6.md dan TECHNICAL_AUDIT_FASA_6.md.
