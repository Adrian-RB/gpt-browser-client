package com.arb.gptbrowserclient;

import android.app.Application;
import android.util.AtomicFile;
import java.io.*;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;

/** Best effort crash capture retains crash-time build identity; OS handler always runs. */
public final class BrowserApplication extends Application {
    private DiagnosticHistory history;
    private AtomicFile marker;
    @Override public void onCreate(){
        super.onCreate();
        // Gecko also creates Android service processes. Only the owner process may touch shared app diagnostics.
        if(!getPackageName().equals(Application.getProcessName()))return;
        history=new DiagnosticHistory(this);
        marker=new AtomicFile(new File(getNoBackupFilesDir(),"previous-crash-v2.marker"));
        recoverCrash();history.recoverPending();ProcessExitEvidence.recover(this,history);installCrashMarker();
    }
    DiagnosticHistory diagnostics(){return history;}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);if(history!=null)history.noteTrim(level);}
    private void recoverCrash(){
        try{
            if(!marker.getBaseFile().exists()&&!new File(marker.getBaseFile().getPath()+".bak").exists())return;
            byte[] bytes;
            try(InputStream stream=marker.openRead()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                while((n=stream.read(buffer))!=-1){if(out.size()+n>DiagnosticReport.MAX_RECORD_BYTES)throw new IOException("Invalid marker");out.write(buffer,0,n);}
                bytes=out.toByteArray();
            }
            DiagnosticReport report=DiagnosticReport.decode(bytes);
            if(report.event.kind!=DiagnosticEvent.Kind.APP_CRASH)throw new IOException("Invalid marker");
            if(history.record(report))marker.delete();
        }catch(Exception failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.HISTORY_FAILED,failure));}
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
                        // No history lock in an uncaught-exception handler.
                        DiagnosticReport report=DiagnosticHistory.build(DiagnosticEvent.failure(DiagnosticEvent.Kind.APP_CRASH,error),Collections.emptyList());
                        out=marker.startWrite();out.write(report.encode());marker.finishWrite(out);
                    }catch(Throwable ignored){if(out!=null)marker.failWrite(out);}
                }
            }catch(Throwable ignored){}
            finally{previous.uncaughtException(thread,error);}
        });
    }
}
