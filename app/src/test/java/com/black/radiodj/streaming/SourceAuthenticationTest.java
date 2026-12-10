package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SourceAuthenticationTest {

    @Test
    public void basicHeaderEncodesUserAndPassword() {
        // base64("source:hackme") = c291cmNlOmhhY2ttZQ==
        assertEquals("Basic c291cmNlOmhhY2ttZQ==", SourceAuthentication.basic("source", "hackme"));
    }
}
