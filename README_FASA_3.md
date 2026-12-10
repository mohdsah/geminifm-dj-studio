# GEMINIFM DJ STUDIO — Fasa 3: Microphone Input dan Live DJ Audio Mixer (Java)

## Ringkasan
Fasa 3 menambah sistem mixer audio sebenar yang mencampurkan dua input PCM:
- **Input A:** muzik MP3 yang didekod kepada PCM (MediaExtractor + MediaCodec).
- **Input B:** suara mikrofon (AudioRecord, PCM mono 16-bit).

Jumlah campuran ditulis ke AudioTrack sebagai **monitor tempatan** pada peranti.

**Fasa 3 tidak menghantar audio ke SHOUTcast atau Icecast.** Itu adalah skop Fasa 4 dan Fasa 5.

## Status
Kod Fasa 3 ditulis dan disemak secara statik (kurungan, XML, rujukan resource, manifest, panggilan antara kelas). **Build APK dan ujian pada peranti belum dijalankan.** Lihat `TEST_REPORT_FASA_3.md`.

## Amaran keselamatan audio
**Gunakan fon telinga.** Jika mikrofon dan pembesar suara aktif serentak, mikrofon akan menangkap bunyi dari pembesar suara dan menghasilkan maklum balas (feedback) yang kuat. Tiada pembatalan gema (echo cancellation) dalam fasa ini.

## Seni bina

```
MicrophoneEngine (AudioRecord, thread khusus) ──► AudioBuffer mikrofon (mono, drop-oldest)
                                                          │
PcmMusicSource (MediaExtractor + MediaCodec) ──► AudioBuffer muzik (stereo 44.1 kHz, blocking)
                                                          │
                                  AudioMixerEngine (thread "dj-mixer")
                                  volume · mute · limiter · meter
                                                          │
                                         AudioTrack (STREAM, 44.1 kHz stereo)
                                                          │
                                                  monitor tempatan
```

- **AudioMixerController** dimiliki oleh **PlayerService**, jadi mixer kekal berjalan apabila pengguna keluar dari DJ Mixer.
- **AudioBuffer** ialah ring buffer dengan `synchronized`, `wait`/`notifyAll` dan penutupan yang selamat untuk dua thread.
- **AudioMixerEngine** campuran: `(muzik × gain_muzik + mikrofon × gain_mikrofon) × master`, kemudian limiter puncak.
- **Limiter:** serta-merta mengurangkan gain jika puncak melebihi skala penuh, dan kembali perlahan-lahan. Ini mengelakkan clipping keras. Ia bukan soft clipper penuh.
- **Resampling:** linear streaming ke 44100 Hz. Jika fail sumber berkadar lain, ia ditukar. Kualiti resampling linear lebih rendah daripada resampler penuh.
- **Meter** ialah puncak sebenar daripada sampel audio, dengan susutan perlahan. Tiada animasi palsu.

## Fungsi

### Mikrofon
- Permission `RECORD_AUDIO` diminta hanya selepas dialog penerangan ditunjukkan.
- Start/stop mikrofon, mute/unmute, volume 0–100%.
- Mikrofon hanya boleh dihidupkan apabila Audio Engine berjalan.
- Jika mikrofon tidak tersedia atau gagal dimulakan, mesej dipaparkan dan aplikasi tidak crash.
- AudioRecord dilepaskan dengan `release()` apabila mikrofon dimatikan atau engine dihentikan.

### Muzik dalam mixer
- Queue diambil daripada MusicPlayerManager semasa (playlist atau library yang sedang dimainkan).
- Apabila muzik mixer dimainkan, MediaPlayer dijeda supaya tidak ada dua audio serentak.
- Play/Pause, Next, Previous dan mute muzik berfungsi dalam DJ Mixer.
- Volume muzik 0–100%, mute muzik.

### Master
- Master volume 0–100%, master mute.
- Output level meter dan status Audio Engine.

