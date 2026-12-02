package com.arb.gptbrowserclient;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collections;
import static org.junit.Assert.*;

public class PendingOperationsTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    private DiagnosticReport marker(PendingOperations.Slot slot){
        return new DiagnosticReport(new DiagnosticEvent(slot.failure),"0.0.1-dev","518924bfd077ae30f36aefc8cdbdad289afbf5fe",
            "161.0.20261118180411","arm64-debug",36,Collections.emptyList());
    }
    @Test public void survivesNewStoreAndCannotReplaceUnsettledOperation()throws Exception{
        File directory=temp.newFolder();PendingOperations p=new PendingOperations(directory);
        DiagnosticReport first=marker(PendingOperations.Slot.FILE),second=marker(PendingOperations.Slot.FILE);
        assertTrue(p.begin(PendingOperations.Slot.FILE,first));assertFalse(p.begin(PendingOperations.Slot.FILE,second));
        PendingOperations restart=new PendingOperations(directory);
        assertEquals(first.text(),restart.read(PendingOperations.Slot.FILE).text());
        assertFalse(restart.finish(PendingOperations.Slot.FILE,second));assertTrue(restart.finish(PendingOperations.Slot.FILE,first));
        assertNull(restart.read(PendingOperations.Slot.FILE));assertTrue(restart.begin(PendingOperations.Slot.FILE,second));
    }
    @Test public void fileAndExportSlotsDoNotInterfere()throws Exception{
        PendingOperations p=new PendingOperations(temp.newFolder());
        DiagnosticReport file=marker(PendingOperations.Slot.FILE),export=marker(PendingOperations.Slot.EXPORT);
        assertTrue(p.begin(PendingOperations.Slot.FILE,file));assertTrue(p.begin(PendingOperations.Slot.EXPORT,export));
        assertTrue(p.finish(PendingOperations.Slot.FILE,file));assertEquals(export.event.id,p.read(PendingOperations.Slot.EXPORT).event.id);
    }
    @Test public void invalidMarkerFailsClosed()throws Exception{
        File directory=temp.newFolder();PendingOperations p=new PendingOperations(directory);
        Files.write(new File(directory,PendingOperations.Slot.FILE.filename).toPath(),new byte[]{1,2,3});
        assertFalse(p.begin(PendingOperations.Slot.FILE,marker(PendingOperations.Slot.FILE)));
        try{p.read(PendingOperations.Slot.FILE);fail("Invalid marker accepted");}catch(IOException expected){}
    }
}
