package harness;

import android.content.Context;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.music.MusicPlayerManager.PlayerState;

import java.util.ArrayList;
import java.util.List;

/** Mengesahkan penghalaan MusicPlayerManager -> delegasi siaran (kelas sebenar; hanya API Android dipalsukan). */
public class DelegateHarness {

  static int pass = 0, fail = 0;
  static void check(String name, boolean ok) { if (ok) { pass++; System.out.println("PASS " + name); } else { fail++; System.out.println("FAIL " + name); } }

  static final class FakeDelegate implements MusicPlayerManager.BroadcastDelegate {
    boolean active = true;
    final List<String> calls = new ArrayList<>();
    PlayerState state = PlayerState.STOPPED; int index = 0; int pos = 0;
    public boolean isActive() { return active; }
    public void setQueueAndPlay(List<AudioTrack> t, int s) { calls.add("queue:" + t.size() + "@" + s); index = s; state = PlayerState.PLAYING; }
    public void play() { calls.add("play"); state = PlayerState.PLAYING; }
    public void pause() { calls.add("pause"); state = PlayerState.PAUSED; }
    public void next() { calls.add("next"); index++; }
    public void previous() { calls.add("previous"); index = Math.max(0, index - 1); }
    public void stop() { calls.add("stop"); state = PlayerState.STOPPED; }
    public PlayerState state() { return state; }
    public int index() { return index; }
    public int positionMs() { return pos; }
    public void insertNext(AudioTrack t) { calls.add("insertNext:" + t.title); }
  }

  static AudioTrack track(int n) { return new AudioTrack(n, "content://t/" + n, "Lagu " + n, "Artis", "Album", 180000L + n, 1000L); }

  public static void main(String[] a) {
    List<AudioTrack> q = new ArrayList<>();
    for (int i = 0; i < 3; i++) q.add(track(i));

    MusicPlayerManager p = new MusicPlayerManager(new Context());
    FakeDelegate d = new FakeDelegate();
    p.setBroadcastDelegate(d);

    p.setQueue(q, 1);
    check("setQueue dialihkan kepada mixer dengan indeks betul", d.calls.contains("queue:3@1"));
    check("indeks pemain mengikut mixer", p.getIndex() == 1);
    check("keadaan pemain = PLAYING (daripada mixer)", p.getState() == PlayerState.PLAYING && p.isPlaying());
    check("lagu semasa mengikut indeks mixer", p.getCurrentTrack() != null && p.getCurrentTrack().title.equals("Lagu 1"));
    check("tempoh daripada metadata lagu", p.getDurationMs() == 180001);

    d.index = 2; check("indeks mixer bertukar -> lagu semasa bertukar", p.getCurrentTrack().title.equals("Lagu 2"));
    d.pos = 4321; check("kedudukan daripada mixer", p.getPositionMs() == 4321);

    d.calls.clear();
    p.togglePlayPause();
    check("togglePlayPause semasa PLAYING -> pause mixer", d.calls.equals(List.of("pause")));
    p.togglePlayPause();
    check("togglePlayPause semasa PAUSED -> play mixer", d.calls.equals(List.of("pause", "play")));
    p.next(); p.previous(); p.stop();
    check("next/previous/stop dialihkan", d.calls.containsAll(List.of("next", "previous", "stop")));

    // Request pendengar: sisip selepas lagu semasa pada giliran pemain, dan dihantar kepada mixer
    d.calls.clear(); d.index = 0;
    int before = p.getQueueSize();
    p.insertNext(track(9));
    check("insertNext dihantar kepada mixer", d.calls.equals(List.of("insertNext:Lagu 9")));
    check("insertNext menambah satu lagu pada giliran pemain", p.getQueueSize() == before + 1);
    check("lagu disisip tepat selepas lagu semasa", p.getQueue().get(1).title.equals("Lagu 9"));

    d.calls.clear();
    p.seekTo(5000);
    check("seekTo diabaikan dalam mod siaran", d.calls.isEmpty());

    d.calls.clear();
    p.pauseLocal();
    check("pauseLocal TIDAK dialihkan (elak gelung rekursi)", d.calls.isEmpty());
    check("getLocalIndex ialah indeks pemain sendiri", p.getLocalIndex() == 1);

    // Setelah mixer tidak aktif, tiada pengalihan
    d.active = false; d.calls.clear();
    p.pause(); p.stop(); p.next();
    check("delegasi tidak aktif -> tiada panggilan kepada mixer", d.calls.isEmpty());
    check("delegasi tidak aktif -> keadaan daripada pemain sendiri", p.getState() != PlayerState.PLAYING);

    // Tiada delegasi sama sekali
    MusicPlayerManager p2 = new MusicPlayerManager(new Context());
    check("tanpa delegasi: IDLE dan tiada lagu", p2.getState() == PlayerState.IDLE && p2.getCurrentTrack() == null && p2.getIndex() == -1);

    // Notifikasi UI
    final int[] notified = {0};
    p.addListener(new MusicPlayerManager.Listener() {
      public void onPlayerChanged() { notified[0]++; }
      public void onTrackFailed(AudioTrack t) { }
    });
    p.notifyDelegateChanged();
    check("notifyDelegateChanged memaklumkan pendengar UI", notified[0] == 1);

    System.out.println("TOTAL pass=" + pass + " fail=" + fail);
    System.exit(fail == 0 ? 0 : 1);
  }
}
