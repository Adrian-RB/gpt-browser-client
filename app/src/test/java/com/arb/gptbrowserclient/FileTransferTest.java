package com.arb.gptbrowserclient;

import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;

public class FileTransferTest {
    @Test public void metadataHasSafeFallback(){
        assertEquals("application/pdf",FileTransfer.mime("application/pdf; charset=UTF-8"));
        assertEquals("application/octet-stream",FileTransfer.mime("bad\nheader"));
        assertEquals("example.pdf",FileTransfer.name("attachment; filename=\"example.pdf\"","application/pdf"));
        assertEquals("chatgpt-download.pdf",FileTransfer.name("attachment; filename=\"../../private.pdf\"","application/pdf"));
    }
    @Test public void transferRequiresWriteAndClose()throws Exception{
        byte[] bytes={1,2,3};ByteArrayOutputStream out=new ByteArrayOutputStream();
        FileTransfer.transfer(new ByteArrayInputStream(bytes),out,()->false);assertArrayEquals(bytes,out.toByteArray());
        try{FileTransfer.transfer(new ByteArrayInputStream(bytes),new ByteArrayOutputStream(){
            @Override public void close()throws IOException{throw new IOException("Failed close");}
        },()->false);fail("Close failure reported as success");}catch(IOException expected){}
    }
    @Test public void interruptedTransferDoesNotWrite()throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try{FileTransfer.transfer(new ByteArrayInputStream(new byte[]{1}),out,()->true);fail("Cancelled transfer succeeded");}
        catch(InterruptedIOException expected){}
        assertEquals(0,out.size());
    }
}
