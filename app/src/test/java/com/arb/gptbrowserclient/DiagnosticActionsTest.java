package com.arb.gptbrowserclient;

import org.junit.Test;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class DiagnosticActionsTest {
    @Test public void copyUsesExactSelectedReport(){
        AtomicReference<String> clipboard=new AtomicReference<>();
        DiagnosticActions.copy("first occurrence",clipboard::set);assertEquals("first occurrence",clipboard.get());
        DiagnosticActions.copy("second occurrence",clipboard::set);assertEquals("second occurrence",clipboard.get());
    }
    @Test public void clipboardFailureIsNotConvertedToSuccess(){
        try{DiagnosticActions.copy("first occurrence",s->{throw new SecurityException("Denied");});fail("Copy failure swallowed");}
        catch(SecurityException expected){}
    }
    @Test public void largeReportRequiresAlternativeInsteadOfTruncatedCopy(){
        String large="a".repeat(500001);
        try{DiagnosticActions.copy(large,s->fail("Large report sent"));fail("Large report accepted");}
        catch(IllegalStateException expected){}
    }
}
