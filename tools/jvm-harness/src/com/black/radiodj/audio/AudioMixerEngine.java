package com.black.radiodj.audio;
/** TIRUAN harness: tiada AudioTrack. Hanya kontrak yang digunakan StreamingEngine. */
public final class AudioMixerEngine {
  public static final int SAMPLE_RATE=44100, CHANNELS=2, CHUNK_FRAMES=1024;
  public volatile boolean running=true; public volatile AudioBuffer tap;
  public boolean isRunning(){return running;}
  public void setOutputTap(AudioBuffer b){tap=b;}
}
