package com.black.radiodj.streaming;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Transport ujian: tulis paket ADTS ke fail dalam storan app untuk disahkan dengan decoder.
 * Bukan siaran radio. Bersaiz dihadkan supaya storan tidak penuh.
 */
public final class FileTestTransport implements StreamingTransport {

    private final File file;
    private final long maxBytes;
    private OutputStream stream;
    private long written;

    public FileTestTransport(File file, long maxBytes) {
        this.file = file;
        this.maxBytes = maxBytes;
    }

    @Override
    public boolean isNetwork() {
        return false;
    }

    @Override
    public void open(StreamingConfig config) throws IOException {
        close();
        stream = new FileOutputStream(file, false);
        written = 0L;
    }

    @Override
    public void write(byte[] data, int off, int len) throws IOException {
        if (stream == null) {
            throw new IOException("Fail ujian belum dibuka");
        }
        if (written + len > maxBytes) {
            throw new IOException("Had saiz fail ujian dicapai");
        }
        stream.write(data, off, len);
        written += len;
    }

    @Override
    public void close() {
        if (stream != null) {
            try {
                stream.flush();
                stream.close();
            } catch (IOException ignored) {
                // Fail ujian sahaja.
            }
            stream = null;
        }
    }
}
