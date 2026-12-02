package com.arb.gptbrowserclient;

import org.junit.Test;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

public class DiagnosticReportTest {
    @Test public void boundedTypedRecordPreservesCrashTimeBuildIdentity()throws Exception{
        DiagnosticEvent e=DiagnosticEvent.failure(DiagnosticEvent.Kind.APP_CRASH,new IllegalStateException("token=secret"));
        DiagnosticReport original=new DiagnosticReport(e,"0.0.1-dev","518924bfd077ae30f36aefc8cdbdad289afbf5fe","161.0.20261118180411","arm64-debug",36,Collections.nCopies(24,DiagnosticEvent.Operation.APP_OPEN));
        DiagnosticReport decoded=DiagnosticReport.decode(original.encode());
        assertEquals(original.text(),decoded.text());assertEquals(e.id,decoded.event.id);assertEquals(e.time,decoded.event.time);
        assertEquals(original.revision,decoded.revision);assertEquals(20,decoded.operations.size());assertFalse(decoded.text().contains("token=secret"));
        assertEquals("java.lang.IllegalStateException",decoded.structured().get("exceptionType"));
    }
    @Test public void schemaFieldsAndActualSafeEvidence(){
        IOException cause=new IOException("Output stream unavailable",new SecurityException("private-password"));
        DiagnosticEvent e=DiagnosticEvent.failure(DiagnosticEvent.Kind.DOWNLOAD_FAILED,cause);
        DiagnosticReport r=new DiagnosticReport(e,"0.0.1-dev","Unavailable","161.0","x64-debug",36,Collections.emptyList());
        Map<String,Object> m=r.structured();
        Set<String> keys=new HashSet<>(Arrays.asList("schemaVersion","app","version","variant","revision","timestamp","occurrenceId","correlationId","errorId","severity","component","operation","description","expected","actual","localState","remoteState","environment","exceptionType","systemMessage","httpStatus","providerResponse","causeChain","stackFrames","events","retry","retryCount","recovery","omissions"));
        assertEquals(keys,m.keySet());assertEquals(1,m.get("schemaVersion"));assertEquals("java.io.IOException",m.get("exceptionType"));
        assertEquals(Collections.singletonList("java.lang.SecurityException"),m.get("causeChain"));assertTrue(r.text().contains("Output stream unavailable"));
        assertFalse(r.text().contains("private-password"));assertNull(m.get("httpStatus"));assertNull(m.get("correlationId"));
    }
    @Test public void httpStatusRetainedWithoutProviderPayload(){
        DiagnosticEvent e=DiagnosticEvent.httpFailure(DiagnosticEvent.Kind.DOWNLOAD_FAILED,403);
        DiagnosticReport r=new DiagnosticReport(e,"0.0.1-dev","Unavailable","161.0","arm64-debug",36,Collections.emptyList());
        assertEquals(403,r.structured().get("httpStatus"));assertTrue(r.text().contains("HTTP status: 403"));
    }
    @Test public void lifecycleAndPermissionReportsRemainTypedAndLegacyProcessCodeDecodes()throws Exception{
        for(DiagnosticEvent.Kind k:Arrays.asList(DiagnosticEvent.Kind.PROCESS_FAILED,DiagnosticEvent.Kind.CONTENT_CRASH,
                DiagnosticEvent.Kind.CONTENT_KILL,DiagnosticEvent.Kind.PERMISSION_POLICY,DiagnosticEvent.Kind.APP_EXIT_LOW_MEMORY)){
            DiagnosticReport r=new DiagnosticReport(new DiagnosticEvent(k),"0.0.1-dev","Unavailable","161.0","arm64-debug",36,
                Arrays.asList(DiagnosticEvent.Operation.APP_PAUSE,DiagnosticEvent.Operation.APP_RESUME,DiagnosticEvent.Operation.PERMISSION_CAMERA));
            DiagnosticReport restored=DiagnosticReport.decode(r.encode());assertEquals(r.text(),restored.text());
            assertTrue(restored.text().contains("PERMISSION_CAMERA"));assertTrue(restored.text().contains(k.code));
        }
        assertNotEquals(DiagnosticEvent.Kind.CONTENT_CRASH.code,DiagnosticEvent.Kind.CONTENT_KILL.code);
        assertEquals("Information",DiagnosticEvent.Kind.PERMISSION_POLICY.severity);
    }
    @Test public void contextRoundTripRetainsTypedMemoryTraceAndNonMainExit()throws Exception{
        Instant time=Instant.ofEpochMilli(1796190000000L);UUID session=UUID.randomUUID();
        DiagnosticContext.Memory memory=new DiagnosticContext.Memory(time,1024,2048,512,128,512,256,1,100);
        DiagnosticContext.Exit exit=new DiagnosticContext.Exit(time,false,3,9,400,999,1999);
        DiagnosticContext context=new DiagnosticContext(Collections.singletonList(new DiagnosticContext.Mark(time,session)),memory,memory,20,time,exit);
        DiagnosticReport r=new DiagnosticReport(new DiagnosticEvent(DiagnosticEvent.Kind.CONTENT_KILL),"0.0.1-dev","Unavailable","161.0","arm64-debug",36,Collections.singletonList(DiagnosticEvent.Operation.CONTENT_KILLED),context);
        DiagnosticReport decoded=DiagnosticReport.decode(r.encode());
        assertArrayEquals(r.encode(),decoded.encode());assertEquals(r.text(),decoded.text());
        assertTrue(decoded.text().contains("GBC-text-v3"));assertTrue(decoded.text().contains(session.toString()));
        assertTrue(decoded.text().contains("main PSS KiB=256"));assertTrue(decoded.text().contains("role=non-main package process"));
        assertTrue(decoded.text().contains("exact callback correlation unavailable"));assertEquals(1,decoded.structured().get("schemaVersion"));
    }
    @Test public void groupingKeepsEveryOccurrenceAndSeparatesBuilds(){
        DiagnosticEvent.Kind kind=DiagnosticEvent.Kind.CONTENT_KILL;
        String sha="1111111111111111111111111111111111111111",other="2222222222222222222222222222222222222222";
        DiagnosticReport first=new DiagnosticReport(new DiagnosticEvent(kind),"0.0.1-dev",sha,"161.0","arm64-debug",36,Collections.emptyList());
        DiagnosticReport repeat=new DiagnosticReport(new DiagnosticEvent(kind),"0.0.1-dev",sha,"161.0","arm64-debug",36,Collections.emptyList());
        DiagnosticReport newBuild=new DiagnosticReport(new DiagnosticEvent(kind),"0.0.1-dev",other,"161.0","arm64-debug",36,Collections.emptyList());
        List<List<DiagnosticReport>> groups=DiagnosticGroups.group(Arrays.asList(first,newBuild,repeat));
        assertEquals(2,groups.size());assertEquals(Arrays.asList(first,repeat),groups.get(0));assertEquals(Collections.singletonList(newBuild),groups.get(1));
        assertNotEquals(first.event.id,repeat.event.id);
    }
    @Test public void invalidPersistedRecordsAreRejected()throws Exception{
        DiagnosticReport r=new DiagnosticReport(new DiagnosticEvent(DiagnosticEvent.Kind.COPY_FAILED),"0.0.1-dev","Unavailable","161.0","arm64-debug",36,Collections.emptyList());
        byte[] bytes=r.encode();byte[] corrupt=Arrays.copyOf(bytes,bytes.length+1);
        try{DiagnosticReport.decode(corrupt);fail("Trailing payload accepted");}catch(IOException expected){}
        try{DiagnosticReport.decode(new byte[DiagnosticReport.MAX_RECORD_BYTES+1]);fail("Oversized payload accepted");}catch(IOException expected){}
    }
}
