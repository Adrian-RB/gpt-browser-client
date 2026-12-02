package com.arb.gptbrowserclient;

import org.junit.Test;
import static org.junit.Assert.*;

public class BrowserStateTest {
    @Test public void stateBelongsToSessionAndCrashDisablesUnsafeActions(){
        BrowserState primary=new BrowserState(),popup=new BrowserState();
        primary.hostname="chatgpt.com";primary.back=true;primary.security=1;popup.hostname="auth.openai.com";popup.start();
        assertEquals("chatgpt.com",primary.hostname);assertTrue(primary.back);assertFalse(primary.loading);
        popup.crash();assertTrue(popup.crashed);assertFalse(popup.loading);assertFalse(popup.back);assertEquals(0,popup.security);
        assertTrue(primary.back);assertEquals(1,primary.security);
    }
    @Test public void paintTimeoutOffersRecoveryWithoutDeclaringCrash(){
        BrowserState state=new BrowserState();state.start();state.paintTimeout();
        assertTrue(state.needsRecovery(true));assertTrue(state.stalled);assertFalse(state.crashed);
        state.firstPaint();assertFalse(state.needsRecovery(true));assertTrue(state.painted);
        assertTrue(state.needsRecovery(false));state.crash();assertTrue(state.needsRecovery(true));
    }
    @Test public void paintedOrFailedPagesDoNotBecomeFalseTimeouts(){
        BrowserState state=new BrowserState();state.firstPaint();state.paintTimeout();assertFalse(state.stalled);
        state.start();state.stop(false);state.paintTimeout();assertFalse(state.stalled);
        state.start();state.paintReset();assertTrue(state.canWatchPaint());
    }
    @Test public void navigationClearsStaleSecurity(){
        BrowserState state=new BrowserState();state.security=1;state.start();
        assertEquals(0,state.security);assertTrue(state.loading);state.stop(false);assertTrue(state.failed);assertFalse(state.loading);
    }
}
