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
    @Test public void errorEvidenceIsNumericAndRawFieldsAreOmitted(){
        DiagnosticEvent event=new DiagnosticEvent(DiagnosticEvent.Kind.PAGE_FAILED,42,3);
        String report=event.report("0.0.1-dev","https://private.example/c?token=secret","161.0.20261118180411");
        assertTrue(report.contains("Report format: GBC-text-v2"));
        assertTrue(report.contains("Engine error code: 42"));
        assertTrue(report.contains("Engine error category: 3"));
        assertTrue(report.contains("Source: Unavailable"));
        assertFalse(report.contains("private.example"));
        assertFalse(report.contains("token=secret"));
    }
    @Test public void recoveredCrashRetainsIdentityAndTime(){
        String id="5fd8c83e-43f1-4a48-82bf-911ca2d0c7dd";
        java.time.Instant instant=java.time.Instant.parse("2026-11-30T19:00:00Z");
        DiagnosticEvent event=new DiagnosticEvent(DiagnosticEvent.Kind.APP_CRASH,null,null,id,instant);
        String report=event.report("0.0.1-dev","Unavailable","161.0");
        assertTrue(report.contains(id));
        assertTrue(report.contains(instant.toString()));
        assertTrue(report.contains("Severity: Critical"));
    }
}
