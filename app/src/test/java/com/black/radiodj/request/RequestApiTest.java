package com.black.radiodj.request;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RequestApiTest {

    @Test
    public void acceptsPlainHttpsUrl() {
        assertEquals("https://geminifm.workers.dev", RequestApi.normalizeBaseUrl("https://geminifm.workers.dev"));
        assertEquals("https://geminifm.workers.dev", RequestApi.normalizeBaseUrl("  HTTPS://geminifm.workers.dev/  "));
    }

    @Test
    public void stripsPastedEndpointSuffixes() {
        assertEquals("https://x.workers.dev", RequestApi.normalizeBaseUrl("https://x.workers.dev/chat"));
        assertEquals("https://x.workers.dev", RequestApi.normalizeBaseUrl("https://x.workers.dev/chat/"));
        assertEquals("https://x.workers.dev", RequestApi.normalizeBaseUrl("https://x.workers.dev/dj/poll"));
        assertEquals("https://x.workers.dev", RequestApi.normalizeBaseUrl("https://x.workers.dev/status?a=1#b"));
    }

    @Test
    public void keepsPathPrefixIfAny() {
        assertEquals("https://example.com/radio", RequestApi.normalizeBaseUrl("https://example.com/radio/chat"));
    }

    @Test
    public void rejectsInsecureOrIncompleteUrls() {
        assertEquals("", RequestApi.normalizeBaseUrl("http://x.workers.dev"));
        assertEquals("", RequestApi.normalizeBaseUrl("x.workers.dev"));
        assertEquals("", RequestApi.normalizeBaseUrl(""));
        assertEquals("", RequestApi.normalizeBaseUrl(null));
        assertEquals("", RequestApi.normalizeBaseUrl("https://"));
        assertEquals("", RequestApi.normalizeBaseUrl("https:///"));
        assertEquals("", RequestApi.normalizeBaseUrl("https:///chat"));
        assertEquals("", RequestApi.normalizeBaseUrl("https://has space.com"));
    }
}
