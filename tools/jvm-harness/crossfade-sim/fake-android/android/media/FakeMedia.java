package android.media; import java.util.*;
/** Pendaftaran trek palsu: uri -> (bilangan frame, nilai sampel). */
public class FakeMedia { public static final Map<String,int[]> TRACKS = new HashMap<>(); public static final int PACKET_FRAMES = 1024;
 public static void register(String uri, int frames, int value){ TRACKS.put(uri,new int[]{frames,value}); } }
