package com.arb.gptbrowserclient;
import org.junit.Test;
import org.mozilla.geckoview.GeckoSession.PermissionDelegate;
import android.app.ApplicationExitInfo;
import static org.junit.Assert.*;

public class BrowserRecoveryTest {
    @Test public void restoreDoesNotBroadenNavigationPolicy(){
        assertTrue(BrowserPolicy.restoreEntry("https://auth.openai.com/verify",true));
        assertTrue(BrowserPolicy.restoreEntry("https://chatgpt.com/",true));
        assertTrue(BrowserPolicy.restoreEntry("about:blank",false));
        assertFalse(BrowserPolicy.restoreEntry("about:blank",true));
        assertFalse(BrowserPolicy.restoreEntry("blob:https://chatgpt.com/test",true));
        assertFalse(BrowserPolicy.restoreEntry("https://external.example/",false));
        assertFalse(BrowserPolicy.restoreEntry("https://chatgpt.com.evil.example/",true));
    }
    @Test public void permissionsAreMappedWithoutArbitraryStrings(){
        assertEquals(DiagnosticEvent.Operation.PERMISSION_CAMERA,BrowserPermissions.androidType("android.permission.CAMERA"));
        assertEquals(DiagnosticEvent.Operation.PERMISSION_MICROPHONE,BrowserPermissions.androidType("android.permission.RECORD_AUDIO"));
        assertEquals(DiagnosticEvent.Operation.PERMISSION_OTHER,BrowserPermissions.androidType("private-secret"));
        assertEquals(DiagnosticEvent.Operation.PERMISSION_LOCATION,BrowserPermissions.contentType(PermissionDelegate.PERMISSION_GEOLOCATION));
        assertEquals(DiagnosticEvent.Operation.PERMISSION_OTHER,BrowserPermissions.contentType(-999));
    }
    @Test public void processReasonsDistinguishFailureAndNormalExit(){
        assertEquals(DiagnosticEvent.Kind.APP_EXIT_LOW_MEMORY,ProcessExitEvidence.classify(ApplicationExitInfo.REASON_LOW_MEMORY));
        assertEquals(DiagnosticEvent.Kind.APP_EXIT_CRASH,ProcessExitEvidence.classify(ApplicationExitInfo.REASON_CRASH_NATIVE));
        assertEquals(DiagnosticEvent.Kind.APP_EXIT_ANR,ProcessExitEvidence.classify(ApplicationExitInfo.REASON_ANR));
        assertNull(ProcessExitEvidence.classify(ApplicationExitInfo.REASON_USER_REQUESTED));
        assertEquals(DiagnosticEvent.Kind.APP_EXIT_OTHER,ProcessExitEvidence.classify(-123));
    }
}
