package com.arb.gptbrowserclient;

import org.junit.Test;
import static org.junit.Assert.*;

public class BrowserPolicyTest {
    @Test public void allowsServiceAndKnownSignIn(){
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://chatgpt.com/"));
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("https://accounts.google.com/"));
    }
    @Test public void rejectsUnsafeSchemesAndCredentials(){
        for(String uri:new String[]{"http://chatgpt.com","javascript:alert(1)","file:///private","https://chatgpt.com@bad.example","https://chatgpt.com:8443"})
            assertEquals(uri,BrowserPolicy.Decision.DENY,BrowserPolicy.decide(uri));
    }
    @Test public void lookalikesRequireConfirmation(){
        assertEquals(BrowserPolicy.Decision.CONFIRM,BrowserPolicy.decide("https://chatgpt.com.bad.example"));
        assertEquals(BrowserPolicy.Decision.CONFIRM,BrowserPolicy.decide("https://fakeopenai.com"));
    }
    @Test public void onlyServiceBlobUrlsRemainInternal(){
        assertEquals(BrowserPolicy.Decision.ALLOW,BrowserPolicy.decide("blob:https://chatgpt.com/9a72c"));
        assertEquals(BrowserPolicy.Decision.DENY,BrowserPolicy.decide("blob:https://chatgpt.com.bad.example/9a72c"));
        assertEquals(BrowserPolicy.Decision.DENY,BrowserPolicy.decide("blob:https://accounts.google.com/9a72c"));
        assertEquals(BrowserPolicy.Decision.DENY,BrowserPolicy.decide("blob:http://chatgpt.com/9a72c"));
    }
    @Test public void hostDoesNotIncludePrivatePath(){
        assertEquals("chatgpt.com",BrowserPolicy.host("https://chatgpt.com/c/private?token=secret"));
    }
    @Test public void detachedSessionAllowsOnlyExistingServicePolicy(){
        assertTrue(BrowserPolicy.allowedWhileDetached("https://chatgpt.com/"));
        assertTrue(BrowserPolicy.allowedWhileDetached("https://auth.openai.com/"));
        assertFalse(BrowserPolicy.allowedWhileDetached("https://example.invalid/"));
        assertFalse(BrowserPolicy.allowedWhileDetached("http://chatgpt.com/"));
        assertFalse(BrowserPolicy.allowedWhileDetached("https://chatgpt.com.evil.invalid/"));
    }
}
