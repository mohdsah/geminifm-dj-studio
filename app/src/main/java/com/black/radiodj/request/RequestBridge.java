package com.black.radiodj.request;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.AutoDjRequestQueue;
import com.black.radiodj.music.LibraryStore;
import com.black.radiodj.music.LibraryModel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Jambatan antara AutoDJ dan Worker request pendengar. Berjalan dalam PlayerService:
 * <ol>
 *   <li>setiap beberapa saat melaporkan keadaan (AutoDJ aktif, lagu semasa) dan mengambil request baharu;</li>
 *   <li>menghantar senarai lagu AutoDJ ke Worker apabila ia berubah (supaya AI hanya menawarkan lagu yang ada);</li>
 *   <li>memasukkan setiap request ke mixer (hanya lagu dalam senarai AutoDJ semasa) dan melaporkan keputusannya.</li>
 * </ol>
 * Rangkaian berlaku pada thread latar; semua sentuhan pada mixer berlaku pada thread utama.
 */
public final class RequestBridge {

    /** Jambatan ke AutoDJ/mixer. Semua kaedah dipanggil pada thread utama. */
    public interface Host {
        boolean isAutoDjActive();

        /** AutoDJ sedang disiarkan ke pelayan radio (pendengar benar-benar mendengar). */
        boolean isOnAir();

        AudioTrack currentTrack();

        /** Senarai lagu AutoDJ SEMASA (tanpa jingle). */
        List<AudioTrack> autoDjSongs();

        /** URI lagu -> nama folder Library (kategori). */
        Map<String, String> categories();

        AutoDjRequestQueue.Result queueNext(AudioTrack track);

        AutoDjRequestQueue.Result playNow(AudioTrack track);

        int pendingCount();
    }

    /** Status terakhir untuk dipaparkan pada skrin tetapan (proses yang sama). */
    public static volatile String statusLine = "Belum dimulakan";

    private static final long POLL_ACTIVE_MS = 8_000L;
    private static final long POLL_IDLE_MS = 20_000L;
    private static final long BACKOFF_MAX_MS = 60_000L;
    private static final long FIRST_DELAY_MS = 3_000L;
    private static final int MAX_REMEMBERED = 200;

    private final Context appContext;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final RequestDispatcher dispatcher = new RequestDispatcher();
    private final RequestDispatcher.Target target;

