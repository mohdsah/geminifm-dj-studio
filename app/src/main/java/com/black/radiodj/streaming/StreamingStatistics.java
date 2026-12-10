package com.black.radiodj.streaming;

/** Snapshot statistik streaming pada satu masa. */
public final class StreamingStatistics {

    public final int bufferCapacityPackets;
    public final int bufferQueuePackets;
    public final long droppedPackets;
    public final long bufferUnderruns;
    public final long encodedPackets;
    public final long packetsSent;
    public final long bytesSent;
    public final int reconnectCount;
    public final long droppedPcmSamples;

    public StreamingStatistics(int bufferCapacityPackets, int bufferQueuePackets, long droppedPackets,
                               long bufferUnderruns, long encodedPackets, long packetsSent,
                               long bytesSent, int reconnectCount, long droppedPcmSamples) {
        this.bufferCapacityPackets = bufferCapacityPackets;
        this.bufferQueuePackets = bufferQueuePackets;
        this.droppedPackets = droppedPackets;
        this.bufferUnderruns = bufferUnderruns;
        this.encodedPackets = encodedPackets;
        this.packetsSent = packetsSent;
        this.bytesSent = bytesSent;
        this.reconnectCount = reconnectCount;
        this.droppedPcmSamples = droppedPcmSamples;
    }
}
