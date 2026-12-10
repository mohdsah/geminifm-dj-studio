import android.media.FakeMedia;
import android.net.Uri;
import com.black.radiodj.audio.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Sim {
  static int fails=0;
  static void check(boolean c,String m){ if(!c){fails++; System.out.println("FAIL: "+m);} else System.out.println("ok   "+m); }

  static class Result { List<Short> left=new ArrayList<>(); AtomicInteger ended=new AtomicInteger(); AtomicInteger errors=new AtomicInteger(); List<String> commits=Collections.synchronizedList(new ArrayList<>()); }

  static Result run(String first, List<String> chain, int fadeMs, boolean failOpenOfNext) throws Exception {
    final AudioBuffer buf=new AudioBuffer(44100*2*2);
    final Result r=new Result();
    final CountDownLatch done=new CountDownLatch(1);
    PcmMusicSource src=new PcmMusicSource(new android.content.Context(), buf, new PcmMusicSource.Listener(){
      public void onTrackEnded(){ r.ended.incrementAndGet(); done.countDown(); }
      public void onTrackError(String m){ r.errors.incrementAndGet(); done.countDown(); }});
    final Iterator<String> it=chain.iterator();
    final AtomicReference<String> peeked=new AtomicReference<>();
    PcmMusicSource.CrossfadeHost host=new PcmMusicSource.CrossfadeHost(){
      public Uri peekNext(){ if(!it.hasNext()) return null; String n=chain.get(r.commits.size()); peeked.set(n); return Uri.parse(n);} 
      public boolean commitAdvance(Uri e){ r.commits.add(e.toString()); it.next(); return true; } };
    src.setCrossfade(fadeMs, fadeMs>0?host:null);
    // pembaca: menyedut buffer mengikut kadar tinggi
    Thread reader=new Thread(()->{ short[] tmp=new short[2048]; long idle=0;
      while(done.getCount()>0 || buf.available()>0){ int n=buf.read(tmp,0,tmp.length); for(int i=0;i<n;i+=2) r.left.add(tmp[i]); if(n==0){ try{Thread.sleep(1);}catch(Exception e){} } } });
    reader.start();
    src.start(Uri.parse(first));
    check(done.await(20,TimeUnit.SECONDS),"tamat dalam masa");
    reader.join(3000);
    return r;
  }

  static int count(List<Short> l,int from,int to,short v){ int c=0; for(int i=from;i<to&&i<l.size();i++) if(l.get(i)==v) c++; return c; }

  public static void main(String[] a) throws Exception {
    int SR=44100;
    FakeMedia.register("A",SR*4,1000); FakeMedia.register("B",SR*4,2000); FakeMedia.register("C",SR*1,3000);
    // 1) crossfade MATI: kelakuan lama, tiada commit, onTrackEnded sekali
    Result r0=run("A",Arrays.asList("B"),0,false);
    check(r0.ended.get()==1 && r0.commits.isEmpty(),"mati: onTrackEnded sekali, tiada commit");
    check(Math.abs(r0.left.size()-(SR*4))<=4,"mati: panjang = lagu A sahaja ("+r0.left.size()+")");

    // 2) crossfade 1 saat A -> B: panjang = A + B - 1s, tiada senyap, urutan 1000 -> campuran -> 2000
    Result r1=run("A",Arrays.asList("B"),1000,false);
    int expected=SR*4+SR*4-SR;
    check(r1.commits.equals(Arrays.asList("B")),"commit tepat sekali untuk B: "+r1.commits);
    check(Math.abs(r1.left.size()-expected)<=8,"panjang A+B-overlap ("+r1.left.size()+" vs "+expected+")");
    check(r1.ended.get()==1,"onTrackEnded selepas lagu terakhir");
    int pure1=count(r1.left,0,SR*3-10,(short)1000);
    check(pure1>=SR*3-100,"3 saat pertama = lagu A tulen");
    int zeros=count(r1.left,0,r1.left.size(),(short)0);
    check(zeros<=4,"tiada senyap (sampel sifar="+zeros+")");
    int tail=count(r1.left,SR*4+10,r1.left.size()-10,(short)2000);
    check(tail>=SR*3-100,"selepas overlap = lagu B tulen");
    boolean mono=true; int lo=SR*3+100, hi=SR*4-100; for(int i=lo;i<hi;i++){ int v=r1.left.get(i); if(v<900||v>3000) mono=false; }
    check(mono,"zon overlap bercampur (nilai antara A dan B, kuasa sama)");

    // 3) rantaian tiga lagu: A(4s) -> C(1s, lebih pendek daripada 2*fade) -> B
    Result r2=run("A",Arrays.asList("C","B"),1000,false);
    check(r2.commits.equals(Arrays.asList("C","B")),"rantai A->C->B commit tertib: "+r2.commits);
    int expected2=SR*4+SR*1+SR*4-SR; // A->C tanpa overlap (C pendek); C->B tanpa overlap (C kurang dari fade penuh)
    check(r2.left.size()>=SR*9-SR*2 && r2.left.size()<=SR*9+8,"panjang rantai munasabah ("+r2.left.size()+")");
    check(count(r2.left,0,r2.left.size(),(short)0)<=4,"rantai: tiada senyap");

    // 4) lagu seterusnya tidak wujud/gagal dibuka -> kembali kepada onTrackEnded biasa, tiada pertindihan
    Result r3=run("A",Arrays.asList("TIADA"),1000,true);
    check(r3.ended.get()==1 && r3.commits.isEmpty(),"gagal buka seterusnya: onTrackEnded biasa, tiada commit");
    check(Math.abs(r3.left.size()-SR*4)<=8,"gagal buka: seluruh A ditulis ("+r3.left.size()+")");

    System.out.println(fails==0?"SEMUA LULUS":"GAGAL: "+fails);
    System.exit(fails==0?0:1);
  }
}
