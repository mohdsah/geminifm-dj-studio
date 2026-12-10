# Simulasi crossfade (JVM)

Menjalankan `PcmMusicSource` sebenar dengan MediaCodec/MediaExtractor palsu (PCM sintetik) untuk mengesahkan
crossfade, sambungan tanpa jeda, rantai lagu pendek, dan kembali kepada kelakuan biasa jika lagu seterusnya gagal dibuka.
Perlu JDK (javac) dan stub Android dalam `tools/jvm-harness/delegate/android-stubs`.

    SP=tools/jvm-harness/crossfade-sim/fake-android:app/src/main/java:tools/jvm-harness/delegate/android-stubs:tools/jvm-harness/src
    javac -proc:none -d out -sourcepath "$SP" tools/jvm-harness/crossfade-sim/Sim.java
    java -cp out Sim

Tidak menguji MediaCodec sebenar: ujian pada peranti masih perlu.
