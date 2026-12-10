package com.black.radiodj.audio;
/** TIRUAN harness: menghasilkan paket 200 byte setiap ~20 ms (bukan AAC sebenar). */
public final class AudioEncoder {
  public interface Output { void onEncodedPacket(byte[] p); void onEncoderError(String m); }
  private final Output out; private volatile boolean run; private Thread t;
  public static volatile int liveThreads=0;
  public AudioEncoder(int sr,int ch,int br,AudioBuffer in,Output o){ out=o; }
  public synchronized String start(){ run=true; t=new Thread(()->{ liveThreads++; try{ while(run){ out.onEncodedPacket(new byte[200]); Thread.sleep(20);} }catch(InterruptedException e){} finally{ liveThreads--; } },"fake-encoder"); t.start(); return null; }
  public void stop(){ run=false; Thread x=t; t=null; if(x!=null){ x.interrupt(); try{x.join(2000);}catch(InterruptedException e){} } }
}
