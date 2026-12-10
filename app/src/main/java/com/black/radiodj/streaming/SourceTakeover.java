package com.black.radiodj.streaming;

import java.io.IOException;
import java.util.function.BooleanSupplier;

/**
 * Logik perkongsian satu pelayan SHOUTcast antara AutoDJ dan ramai DJ (logik tulen, boleh diuji di JVM).
 *
 * - DJ ({@link #takeOver}): jika ada sumber lain, putuskannya melalui admin.cgi sebelum menyambung.
 * - AutoDJ ({@link #waitUntilFree}): selepas terputus, jangan sambung semula selagi ada sumber lain; hanya sambung
 *   apabila stream kosong beberapa kali berturutan (supaya tidak merebut semula pada saat DJ baru memutuskannya
 *   tetapi belum sempat tersambung).
 *
 * Status sumber diambil daripada /7.html (medan streamstatus), tidak memerlukan password.
 */
final class SourceTakeover {

    interface Sleeper {
        /** @return false jika sesi dibatalkan dan menunggu mesti dihentikan. */
        boolean sleep(long ms);
    }

    static final int MAX_KICKS = 4;
    static final long SETTLE_MS = 1500L;
    static final long YIELD_POLL_MS = 5000L;
    static final long FREE_RECHECK_MS = 4000L;
    static final int FREE_CHECKS = 2;

    private SourceTakeover() {
    }

    /** true jika kelakuan ini patut digunakan oleh profil ini. */
    static boolean takeoverApplies(StreamingConfig c) {
        return c != null && c.isTakeover()
                && c.getDestination() == StreamingConfig.Destination.SHOUTCAST
                && !c.getAdminPassword().isEmpty();
    }

    /**
     * DJ: putuskan sumber lain jika ada. Jika status tidak dapat diketahui, tiada apa dilakukan (sambungan biasa
     * akan dicuba dan melaporkan ralat sebenar).
     *
     * @return bilangan kali sumber diputuskan.
     * @throws StreamErrors.AuthFailedException jika password admin salah.
     */
    static int takeOver(StreamingConfig c, Sleeper sleeper, Runnable onKicking) throws IOException {
        if (!takeoverApplies(c)) {
            return 0;
        }
        int kicks = 0;
        while (kicks < MAX_KICKS) {
            ListenerStats.Stats st;
            try {
                st = ListenerStats.fetch(c);
            } catch (IOException | RuntimeException e) {
                return kicks;
            }
            if (st.streamStatus != 1) {
                return kicks;
            }
            if (onKicking != null) {
                onKicking.run();
            }
            SourceKicker.kick(c);
            kicks++;
            if (!sleeper.sleep(SETTLE_MS)) {
                return kicks;
            }
        }
        return kicks;
    }

    /**
     * AutoDJ: tunggu sehingga tiada sumber lain.
     *
     * @param yieldPolicy true jika AutoDJ aktif (hanya ketika itu mengalah); jika false terus benarkan sambungan.
     * @param onWaiting   dipanggil setiap kali ada sumber lain (untuk kemas kini status).
     * @return true jika boleh menyambung sekarang (atau tidak dapat memastikan, jadi guna reconnect biasa);
     *         false jika dibatalkan.
     */
    static boolean waitUntilFree(StreamingConfig c, BooleanSupplier yieldPolicy, Sleeper sleeper, Runnable onWaiting) {
        if (yieldPolicy == null || !yieldPolicy.getAsBoolean()
                || c == null || c.getDestination() != StreamingConfig.Destination.SHOUTCAST) {
            return true;
        }
        int freeChecks = 0;
        while (yieldPolicy.getAsBoolean()) {
            ListenerStats.Stats st;
            try {
                st = ListenerStats.fetch(c);
            } catch (IOException | RuntimeException e) {
                return true; // tidak dapat memastikan (contoh rangkaian putus): guna sambung semula biasa
            }
            if (st.streamStatus < 0) {
                return true;
            }
            if (st.streamStatus == 0) {
                if (++freeChecks >= FREE_CHECKS) {
                    return true;
                }
                if (!sleeper.sleep(FREE_RECHECK_MS)) {
                    return false;
                }
                continue;
            }
            freeChecks = 0;
            if (onWaiting != null) {
                onWaiting.run();
            }
            if (!sleeper.sleep(YIELD_POLL_MS)) {
                return false;
            }
        }
        return true;
    }
}
