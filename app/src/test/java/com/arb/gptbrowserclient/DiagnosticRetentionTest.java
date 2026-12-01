package com.arb.gptbrowserclient;

import org.junit.Test;
import static org.junit.Assert.*;

public class DiagnosticRetentionTest {
    private static final long NOW=2000000000000L;
    @Test public void expiresRecordsOlderThanThirtyDays(){
        assertTrue(DiagnosticRetention.keep(NOW-DiagnosticRetention.MAX_AGE,1,0,0,NOW));
        assertFalse(DiagnosticRetention.keep(NOW-DiagnosticRetention.MAX_AGE-1,1,0,0,NOW));
        assertFalse(DiagnosticRetention.keep(NOW+1,1,0,0,NOW));
    }
    @Test public void boundsNumberOfRecords(){
        assertTrue(DiagnosticRetention.keep(NOW,1,499,0,NOW));
        assertFalse(DiagnosticRetention.keep(NOW,1,500,0,NOW));
    }
    @Test public void boundsBytesIncludingFallback(){
        assertTrue(DiagnosticRetention.keep(NOW,1,1,DiagnosticRetention.MAX_BYTES-1,NOW));
        assertFalse(DiagnosticRetention.keep(NOW,2,1,DiagnosticRetention.MAX_BYTES-1,NOW));
        assertFalse(DiagnosticRetention.keep(NOW,DiagnosticRetention.MAX_BYTES+1,0,0,NOW));
    }
}
