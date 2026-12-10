package harness;

import com.black.radiodj.audio.AudioEncoder;
import com.black.radiodj.audio.AudioMixerEngine;
import com.black.radiodj.streaming.*;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.*;

/** Menjalankan StreamingEngine SEBENAR terhadap mock TCP server (encoder/mixer/Handler ialah tiruan). */
public class EngineHarness {

  /** Mock server berbilang sambungan: merekod bilangan sambungan, byte audio, dan boleh memutuskan sambungan. */
  static final class Mock implements Closeable {
    final ServerSocket ss; final AtomicInteger accepted=new AtomicInteger(); final AtomicInteger statsHits=new AtomicInteger(); volatile int listeners=7; volatile String garbage=null; final AtomicLong audioBytes=new AtomicLong();
    final AtomicInteger open=new AtomicInteger(); volatile boolean reject; volatile Socket current; volatile String lastHandshake="";
    Mock(int port) throws IOException { ss=new ServerSocket(port,5,InetAddress.getByName("127.0.0.1")); Thread t=new Thread(this::loop); t.setDaemon(true); t.start(); }
    int port(){return ss.getLocalPort();}
    void loop(){ try{ while(true){ Socket s=ss.accept(); Thread h=new Thread(()->serve(s)); h.setDaemon(true); h.start(); } }catch(IOException e){} }
    void serve(Socket s){
      open.incrementAndGet(); current=s;
      try{ InputStream in=s.getInputStream(); StringBuilder sb=new StringBuilder(); int b;
        while((b=in.read())>=0){ sb.append((char)b); if(sb.length()>=4&&sb.substring(sb.length()-4).equals("\r\n\r\n"))break; }
        String hs=sb.toString();
        if(hs.startsWith("GET ")){ statsHits.incrementAndGet(); String path=hs.substring(4,hs.indexOf(' ',4));
          String body = garbage!=null ? garbage
            : path.startsWith("/status-json.xsl") ? "{\"icestats\":{\"source\":{\"listeners\":"+listeners+",\"listener_peak\":99,\"listenurl\":\"http://127.0.0.1:"+port()+"/live\"}}}"
            : "<HTML><body>"+listeners+",1,99,100,5,128,Lagu</body></HTML>";
          OutputStream so=s.getOutputStream(); so.write(("HTTP/1.0 200 OK\r\nContent-Type: text/html\r\n\r\n"+body).getBytes(StandardCharsets.US_ASCII)); so.flush(); return; }
        accepted.incrementAndGet();
        lastHandshake=hs;
        OutputStream o=s.getOutputStream();
        if(reject){ o.write("HTTP/1.0 401 Unauthorized\r\n\r\n".getBytes(StandardCharsets.US_ASCII)); o.flush(); return; }
        o.write("HTTP/1.0 200 OK\r\n\r\n".getBytes(StandardCharsets.US_ASCII)); o.flush();
        byte[] buf=new byte[4096]; int n; while((n=in.read(buf))>=0) audioBytes.addAndGet(n);
      }catch(IOException e){} finally{ open.decrementAndGet(); try{s.close();}catch(IOException e){} }
    }
    void dropConnection(){ Socket s=current; if(s!=null) try{ s.setSoLinger(true,0); s.close(); }catch(IOException e){} }
    public void close(){ try{ss.close();}catch(IOException e){} }
  }

  static int pass=0, fail=0;
  static void check(String name, boolean ok){ if(ok){pass++;System.out.println("PASS "+name);} else {fail++;System.out.println("FAIL "+name);} }
  static boolean waitFor(java.util.function.BooleanSupplier c, long ms){ long end=System.currentTimeMillis()+ms; while(System.currentTimeMillis()<end){ if(c.getAsBoolean())return true; try{Thread.sleep(25);}catch(InterruptedException e){} } return c.getAsBoolean(); }

  static StreamingConfig cfg(int port){
    StreamingConfig c=new StreamingConfig(); c.setDestination(StreamingConfig.Destination.ICECAST);
    c.setHost("127.0.0.1"); c.setPort(port); c.setMount("/live"); c.setUsername("source"); c.setPassword("pw-ujian");
    c.setConnectTimeoutMs(1500); c.setReconnectMaxAttempts(4); c.setStationName("Stesen Ujian"); c.setServerName("Mock"); return c;
  }

