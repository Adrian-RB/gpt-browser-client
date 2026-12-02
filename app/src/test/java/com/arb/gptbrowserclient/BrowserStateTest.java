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
    @Test public void automaticRecoveryOnlyForPreviouslySuccessfulSafeGetAndIsBounded(){
        String chat="https://chatgpt.com/c/12345678-1234-1234-1234-123456789abc";
        BrowserState first=new BrowserState();first.start();first.location(chat);first.stop(true);first.kill();
        assertEquals(chat,first.claimAutomaticRecovery(1000));assertNull(first.claimAutomaticRecovery(1001));
        BrowserState second=new BrowserState();second.inheritAutomaticLimit(first);
        second.start();second.location(chat);second.stop(true);second.kill();
        assertNull(second.claimAutomaticRecovery(60999));assertEquals(chat,second.claimAutomaticRecovery(61000));
    }
    @Test public void neverAutomaticallyRecoverAuthUnfinishedFailedOrCrashedPages(){
        String[] unsafe={"https://chatgpt.com/c/12345678-1234-1234-1234-123456789abc?x=1","https://chatgpt.com/auth/login","https://auth.openai.com/","https://chatgpt.com.evil.example/","https://chatgpt.com/#form","https://chatgpt.com/g/example"};
        for(String uri:unsafe){BrowserState s=new BrowserState();s.start();s.location(uri);s.stop(true);s.kill();assertNull(s.claimAutomaticRecovery(1));}
        BrowserState s=new BrowserState();s.start();s.location(BrowserPolicy.HOME);s.kill();assertNull(s.claimAutomaticRecovery(1));
        s=new BrowserState();s.start();s.location(BrowserPolicy.HOME);s.stop(false);s.kill();assertNull(s.claimAutomaticRecovery(1));
        s=new BrowserState();s.start();s.location(BrowserPolicy.HOME);s.stop(true);s.crash();assertNull(s.claimAutomaticRecovery(1));
    }
    @Test public void killedSessionIgnoresLateStateAndCompositeCallbacks(){
        BrowserState s=new BrowserState();s.start();assertTrue(s.firstComposite());assertFalse(s.firstComposite());
        s.kill();s.start();s.stop(true);s.firstPaint();s.paintReset();s.location(BrowserPolicy.HOME);
        assertTrue(s.crashed);assertFalse(s.loading);assertFalse(s.painted);assertFalse(s.firstComposite());assertNull(s.claimAutomaticRecovery(1));
    }
    @Test public void recoveryFailureAndPaintTimeoutReenableManualRecovery(){
        BrowserState s=new BrowserState();s.recovering=true;s.start();s.paintTimeout();
        assertFalse(s.recovering);assertTrue(s.needsRecovery(true));
        s=new BrowserState();s.recovering=true;s.start();s.stop(false);
        assertFalse(s.recovering);assertTrue(s.failed);
    }
    @Test public void navigationClearsStaleSecurity(){
        BrowserState state=new BrowserState();state.security=1;state.start();
        assertEquals(0,state.security);assertTrue(state.loading);state.stop(false);assertTrue(state.failed);assertFalse(state.loading);
    }
}
