package com.black.radiodj.streaming;

import java.io.IOException;

/**
 * Abstraction transport penghantaran. Setiap protokol server ialah implementasi berasingan.
 * Jangan anggap semua server menerima HTTP POST biasa. Handshake setiap server dilaksanakan
 * dalam kelas khusus, dan Fasa 5 akan mengesahkannya dengan server sebenar.
 */
public interface StreamingTransport {

    /** true jika transport ini menghantar ke rangkaian. Hanya transport rangkaian boleh mencapai status LIVE. */
    boolean isNetwork();

    /** Buka sambungan atau sumber. Melempar IOException jika gagal. */
    void open(StreamingConfig config) throws IOException;

    void write(byte[] data, int off, int len) throws IOException;

    /** Tutup sumber dengan selamat. Boleh dipanggil berulang kali. */
    void close();

    /** Dipanggil oleh transport rangkaian selepas TCP/TLS tersambung dan sebelum pengesahan source. */
    interface StageListener {
        void onAuthenticating();
    }

    /** Lalai: tiada tindakan. Transport rangkaian memanggil onAuthenticating() semasa handshake. */
    default void setStageListener(StageListener listener) {
    }

    /** Hantar metadata (tajuk dan artis) jika protokol menyokongnya. Lalai: tiada tindakan. */
    default void updateMetadata(String title, String artist) {
    }
}