  public static void main(String[] a) throws Exception {
    // 1. LIVE hanya selepas audio dihantar; stop menutup soket sebenar
    try(Mock m=new Mock(0)){
      StreamingEngine e=new StreamingEngine(new android.content.Context());
      check("setConfig sah", e.setConfig(cfg(m.port()))==null);
      AudioMixerEngine mixer=new AudioMixerEngine();
      e.startStreaming(mixer);
      check("status menjadi LIVE", waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000));
      check("server menerima audio", waitFor(()->m.audioBytes.get()>2000,3000));
      check("handshake SOURCE /live diterima", m.lastHandshake.startsWith("SOURCE /live HTTP/1.0"));
      check("password tiada dalam baris permintaan", !m.lastHandshake.substring(0,m.lastHandshake.indexOf("\r\n")).contains("pw-ujian"));
      LiveSnapshot s=e.snapshot();
      check("snapshot: busy, station, server", s.busy && s.stationName.equals("Stesen Ujian") && s.serverName.equals("Mock"));
      check("snapshot: uploadKbps > 0 (data sebenar)", waitFor(()->e.snapshot().uploadKbps>1.0,6000));
      check("snapshot: tempoh siaran > 0", waitFor(()->e.snapshot().broadcastMs>200,3000));
      check("dua sesi serentak dicegah (startStreaming kedua diabaikan)", secondStartIgnored(e,mixer,m));
      e.stopStreaming();
      check("stop -> OFFLINE", waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000));
      check("stop menutup sambungan sebenar", waitFor(()->m.open.get()==0,3000));
      check("tiada thread encoder bocor selepas stop", waitFor(()->AudioEncoder.liveThreads==0,3000));
      check("tempoh siaran 0 selepas stop", e.snapshot().broadcastMs==0 && !e.snapshot().busy);
      e.release();
    }
    // 2. DISCONNECT semasa LIVE
    try(Mock m=new Mock(0)){
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(m.port()));
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      e.disconnect();
      check("disconnect semasa LIVE -> OFFLINE", waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000));
      check("disconnect menutup sambungan", waitFor(()->m.open.get()==0,3000));
      check("disconnect tidak mencetus reconnect automatik", noNewConnection(m,m.accepted.get(),2500));
      e.release();
    }
    // 3. Reconnect automatik selepas sambungan diputuskan pelayan
    try(Mock m=new Mock(0)){
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(m.port()));
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      long before=m.audioBytes.get(); int acc=m.accepted.get();
      m.dropConnection();
      check("status RECONNECTING selepas terputus", waitFor(()->e.getStatus()==StreamingStatus.RECONNECTING||m.accepted.get()>acc,8000));
      check("sambungan baharu dibuat (reconnect)", waitFor(()->m.accepted.get()>acc,10000));
      check("kembali LIVE selepas reconnect", waitFor(()->e.getStatus()==StreamingStatus.LIVE,10000));
      check("audio mengalir semula", waitFor(()->m.audioBytes.get()>before+1000,5000));
      check("reconnectCount > 0", e.getStatistics().reconnectCount>0);
      e.stopStreaming(); waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000);
      check("tiada thread encoder bocor selepas reconnect+stop", waitFor(()->AudioEncoder.liveThreads==0,3000));
      e.release();
    }
    // 4. Reconnect dengan had percubaan: pelayan hilang -> ERROR (bukan gelung tak terhingga)
    {
      Mock m=new Mock(0); StreamingEngine e=new StreamingEngine(new android.content.Context());
      StreamingConfig c=cfg(m.port()); c.setReconnectMaxAttempts(2); e.setConfig(c);
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      m.close(); m.dropConnection();
      check("had percubaan dicapai -> ERROR dengan mesej jelas", waitFor(()->e.getStatus()==StreamingStatus.ERROR,20000)
        && e.getMessage().contains("2 percubaan"));
      check("selepas ERROR: tidak sibuk, boleh RECONNECT", !e.isBusy() && e.snapshot().showReconnect());
      check("tiada thread encoder bocor selepas ERROR", waitFor(()->AudioEncoder.liveThreads==0,3000));
      e.release();
    }
    // 5. Pelayan tidak dapat dicapai: tiada crash, status ERROR
    {
      int free; try(ServerSocket s=new ServerSocket(0)){ free=s.getLocalPort(); }
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(free));
      e.startStreaming(new AudioMixerEngine());
      check("pelayan tidak dapat dicapai -> ERROR (tiada crash)", waitFor(()->e.getStatus()==StreamingStatus.ERROR,8000));
      check("mesej ralat jelas", e.getMessage()!=null && !e.getMessage().isEmpty());
      check("tidak sibuk selepas gagal", waitFor(()->!e.isBusy(),2000));
      e.release();
    }
    // 6. Pengesahan gagal (401): ERROR, tiada percubaan semula berlebihan
    try(Mock m=new Mock(0)){
      m.reject=true; StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(m.port()));
      e.startStreaming(new AudioMixerEngine());
      check("401 -> ERROR", waitFor(()->e.getStatus()==StreamingStatus.ERROR,6000));
      check("hanya satu percubaan sambungan untuk 401", m.accepted.get()==1);
      e.release();
    }
    // 7. STOP semasa menyambung (pelayan menggantung) membatalkan sesi
    {
      ServerSocket hang=new ServerSocket(0,5,InetAddress.getByName("127.0.0.1"));
      Thread t=new Thread(()->{ try{ while(true) hang.accept(); }catch(IOException e){} }); t.setDaemon(true); t.start(); // terima tetapi tidak membalas
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(hang.getLocalPort()));
      e.startStreaming(new AudioMixerEngine());
      Thread.sleep(300);
      check("status sibuk semasa menyambung", e.isBusy());
      e.stopStreaming();
      check("stop semasa menyambung -> OFFLINE tanpa sesi LIVE", waitFor(()->e.getStatus()==StreamingStatus.OFFLINE && !e.isBusy(),8000));
      check("tiada paket dihantar", e.getStatistics().packetsSent==0);
      hang.close(); e.release();
    }
    // 8. Rangkaian pulih mempercepat reconnect (tanpa menunggu backoff 8 saat)
    {
      Mock m=new Mock(0); int port=m.port();
      StreamingEngine e=new StreamingEngine(new android.content.Context());
      StreamingConfig c=cfg(port); c.setReconnectMaxAttempts(6); e.setConfig(c);
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      m.close(); m.dropConnection();
      check("[rangkaian] terputus -> RECONNECTING", waitFor(()->e.getStatus()==StreamingStatus.RECONNECTING,8000));
      Thread.sleep(8000); // percubaan 1-3 gagal; percubaan seterusnya menunggu backoff 8 saat
      Mock m2=new Mock(port);
      long t0=System.currentTimeMillis();
      e.onNetworkAvailable();
      check("[rangkaian] onNetworkAvailable -> LIVE dalam 3 saat (bukan 8)", waitFor(()->e.getStatus()==StreamingStatus.LIVE,3000));
      System.out.println("      masa pulih: "+(System.currentTimeMillis()-t0)+" ms");
      e.stopStreaming(); waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000); e.release(); m2.close();
    }
    // 9. ERROR kerana sambungan terputus: sambung semula automatik apabila rangkaian pulih
    {
      Mock m=new Mock(0); int port=m.port();
      StreamingEngine e=new StreamingEngine(new android.content.Context());
      StreamingConfig c=cfg(port); c.setReconnectMaxAttempts(1); e.setConfig(c);
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      m.close(); m.dropConnection();
      check("[rangkaian] had percubaan -> ERROR", waitFor(()->e.getStatus()==StreamingStatus.ERROR,12000));
      Mock m2=new Mock(port);
      e.onNetworkAvailable();
      check("[rangkaian] ERROR + rangkaian pulih -> kembali LIVE sendiri", waitFor(()->e.getStatus()==StreamingStatus.LIVE,8000));
      check("[rangkaian] pelayan menerima sambungan baharu", m2.accepted.get()>=1);
      e.stopStreaming(); waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000); e.release(); m2.close();
    }
    // 10. Rangkaian hilang/bertukar semasa LIVE: reconnect bermula serta-merta
    try(Mock m=new Mock(0)){
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(m.port()));
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      int acc=m.accepted.get();
      e.onNetworkLost();
      check("[rangkaian] onNetworkLost -> sambungan baharu dibuat", waitFor(()->m.accepted.get()>acc,8000));
      check("[rangkaian] kembali LIVE selepas onNetworkLost", waitFor(()->e.getStatus()==StreamingStatus.LIVE,8000));
      int acc2=m.accepted.get(); long t0=System.currentTimeMillis();
      e.onNetworkChanged();
      check("[rangkaian] onNetworkChanged -> LIVE semula dalam 4 saat", waitFor(()->m.accepted.get()>acc2 && e.getStatus()==StreamingStatus.LIVE,4000));
      System.out.println("      masa pulih: "+(System.currentTimeMillis()-t0)+" ms");
      e.stopStreaming(); waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000); e.release();
    }
    // 11. Ralat pengesahan semasa reconnect: TIDAK disambung semula automatik apabila rangkaian pulih
    try(Mock m=new Mock(0)){
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(m.port()));
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      m.reject=true; m.dropConnection();
      check("[rangkaian] 401 semasa reconnect -> ERROR", waitFor(()->e.getStatus()==StreamingStatus.ERROR,12000));
      check("[rangkaian] mesej: sambung semula dihentikan", e.getMessage().contains("dihentikan"));
      int acc=m.accepted.get();
      e.onNetworkAvailable(); Thread.sleep(2000);
      check("[rangkaian] ralat pengesahan tidak diulang oleh rangkaian pulih", m.accepted.get()==acc && e.getStatus()==StreamingStatus.ERROR);
      e.release();
    }
    // 12. Bilangan pendengar sebenar daripada statistik pelayan
    try(Mock m=new Mock(0)){
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(m.port()));
      check("[pendengar] tidak diketahui sebelum LIVE", e.snapshot().listeners==-1);
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      check("[pendengar] snapshot memaparkan 7 daripada statistik pelayan", waitFor(()->e.snapshot().listeners==7,10000));
      check("[pendengar] pelayan menerima permintaan statistik", m.statsHits.get()>=1);
      check("[pendengar] permintaan statistik tidak dikira sebagai sambungan sumber", m.accepted.get()==1);
      m.listeners=12;
      check("[pendengar] dikemas kini kepada 12 pada pusingan seterusnya", waitFor(()->e.snapshot().listeners==12,20000));
      e.stopStreaming(); waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000);
      check("[pendengar] kembali tidak diketahui selepas stop", e.snapshot().listeners==-1);
      e.release();
    }
    // 13. Statistik rosak: tidak menjejaskan siaran, pendengar kekal tidak diketahui
    try(Mock m=new Mock(0)){
      m.garbage="bukan statistik";
      StreamingEngine e=new StreamingEngine(new android.content.Context()); e.setConfig(cfg(m.port()));
      e.startStreaming(new AudioMixerEngine());
      waitFor(()->e.getStatus()==StreamingStatus.LIVE,5000);
      Thread.sleep(5000);
      check("[pendengar] statistik rosak -> tidak diketahui, siaran kekal LIVE", e.snapshot().listeners==-1 && e.getStatus()==StreamingStatus.LIVE);
      e.stopStreaming(); waitFor(()->e.getStatus()==StreamingStatus.OFFLINE,5000); e.release();
    }
    System.out.println("TOTAL pass="+pass+" fail="+fail);
    System.exit(fail==0?0:1);
  }

  static boolean secondStartIgnored(StreamingEngine e, AudioMixerEngine mixer, Mock m) throws Exception {
    int acc=m.accepted.get(); e.startStreaming(mixer); Thread.sleep(600);
    return m.accepted.get()==acc && e.getStatus()==StreamingStatus.LIVE;
  }
  static boolean noNewConnection(Mock m,int acc,long ms) throws Exception { Thread.sleep(ms); return m.accepted.get()==acc; }
}
