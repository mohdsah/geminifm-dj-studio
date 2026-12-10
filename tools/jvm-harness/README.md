# JVM harness — StreamingEngine terhadap mock TCP server

Menjalankan kod `StreamingEngine` SEBENAR (bukan salinan) di JVM biasa. Hanya `AudioEncoder`
(penjana paket tiruan), `AudioMixerEngine` (tiruan), `Handler`, `Looper` dan `Context` diganti tiruan
kerana bergantung pada MediaCodec/AudioTrack/Android. Ini BUKAN ujian peranti dan BUKAN pelayan radio sebenar.

Dari akar projek (memerlukan JDK 17+ dengan `javac` di PATH):

    J=app/src/main/java/com/black/radiodj
    mkdir -p /tmp/hout && javac -d /tmp/hout \
      tools/jvm-harness/src/android/os/*.java tools/jvm-harness/src/android/content/Context.java \
      tools/jvm-harness/src/com/black/radiodj/audio/*.java $J/audio/AudioBuffer.java \
      $J/streaming/{StreamingEngine,StreamingConfig,StreamingStatus,StreamingTransport,StreamingBuffer,IcecastTransport,ShoutcastTransport,FileTestTransport,NetworkSockets,StreamResponses,SourceAuthentication,StreamErrors,MetadataManager,BitrateMeter,ReconnectPolicy,LiveSnapshot,StreamingStatistics}.java \
      tools/jvm-harness/src/harness/EngineHarness.java
    java -cp /tmp/hout harness.EngineHarness

Folder ini bukan sebahagian daripada Gradle build dan tidak dimasukkan ke dalam APK.
