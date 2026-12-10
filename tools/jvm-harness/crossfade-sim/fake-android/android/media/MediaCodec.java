package android.media; import java.io.IOException; import java.nio.*;
public class MediaCodec { public static final int INFO_OUTPUT_FORMAT_CHANGED=-2, BUFFER_FLAG_END_OF_STREAM=4;
 public static class BufferInfo { public int flags,size,offset; public long presentationTimeUs; }
 int[] spec; String uri; int pendingPackets; boolean pendingEos, eosSent; int framesOut;
 public static MediaCodec createDecoderByType(String t) throws IOException { MediaCodec c=new MediaCodec(); c.uri=t.substring("audio/fake:".length()); c.spec=FakeMedia.TRACKS.get(c.uri); return c; }
 public void configure(MediaFormat f,Object s,Object c,int fl){} public void start(){} public void stop(){} public void release(){}
 public int dequeueInputBuffer(long t){return 0;} public ByteBuffer getInputBuffer(int i){return ByteBuffer.allocate(8);}
 public void queueInputBuffer(int i,int o,int s,long t,int f){ if((f&BUFFER_FLAG_END_OF_STREAM)!=0) pendingEos=true; else pendingPackets++; }
 public int dequeueOutputBuffer(BufferInfo b,long t){
   if(pendingPackets>0){ pendingPackets--; int frames=Math.min(FakeMedia.PACKET_FRAMES, spec[0]-framesOut); framesOut+=frames; b.offset=0; b.size=frames*4; b.flags=0; b.presentationTimeUs=framesOut*1_000_000L/44100; return 0; }
   if(pendingEos && !eosSent){ eosSent=true; b.offset=0; b.size=0; b.flags=BUFFER_FLAG_END_OF_STREAM; return 0; }
   try{Thread.sleep(1);}catch(InterruptedException e){} return -1; }
 public ByteBuffer getOutputBuffer(int i){ ByteBuffer bb=ByteBuffer.allocate(FakeMedia.PACKET_FRAMES*4).order(ByteOrder.nativeOrder()); ShortBuffer sb=bb.asShortBuffer(); for(int k=0;k<FakeMedia.PACKET_FRAMES*2;k++) sb.put((short)spec[1]); return bb; }
 public void releaseOutputBuffer(int i,boolean r){} public MediaFormat getOutputFormat(){return null;} }