### Latar belakang
- Mixer berjalan dalam PlayerService. Keluar dari DJ Mixer tidak menghentikan audio.
- Jenis foreground service ialah `mediaPlayback`, dan ditambah `microphone` hanya ketika mikrofon merakam.
- Mikrofon tidak dimulakan dari background. Ia hanya boleh dimulakan dari skrin DJ Mixer.
- Audio focus: panggilan telefon atau app lain yang meminta fokus akan menjeda muzik mixer. Mikrofon dibiarkan.

## Permission
| Permission | Kegunaan | Bila diminta |
|---|---|---|
| `RECORD_AUDIO` | Mikrofon DJ | Apabila pengguna menekan MIC ON, selepas dialog penerangan |
| `FOREGROUND_SERVICE_MICROPHONE` | Foreground service jenis microphone (Android 14+) | Dinyatakan dalam manifest; digunakan semasa mikrofon merakam |
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` | Library muzik | Fasa 2 |
| `POST_NOTIFICATIONS` | Notifikasi | Fasa 2 |

Dashboard Fasa 1 masih mempunyai suis MIC dan MUSIC yang dikunci. Kawalan sebenar berada dalam DJ Mixer.

## Had yang diketahui
- **Output monitor sahaja.** Tiada siaran dihantar. Fasa 4 dan 5 akan menanganinya.
- **Tiada seek** untuk muzik dalam mixer. Lagu dimainkan dari awal hingga akhir.
- **Next dan Previous** dalam mixer bergerak mengikut turutan queue. Shuffle dan repeat dari Player Fasa 2 tidak dipakai dalam mixer.
- **Latency** belum diukur. Anggaran kasar: buffer mikrofon sehingga ~93 ms, chunk mixer ~23 ms, serta buffer AudioTrack.
- **Tiada pembatalan gema** (AEC). Gunakan fon telinga.
- **Limiter** ialah pengurangan gain, bukan soft clipper penuh.
- **Resampling linear** sahaja.
- **Panggilan telefon** dikesan melalui audio focus sahaja. Tiada `TelephonyManager`, jadi mikrofon tidak dihentikan secara automatik semasa panggilan.
- **Kestabilan 10 minit** belum diuji.
- **Peranti sebenar belum diuji.** Tiada peranti atau mikrofon fizikal dalam persekitaran pembangunan ini.

## Fail baharu / diubah
```
app/src/main/java/com/black/radiodj/
├── audio/                              (baharu)
│   ├── AudioBuffer.java
│   ├── AudioLevelMeter.java
│   ├── AudioMixerController.java
│   ├── AudioMixerEngine.java
│   ├── MicrophoneEngine.java
│   └── PcmMusicSource.java
├── music/MusicPlayerManager.java       (diubah: tambah getQueue)
├── service/PlayerService.java          (diubah: milik mixer, jenis foreground microphone)
├── service/PlayerConnection.java       (diubah: tambah mixer())
├── ui/mixer/DjMixerActivity.java       (baharu)
└── MainActivity.java                   (diubah: pautan DJ Mixer)

app/src/main/res/
├── layout/activity_dj_mixer.xml        (baharu)
├── layout/activity_main.xml            (diubah: butang DJ Mixer)
├── drawable/ic_notif_stop.xml          (dari pembetulan Fasa 2, kekal)
└── values/strings.xml                  (diubah: 28 string Fasa 3; controls_note dikemas kini)

app/src/main/AndroidManifest.xml        (diubah: RECORD_AUDIO, FOREGROUND_SERVICE_MICROPHONE,
                                         foregroundServiceType mediaPlayback|microphone, DjMixerActivity)
```

Gradle tidak diubah. Tiada dependency baharu. Semua API ialah framework Android (AudioRecord, AudioTrack, MediaCodec, MediaExtractor).

## Fasa seterusnya
- **Fasa 4:** AudioEncoder (MP3 atau AAC) dan StreamingEngine. Output mixer akan dihantar ke buffer enkod.
- **Fasa 5:** sambungan SHOUTcast v2 dan Icecast.
