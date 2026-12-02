package com.arb.gptbrowserclient;

import org.junit.Test;
import static org.junit.Assert.*;

public class BrowserPolicyTest {
    @Test public void allowsServiceAndKnownSignIn(){
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://chatgpt.com/"));
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://accounts.google.com/"));
    }
    @Test public void rejectsUnsafeSchemesAndCredentials(){
        for(String uri:new String[]{"javascript:alert(1)","file:///private","data:text/html,test","intent://example.org/#Intent;end",
            "https://chatgpt.com@bad.example","https://example.org:0","https://example.org:65536","https://example.org:","https://example.org/with space","https://example.org\\@bad.example"})
            assertEquals(uri,BrowserPolicy.Decision.DENY,BrowserPolicy.decide(uri));
    }
    @Test public void debugAllowsGeneralSitesButDoesNotTrustLookalikes(){
        assertTrue(BuildConfig.DEBUG);
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://example.org/"));
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://chatgpt.com.bad.example"));
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://fakeopenai.com"));
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("http://example.org/"));
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://127.0.0.1:8443/"));
        assertFalse(BrowserPolicy.isServiceHost("https://chatgpt.com.bad.example"));
        assertFalse(BrowserPolicy.isServiceHost("http://chatgpt.com/"));
        assertFalse(BrowserPolicy.isServiceHost("https://chatgpt.com:8443/"));
        assertTrue(BrowserPolicy.isServiceHost("https://chatgpt.com:443/"));
    }
    @Test public void onlyServiceBlobUrlsRemainInternal(){
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("blob:https://chatgpt.com/9a72c"));
        assertEquals(BrowserPolicy.Decision.DENY,BrowserPolicy.decide("blob:https://chatgpt.com.bad.example/9a72c"));
        assertEquals(BrowserPolicy.Decision.DENY,BrowserPolicy.decide("blob:https://accounts.google.com/9a72c"));
        assertEquals(BrowserPolicy.Decision.DENY,BrowserPolicy.decide("blob:http://chatgpt.com/9a72c"));
    }
    @Test public void hostDoesNotIncludePrivatePath(){
        assertEquals("chatgpt.com",BrowserPolicy.host("https://chatgpt.com/c/private?token=secret"));
        assertEquals("example.org",BrowserPolicy.host("http://example.org:8080/test"));
        assertTrue(BrowserPolicy.isHttp("http://example.org/"));
        assertFalse(BrowserPolicy.isHttp("https://example.org/"));
    }
    @Test public void detachedSessionMatchesDebugNavigationPolicy(){
        assertTrue(BrowserPolicy.allowedWhileDetached("https://chatgpt.com/"));
        assertTrue(BrowserPolicy.allowedWhileDetached("https://auth.openai.com/"));
        assertTrue(BrowserPolicy.allowedWhileDetached("https://example.invalid/"));
        assertTrue(BrowserPolicy.allowedWhileDetached("http://example.org/"));
        assertFalse(BrowserPolicy.allowedWhileDetached("file:///private"));
    }
    @Test public void addressInputDefaultsToHttpsAndPreservesExplicitHttp(){
        assertEquals("https://example.org",BrowserPolicy.addressInput(" example.org "));
        assertEquals("https://example.org:8443/a?x=1#section",BrowserPolicy.addressInput("example.org:8443/a?x=1#section"));
        assertEquals("http://example.org/a",BrowserPolicy.addressInput("http://example.org/a"));
        assertEquals("https://[::1]:8443/",BrowserPolicy.addressInput("[::1]:8443/"));
        assertEquals("https://127.0.0.1:8443/",BrowserPolicy.addressInput("127.0.0.1:8443/"));
    }
    @Test public void addressInputRejectsSearchUnsafeAndAmbiguousInput(){
        for(String raw:new String[]{"","search words","//example.org","javascript:alert(1)","file:///private","data:text/html,x",
            "mailto:user@example.org","javascript:123","https://user@example.org/","https://example.org:65536","https://example.org/a b",
            "https://example.org/\\test","https://example.org/\nnext","https:///example.org"})
            assertNull(raw,BrowserPolicy.addressInput(raw));
        assertNull(BrowserPolicy.addressInput(null));
        assertNull(BrowserPolicy.addressInput("a".repeat(8193)));
    }
    @Test public void generalSitesNeverBecomeDurableOrOpaqueRecoveryTargets(){
        for(String uri:new String[]{"https://example.org/","http://example.org/","https://chatgpt.com.bad.example/","https://chatgpt.com:8443/c/12345678-1234-1234-1234-123456789abc"}){
            assertNull(BrowserPolicy.automaticRecoveryTarget(uri));assertFalse(BrowserPolicy.restoreEntry(uri,true));
        }
        assertEquals("https://example.org/a?x=1",BrowserPolicy.addressForDisplay("https://example.org/a?x=1"));
        assertEquals("",BrowserPolicy.addressForDisplay("about:blank"));
        assertTrue(BrowserPolicy.sameOrigin("https://example.org:443/a","https://example.org/b"));
        assertFalse(BrowserPolicy.sameOrigin("https://example.org/a","http://example.org/b"));
        assertFalse(BrowserPolicy.sameOrigin("https://example.org/a","https://example.org:8443/b"));
        BrowserState state=new BrowserState();state.location("https://example.org/a");
        assertEquals("https://example.org/a",state.address);state.stop(true);state.firstPaint();state.kill();
        assertEquals("https://example.org/a",state.address);assertNull(state.claimAutomaticRecovery(1000));
    }
}
