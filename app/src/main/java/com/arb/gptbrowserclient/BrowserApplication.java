package com.arb.gptbrowserclient;

import android.app.Application;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Process-scoped diagnostic store; best-effort crash marker without raw exception data. */
public final class BrowserApplication extends Application {
    private DiagnosticHistory history;
    private AtomicFile marker;
    @Override public void onCreate(){
        super.onCreate();
        history=new DiagnosticHistory(this);
        marker=new AtomicFile(new File(getNoBackupFilesDir(),"previous-crash.marker"));
        recoverCrash();
        installCrashMarker();
    }
    DiagnosticHistory diagnostics(){return history;}
    private void recoverCrash(){
        try{
            if(!marker.getBaseFile().exists())return;
            if(marker.getBaseFile().length()>160){marker.delete();return;}
            String[] fields=new String(marker.readFully(),StandardCharsets.US_ASCII).split("\n");
            if(fields.length!=2){marker.delete();return;}
            String id=UUID.fromString(fields[0]).toString();
            Instant time=Instant.parse(fields[1]);
            if(history.record(new DiagnosticEvent(DiagnosticEvent.Kind.APP_CRASH,null,null,id,time)))marker.delete();
        }catch(Exception ignored){
            // Retain unreadable evidence without displaying it; it contains no raw exception data by design.
        }
    }
    private void installCrashMarker(){
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        if(previous==null)return;
        AtomicBoolean writing=new AtomicBoolean(false);
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{
                if(writing.compareAndSet(false,true)){
                    FileOutputStream out=null;
                    try{
                        String data=UUID.randomUUID()+"\n"+Instant.now();
                        out=marker.startWrite();out.write(data.getBytes(StandardCharsets.US_ASCII));
                        marker.finishWrite(out);
                    }catch(Throwable ignored){if(out!=null)marker.failWrite(out);}
                }
            }catch(Throwable ignored){
                // Never interfere with the platform's normal crash handling.
            }finally{previous.uncaughtException(thread,error);}
        });
    }
}
