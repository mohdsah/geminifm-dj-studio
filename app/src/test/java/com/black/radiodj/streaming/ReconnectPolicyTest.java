package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;

public class ReconnectPolicyTest {

    @Test
    public void backoffGrowsAndIsCapped() {
        assertEquals(1000L, ReconnectPolicy.delayMs(1));
        assertEquals(2000L, ReconnectPolicy.delayMs(2));
        assertEquals(4000L, ReconnectPolicy.delayMs(3));
        assertEquals(8000L, ReconnectPolicy.delayMs(4));
        assertEquals(8000L, ReconnectPolicy.delayMs(50));
    }

    @Test
    public void attemptsAreLimited() {
        assertTrue(ReconnectPolicy.canRetry(1, 5));
        assertTrue(ReconnectPolicy.canRetry(5, 5));
        assertFalse(ReconnectPolicy.canRetry(6, 5));
        assertFalse(ReconnectPolicy.canRetry(1, 0));
    }

    @Test
    public void authFailureIsNotRetried() {
        assertFalse(ReconnectPolicy.isRetryable(new StreamErrors.AuthFailedException("x")));
        assertTrue(ReconnectPolicy.isRetryable(new StreamErrors.ServerUnavailableException("x")));
        assertTrue(ReconnectPolicy.isRetryable(new IOException("x")));
    }
}
