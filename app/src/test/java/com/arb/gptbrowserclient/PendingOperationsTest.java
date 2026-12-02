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
    @Test public void corruptRecordCanBeRepairedAfterDurableNotice()throws Exception{
        File directory=temp.newFolder();PendingOperations p=new PendingOperations(directory);
        File corrupt=new File(directory,PendingOperations.Slot.FILE.filename);
        Files.write(corrupt.toPath(),new byte[]{1,2,3});
        DiagnosticReport export=marker(PendingOperations.Slot.EXPORT);
        assertTrue(p.begin(PendingOperations.Slot.EXPORT,export));
        java.util.concurrent.atomic.AtomicBoolean notice=new java.util.concurrent.atomic.AtomicBoolean();
        assertTrue(p.repairInvalidAtStartup(PendingOperations.Slot.FILE,()->{assertTrue(corrupt.exists());notice.set(true);return true;}));
        assertTrue(notice.get());assertFalse(corrupt.exists());
        assertEquals(export.event.id,p.read(PendingOperations.Slot.EXPORT).event.id);
        assertTrue(p.begin(PendingOperations.Slot.FILE,marker(PendingOperations.Slot.FILE)));
    }
    @Test public void failureToSaveNoticePreservesCorruptRecord()throws Exception{
        File directory=temp.newFolder();PendingOperations p=new PendingOperations(directory);
        File corrupt=new File(directory,PendingOperations.Slot.EXPORT.filename);
        byte[] bytes={4,5,6};Files.write(corrupt.toPath(),bytes);
        assertFalse(p.repairInvalidAtStartup(PendingOperations.Slot.EXPORT,()->false));
        assertArrayEquals(bytes,Files.readAllBytes(corrupt.toPath()));
    }
    @Test public void validMissingAndUnexpectedFileTypesAreNotRepaired()throws Exception{
        File directory=temp.newFolder();PendingOperations p=new PendingOperations(directory);
        DiagnosticReport valid=marker(PendingOperations.Slot.FILE);
        assertTrue(p.begin(PendingOperations.Slot.FILE,valid));
        assertFalse(p.repairInvalidAtStartup(PendingOperations.Slot.FILE,()->{fail("Valid record changed");return true;}));
        assertEquals(valid.event.id,p.read(PendingOperations.Slot.FILE).event.id);
        assertFalse(p.repairInvalidAtStartup(PendingOperations.Slot.EXPORT,()->{fail("Missing record changed");return true;}));
        File unexpected=new File(directory,PendingOperations.Slot.EXPORT.filename);assertTrue(unexpected.mkdir());
        assertFalse(p.repairInvalidAtStartup(PendingOperations.Slot.EXPORT,()->{fail("Unexpected type changed");return true;}));
        assertTrue(unexpected.isDirectory());
    }
    @Test public void repairRechecksRecordBeforeDeletion()throws Exception{
        File directory=temp.newFolder();PendingOperations p=new PendingOperations(directory);
        File corrupt=new File(directory,PendingOperations.Slot.FILE.filename);
        Files.write(corrupt.toPath(),new byte[]{1,2,3});
        DiagnosticReport valid=marker(PendingOperations.Slot.FILE);
        assertFalse(p.repairInvalidAtStartup(PendingOperations.Slot.FILE,()->{
            try{Files.write(corrupt.toPath(),valid.encode());return true;}catch(IOException failure){throw new AssertionError(failure);}
        }));
        assertEquals(valid.event.id,p.read(PendingOperations.Slot.FILE).event.id);
    }
}
