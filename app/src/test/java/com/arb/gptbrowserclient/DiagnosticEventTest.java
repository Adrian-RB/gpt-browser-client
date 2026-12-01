package com.arb.gptbrowserclient;

import org.junit.Test;
import static org.junit.Assert.*;

public class DiagnosticEventTest {
    @Test public void stableCodesAndUniqueOccurrences(){
        DiagnosticEvent first=new DiagnosticEvent(DiagnosticEvent.Kind.PAGE_FAILED);
        DiagnosticEvent second=new DiagnosticEvent(DiagnosticEvent.Kind.PAGE_FAILED);
        assertNotEquals(first.id,second.id);
        String report=first.report("0.0.1-dev","Unavailable","candidate");
        assertTrue(report.contains("GV-LOAD"));
        assertTrue(report.contains("cause is unknown"));
        assertTrue(report.contains("omitted"));
    }
}
