package android.media; import java.util.*;
public class MediaFormat { public static final String KEY_MIME="mime",KEY_SAMPLE_RATE="sr",KEY_CHANNEL_COUNT="ch",KEY_DURATION="dur",KEY_PCM_ENCODING="enc";
 final Map<String,Object> m=new HashMap<>();
 public String getString(String k){return (String)m.get(k);} public int getInteger(String k){return (Integer)m.get(k);} public long getLong(String k){return (Long)m.get(k);} public boolean containsKey(String k){return m.containsKey(k);} }
