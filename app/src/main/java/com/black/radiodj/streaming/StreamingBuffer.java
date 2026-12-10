package com.black.radiodj.streaming;

import java.util.ArrayDeque;

/**
 * Penimbal paket bounded untuk producer (encoder) dan consumer (penghantar).
 * Apabila penuh, paket paling lama dibuang dan dikira sebagai dropped.
 * Apabila kosong semasa poll, underrun dikira. Tiada peningkatan memori tanpa had.
 */
public final class StreamingBuffer {

    private final int capacity;
    private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
    private long droppedPackets;
    private long underruns;
    private boolean closed;

    public StreamingBuffer(int capacityPackets) {
        this.capacity = Math.max(1, capacityPackets);
    }

    public synchronized void offer(byte[] packet) {
        if (closed || packet == null) {
            return;
        }
        if (queue.size() >= capacity) {
            queue.pollFirst();
            droppedPackets++;
        }
        queue.addLast(packet);
        notifyAll();
    }

    /**
     * Ambil paket seterusnya, menunggu sehingga timeoutMs.
     * @return paket, atau null jika tamat masa (underrun dikira) atau buffer ditutup.
     */
    public synchronized byte[] poll(long timeoutMs) {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (queue.isEmpty() && !closed) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                break;
            }
            try {
                wait(remaining);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        if (queue.isEmpty()) {
            if (!closed) {
                underruns++;
            }
            return null;
        }
        return queue.pollFirst();
    }

    public synchronized void clear() {
        queue.clear();
        notifyAll();
    }

    /** Tutup buffer dan bangunkan consumer. */
    public synchronized void close() {
        closed = true;
        notifyAll();
    }

    /** Buka semula untuk sesi baharu dan set semula kiraan. */
    public synchronized void reopen() {
        closed = false;
        queue.clear();
        droppedPackets = 0L;
        underruns = 0L;
    }

    public synchronized int size() {
        return queue.size();
    }

    public int getCapacity() {
        return capacity;
    }

    public synchronized long getDroppedPackets() {
        return droppedPackets;
    }

    public synchronized long getUnderruns() {
        return underruns;
    }
}
