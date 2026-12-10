# AUDIT TEKNIKAL — Fasa 3

Tarikh: 24 November 2026 (dalam persekitaran pembangunan tanpa Android SDK)

## 1. Audit sebelum perubahan

| Perkara | Keputusan | Tindakan |
|---|---|---|
| MusicPlayerManager guna MediaPlayer | MediaPlayer tidak menghasilkan PCM kepada aplikasi | Tambah jalan decoder baharu (MediaCodec) untuk muzik mixer |
| Muzik dan mixer serentak | Dua laluan audio akan bertindih jika tidak diselaraskan | Jeda MediaPlayer apabila muzik mixer bermula |
| PlayerService tidak memanggil stopSelf | Player kekal hidup selepas UI ditutup | Mixer dimiliki PlayerService |
| Jenis foreground hanya mediaPlayback | Mikrofon memerlukan jenis microphone pada Android 14+ | Tambah microphone apabila mikrofon merakam |
| Manifest tiada RECORD_AUDIO | Permission mikrofon tidak diisytihar | Ditambah, diminta dengan penerangan |
| PermissionHelper.hasMicPermission | Sudah wujud dari Fasa 1 | Digunakan semula |
| Suis MIC/MUSIC dashboard dikunci | Tiada fungsi sebenar | Kekal dikunci; kawalan di DJ Mixer |

## 2. Keputusan seni bina
- Mixer ialah **mixing PCM sebenar**, bukan dua pemain berasingan. Campuran dihasilkan dalam satu thread.
- Penimbal dipisahkan: muzik (stereo, blocking) dan mikrofon (mono, drop-oldest). Ini mengutamakan latency rendah untuk mikrofon.
- Output menggunakan AudioTrack MODE_STREAM. Tulis ke AudioTrack menyekat thread mixer, dan ini memberi pacing semula jadi.
- Input yang kosong diisi dengan sifar. Mixer tidak berhenti kerana satu input tiada data.

## 3. Semakan kod yang dibuat

| Semakan | Keputusan |
|---|---|
| Kurungan `{}` dan `()` seimbang dalam semua fail Java | Lulus |
| XML well-formed | Lulus |
| Setiap `R.id` yang dirujuk wujud dalam layout | Lulus |
| Setiap `R.string` dan `@string` wujud | Lulus |
| Setiap `@color` wujud | Lulus |
| Gaya projek (`Widget_BRDJ_*`) wujud | Lulus |
| Setiap kelas dalam manifest wujud | Lulus |
| Setiap panggilan `mixer.*` dan `engine.*` dari UI wujud dalam kelas | Lulus |
| Tiada Kotlin, tiada Compose | Lulus |
| Tiada dependency baharu dalam Gradle | Lulus |

## 4. Risiko yang belum disahkan

| Risiko | Sebab | Cara pengesahan |
|---|---|---|
| Ralat compile dalam API tertentu | Kod ditulis tanpa SDK | Build `:app:assembleDebug` |
| `ServiceCompat.startForeground` dengan 4 argumen | Bergantung pada core 1.12.0 | Build |
| Mikrofon tidak merakam | Bergantung pada peranti dan permission | Ujian T2–T3 |
| Decoder MP3 gagal pada format tertentu | Bergantung pada codec peranti | Ujian dengan beberapa fail |
| Underflow atau crackle | Latency dan thread pada peranti | Ujian kestabilan |
| Feedback mikrofon-pembesar | Tiada AEC | Ujian dengan fon telinga dan tanpa fon |
| Thread dan memory leak | Perlu profil sebenar | Ujian 10 minit |

## 5. Penilaian keselamatan thread
- AudioBuffer: semua akses disegerakkan pada objek buffer. Penulis yang sedang menunggu dibangunkan oleh `notifyAll` pada baca dan `close`.
- AudioMixerEngine: nilai kawalan (volume, mute) ialah `volatile`. `limiterGain` hanya diakses oleh thread mixer.
- PcmMusicSource: `start` dan `stop` disegerakkan. Thread decoder menyemak `running` dan `paused` yang `volatile`.
- AudioMixerController: semua panggilan dari UI berlaku pada thread utama. Callback dari thread decoder dan audio focus dipindahkan ke thread utama melalui Handler.
- MicrophoneEngine: `start` dan `stop` disegerakkan. `stop` menghentikan AudioRecord sebelum `join`.

## 6. Kesimpulan audit
Kod disusun dengan seni bina yang boleh berfungsi. Keputusan akhir hanya boleh ditentukan dengan build dan ujian peranti. Risiko terbesar ialah ralat compile dan kualiti audio sebenar pada peranti.
