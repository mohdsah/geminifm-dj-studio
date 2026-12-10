# Harness penghalaan delegasi siaran (MusicPlayerManager -> mixer)

Menjalankan `MusicPlayerManager` SEBENAR dengan delegasi palsu. `android-stubs/` ialah stub API Android/androidx/org.json buatan sendiri
(bukan SDK sebenar; hanya cukup untuk dikompil di JVM). BUKAN ujian peranti.

    J=app/src/main/java
    mkdir -p /tmp/out4 && javac -proc:none -d /tmp/out4 -sourcepath $J:tools/jvm-harness/delegate/android-stubs \
      $J/com/black/radiodj/music/MusicPlayerManager.java $J/com/black/radiodj/music/AudioTrack.java \
      tools/jvm-harness/delegate/src/harness/DelegateHarness.java
    java -cp /tmp/out4 harness.DelegateHarness

## Nota semakan kompilasi terhadap stub
Gunakan `-XDshould-stop.ifError=FLOW` supaya javac turut menjalankan analisis aliran (pengecualian tidak ditangkap dsb.) walaupun ada ralat simbol lain.
Tanpa pilihan ini, ralat jenis itu tidak dilaporkan. Stub tidak menggantikan build Gradle sebenar.