    /** Keputusan setiap request yang sudah diproses, supaya ack yang gagal boleh dihantar semula tanpa memainkan dua kali. */
    private final Map<Long, RequestDispatcher.Outcome> remembered =
            new LinkedHashMap<Long, RequestDispatcher.Outcome>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, RequestDispatcher.Outcome> eldest) {
                    return size() > MAX_REMEMBERED;
                }
            };

    private boolean running;
    private boolean released;
    private boolean inFlight;
    private int failures;
    private volatile int catalogCount = -1;

    private final Runnable tick = this::cycle;

    public RequestBridge(Context context, Host host) {
        this.appContext = context.getApplicationContext();
        this.host = host;
        this.target = new RequestDispatcher.Target() {
            @Override
            public boolean isAutoDjActive() {
                return RequestBridge.this.host.isAutoDjActive();
            }

            @Override
            public AutoDjRequestQueue.Result queueNext(AudioTrack track) {
                return RequestBridge.this.host.queueNext(track);
            }

            @Override
            public AutoDjRequestQueue.Result playNow(AudioTrack track) {
                return RequestBridge.this.host.playNow(track);
            }
        };
    }

    public void start() {
        if (running || released) {
            return;
        }
        running = true;
        main.postDelayed(tick, FIRST_DELAY_MS);
    }

    public void stop() {
        released = true;
        running = false;
        main.removeCallbacks(tick);
        io.shutdownNow();
    }

    /** Peta URI lagu -> nama folder Library. */
    public static Map<String, String> categoriesFromLibrary(Context context) {
        Map<String, String> map = new HashMap<>();
        LibraryStore store = LibraryStore.getInstance(context);
        for (LibraryModel.Folder f : store.folders()) {
            for (AudioTrack t : store.tracksIn(f.id)) {
                map.put(t.uri, f.name);
            }
        }
        return map;
    }

    // ------------------------------------------------------------------

    private void schedule(long delayMs) {
        if (!released) {
            main.removeCallbacks(tick);
            main.postDelayed(tick, delayMs);
        }
    }

    private long nextDelay() {
        if (failures > 0) {
            return Math.min(BACKOFF_MAX_MS, POLL_ACTIVE_MS << Math.min(failures, 3));
        }
        return (host.isAutoDjActive() || host.isOnAir()) ? POLL_ACTIVE_MS : POLL_IDLE_MS;
    }

    /** Satu pusingan: dimulakan pada thread utama. */
    private void cycle() {
        if (released) {
            return;
        }
        RequestSettings settings = RequestSettings.get(appContext);
        if (!settings.isUsable()) {
            statusLine = settings.isEnabled() ? "Belum lengkap: isi URL Worker dan token DJ" : "Dimatikan";
            schedule(POLL_IDLE_MS);
            return;
        }
        if (inFlight) {
            schedule(POLL_ACTIVE_MS);
            return;
        }

        final RequestApi api = new RequestApi(RequestApi.normalizeBaseUrl(settings.baseUrl()), settings.token())
                .withDjSession(settings.djSession());
        final boolean streaming = host.isOnAir();
        final boolean autoDj = host.isAutoDjActive();
        final boolean onAir = autoDj && host.isOnAir();
        final AudioTrack current = host.currentTrack();
        final String nowTitle = current == null ? "" : current.title;
        final String nowArtist = current == null ? "" : CatalogBuilder.cleanArtistForApi(current.artist);
        final List<CatalogBuilder.Entry> entries = onAir
                ? CatalogBuilder.build(host.autoDjSongs(), host.categories()) : null;
        final String hash = entries == null ? "" : CatalogBuilder.hash(entries);
        final boolean allowNow = settings.allowNow();
        final long gapMs = settings.nowGapSec() * 1000L;
        final String blocked = settings.blockedWords();
        final int daily = settings.dailyLimit();

        inFlight = true;
        try {
            io.execute(() -> network(api, onAir, streaming, allowNow, gapMs, nowTitle, nowArtist, entries, hash, blocked, daily));
        } catch (RejectedExecutionException e) {
            inFlight = false;
        }
    }

    /** Thread latar. */
    private void network(RequestApi api, boolean onAir, boolean streaming, boolean allowNow, long gapMs,
                         String nowTitle, String nowArtist, List<CatalogBuilder.Entry> entries, String hash,
                         String blocked, int daily) {
        final RequestApi.PollResult poll;
        try {
            poll = api.poll(onAir, allowNow, nowTitle, nowArtist, hash, blocked, daily, streaming);
            if (poll.needCatalog && entries != null) {
                api.uploadCatalog(hash, entries);
                catalogCount = entries.size();
            }
        } catch (IOException e) {
            main.post(() -> endCycle(e));
            return;
        }
        if (poll.requests.isEmpty()) {
            main.post(() -> endCycle(null));
            return;
        }
        main.post(() -> {
            if (released) {
                return;
            }
            final List<RequestApi.Ack> acks = process(poll.requests, allowNow, gapMs);
            try {
                io.execute(() -> {
                    IOException error = null;
                    try {
                        api.ack(acks);
                    } catch (IOException e) {
                        error = e;
                    }
                    final IOException fe = error;
                    main.post(() -> endCycle(fe));
                });
            } catch (RejectedExecutionException e) {
                inFlight = false;
            }
        });
    }

    /** Thread utama: putuskan setiap request menggunakan senarai AutoDJ semasa. */
    private List<RequestApi.Ack> process(List<RemoteRequest> requests, boolean allowNow, long gapMs) {
        Map<String, AudioTrack> byId = CatalogBuilder.byId(
                CatalogBuilder.build(host.autoDjSongs(), host.categories()));
        List<RequestApi.Ack> acks = new ArrayList<>();
        long now = SystemClock.elapsedRealtime();
        for (RemoteRequest r : requests) {
            RequestDispatcher.Outcome o = remembered.get(r.id);
            if (o == null) {
                o = dispatcher.handle(r, byId, target, allowNow, gapMs, now);
                remembered.put(r.id, o);
                RequestNotifier.notifyRequest(appContext, r, o);
            }
            acks.add(new RequestApi.Ack(r.id, o.accepted, o.reason));
        }
        return acks;
    }

    /** Thread utama. */
    private void endCycle(IOException error) {
        inFlight = false;
        if (released) {
            return;
        }
        if (error == null) {
            failures = 0;
            StringBuilder sb = new StringBuilder("Disambung");
            if (host.isAutoDjActive()) {
                sb.append(host.isOnAir() ? " · AutoDJ siaran" : " · AutoDJ aktif (tidak disiarkan)");
            } else {
                sb.append(" · AutoDJ tidak aktif");
            }
            if (catalogCount >= 0) {
                sb.append(" · ").append(catalogCount).append(" lagu disegerak");
            }
            int pending = host.pendingCount();
            if (pending > 0) {
                sb.append(" · ").append(pending).append(" request menunggu");
            }
            statusLine = sb.toString();
        } else {
            failures++;
            statusLine = "Gagal menyambung: " + error.getMessage();
        }
        schedule(nextDelay());
    }
}
