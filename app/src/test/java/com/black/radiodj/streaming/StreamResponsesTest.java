package com.black.radiodj.streaming;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.io.IOException;

public class StreamResponsesTest {

    @Test
    public void icecast200IsAccepted() {
        assertNull(StreamResponses.interpretIcecast("HTTP/1.0 200 OK\r\n\r\n"));
    }

    @Test
    public void icecast401IsAuthFailure() {
        IOException e = StreamResponses.interpretIcecast("HTTP/1.0 401 Unauthorized\r\n\r\n");
        assertTrue(e instanceof StreamErrors.AuthFailedException);
    }

    @Test
    public void icecast403MountInUse() {
        IOException e = StreamResponses.interpretIcecast("HTTP/1.0 403 Mountpoint in use\r\n\r\n");
        assertTrue(e instanceof StreamErrors.SourceRejectedException);
        assertTrue(e.getMessage().contains("digunakan"));
    }

    @Test
    public void icecast404MountUnavailable() {
        IOException e = StreamResponses.interpretIcecast("HTTP/1.0 404 Not Found\r\n\r\n");
        assertTrue(e instanceof StreamErrors.SourceRejectedException);
    }

    @Test
    public void icecast400InvalidFormat() {
        IOException e = StreamResponses.interpretIcecast("HTTP/1.0 400 Bad Request\r\n\r\n");
        assertTrue(e.getMessage().contains("Format audio"));
    }

    @Test
    public void icecast503IsServerUnavailable() {
        IOException e = StreamResponses.interpretIcecast("HTTP/1.0 503 Service Unavailable\r\n\r\n");
        assertTrue(e instanceof StreamErrors.ServerUnavailableException);
    }

    @Test
    public void unknownResponseIsRejected() {
        IOException e = StreamResponses.interpretIcecast("garbage");
        assertTrue(e instanceof StreamErrors.ServerUnavailableException);
    }

    @Test
    public void shoutcastOkAndOk2AreAccepted() {
        assertNull(StreamResponses.interpretShoutcast("OK"));
        assertNull(StreamResponses.interpretShoutcast("OK2"));
    }

    @Test
    public void shoutcastInvalidPasswordIsAuthFailure() {
        IOException e = StreamResponses.interpretShoutcast("invalid password");
        assertTrue(e instanceof StreamErrors.AuthFailedException);
    }

    @Test
    public void shoutcastEmptyResponseIsUnavailable() {
        IOException e = StreamResponses.interpretShoutcast("");
        assertTrue(e instanceof StreamErrors.ServerUnavailableException);
    }

    @Test
    public void shoutcastOtherIsRejected() {
        assertFalse(StreamResponses.interpretShoutcast("nope") == null);
    }
}
