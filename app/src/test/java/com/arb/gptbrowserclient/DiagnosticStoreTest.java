package com.arb.gptbrowserclient;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.util.Collections;
import static org.junit.Assert.*;

public class DiagnosticStoreTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private DiagnosticReport report(){
        return new DiagnosticReport(new DiagnosticEvent(DiagnosticEvent.Kind.PAGE_FAILED),"0.0.1-dev",
            "518924bfd077ae30f36aefc8cdbdad289afbf5fe","161.0.20261118180411","arm64-debug",36,Collections.emptyList());
    }
    @Test public void storedOccurrenceRoundTripsAndClearIsConfirmed()throws Exception{
        DiagnosticStore s=new DiagnosticStore(temp.newFolder());DiagnosticReport a=report(),b=report();
        assertTrue(s.write(a));assertTrue(s.write(b));
        DiagnosticStore.Snapshot snapshot=s.snapshot(System.currentTimeMillis());
        assertTrue(snapshot.complete);assertEquals(2,snapshot.reports.size());
        assertTrue(snapshot.reports.stream().anyMatch(x->x.event.id.equals(a.event.id)&&x.text().equals(a.text())));
        assertTrue(s.clear());assertTrue(s.snapshot(System.currentTimeMillis()).reports.isEmpty());
    }
    @Test public void unavailableDirectoryIsNotEmptySuccess()throws Exception{
        DiagnosticStore s=new DiagnosticStore(temp.newFile());
        assertFalse(s.write(report()));assertFalse(s.snapshot(System.currentTimeMillis()).complete);assertFalse(s.clear());
    }
    @Test public void invalidStoredPayloadCannotReachDisplay()throws Exception{
        File dir=temp.newFolder();DiagnosticStore s=new DiagnosticStore(dir);DiagnosticReport a=report();
        Files.write(new File(dir,a.event.id+".gbc").toPath(),"private token=secret".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        DiagnosticStore.Snapshot snapshot=s.snapshot(System.currentTimeMillis());
        assertFalse(snapshot.complete);assertTrue(snapshot.reports.isEmpty());assertTrue(s.clear());
    }
    @Test public void expiredRecordIsPruned()throws Exception{
        File dir=temp.newFolder();DiagnosticStore s=new DiagnosticStore(dir);DiagnosticReport r=report();
        assertTrue(s.write(r));File f=new File(dir,r.event.id+".gbc");
        assertTrue(f.setLastModified(System.currentTimeMillis()-DiagnosticRetention.MAX_AGE-10000));
        assertTrue(s.snapshot(System.currentTimeMillis()).reports.isEmpty());assertFalse(f.exists());
    }
}
