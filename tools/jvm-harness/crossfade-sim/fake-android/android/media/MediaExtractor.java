package android.media; import java.io.IOException; import java.nio.ByteBuffer; import java.util.Map; import android.content.Context; import android.net.Uri;
public class MediaExtractor { String uri; int[] spec; int packetsLeft;
 public void setDataSource(Context c, Uri u, Map<String,String> h) throws IOException { uri=u.toString(); spec=FakeMedia.TRACKS.get(uri); if(spec==null) throw new IOException("tiada fail: "+uri); packetsLeft=(spec[0]+FakeMedia.PACKET_FRAMES-1)/FakeMedia.PACKET_FRAMES; }
 public int getTrackCount(){return 1;}
 public MediaFormat getTrackFormat(int i){ MediaFormat f=new MediaFormat(); f.m.put(MediaFormat.KEY_MIME,"audio/fake:"+uri); f.m.put(MediaFormat.KEY_SAMPLE_RATE,44100); f.m.put(MediaFormat.KEY_CHANNEL_COUNT,2); f.m.put(MediaFormat.KEY_DURATION,(long)(spec[0]*1_000_000L/44100)); return f; }
 public void selectTrack(int i){} public int readSampleData(ByteBuffer b,int o){ return packetsLeft>0?8:-1; } public long getSampleTime(){return 0;} public boolean advance(){ packetsLeft--; return packetsLeft>0; } public void release(){} }
