package com.black.radiodj.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TimeFormatTest {

    @Test
    public void durationZeroFormatsAsAllZeros() {
        assertEquals("00:00:00", TimeFormat.formatDuration(0L));
    }

    @Test
    public void durationMinutesAndSeconds() {
        assertEquals("00:03:05", TimeFormat.formatDuration(185L));
    }

    @Test
    public void durationHoursMinutesSeconds() {
        assertEquals("02:01:01", TimeFormat.formatDuration(7261L));
    }

    @Test
    public void durationNegativeClampsToZero() {
        assertEquals("00:00:00", TimeFormat.formatDuration(-10L));
    }

    @Test
    public void clockUnderOneHour() {
        assertEquals("03:05", TimeFormat.formatClock(185_000L));
    }

    @Test
    public void clockOverOneHour() {
        assertEquals("1:01:01", TimeFormat.formatClock(3_661_000L));
    }

    @Test
    public void clockZero() {
        assertEquals("00:00", TimeFormat.formatClock(0L));
    }
}
