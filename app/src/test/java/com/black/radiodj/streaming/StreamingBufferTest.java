package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class StreamingBufferTest {

    @Test
    public void fifoOrderWithinCapacity() {
        StreamingBuffer b = new StreamingBuffer(3);
        byte[] a = {1};
        byte[] c = {2};
        b.offer(a);
        b.offer(c);
        assertSame(a, b.poll(10));
        assertSame(c, b.poll(10));
        assertEquals(0, b.getDroppedPackets());
    }

    @Test
    public void overflowDropsOldestAndCounts() {
        StreamingBuffer b = new StreamingBuffer(2);
        byte[] p1 = {1};
        byte[] p2 = {2};
        byte[] p3 = {3};
        b.offer(p1);
        b.offer(p2);
        b.offer(p3);
        assertEquals(1, b.getDroppedPackets());
        assertEquals(2, b.size());
        assertSame(p2, b.poll(10));
        assertSame(p3, b.poll(10));
    }

    @Test
    public void emptyPollCountsUnderrun() {
        StreamingBuffer b = new StreamingBuffer(2);
        assertNull(b.poll(5));
        assertEquals(1, b.getUnderruns());
    }

    @Test
    public void closedBufferDoesNotCountUnderrun() {
        StreamingBuffer b = new StreamingBuffer(2);
        b.close();
        assertNull(b.poll(5));
        assertEquals(0, b.getUnderruns());
    }

    @Test
    public void reopenResetsCounters() {
        StreamingBuffer b = new StreamingBuffer(1);
        b.offer(new byte[]{1});
        b.offer(new byte[]{2});
        b.poll(5);
        b.poll(5);
        b.reopen();
        assertEquals(0, b.getDroppedPackets());
        assertEquals(0, b.getUnderruns());
        assertEquals(0, b.size());
    }
}
