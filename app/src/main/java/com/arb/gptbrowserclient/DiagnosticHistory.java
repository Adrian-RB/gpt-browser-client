package com.arb.gptbrowserclient;

import android.content.Context;
import java.io.File;
import java.util.*;

/** Shared application-scope reporter. No Activity or website data retained. */
final class DiagnosticHistory {
    private final DiagnosticStore store;
    private final PendingOperations pending;
    private final Context context;
    private final ArrayDeque<DiagnosticEvent.Operation> trail=new ArrayDeque<>();
    private final ArrayDeque<DiagnosticContext.Mark> marks=new ArrayDeque<>();
    private DiagnosticContext.Memory background;
    private int trimLevel=-1;private java.time.Instant trimTime;
    private DiagnosticReport fallback;
    DiagnosticHistory(Context context){
        this.context=context.getApplicationContext();
        store=new DiagnosticStore(new File(context.getNoBackupFilesDir(),"diagnostics"));
        pending=new PendingOperations(new File(context.getNoBackupFilesDir(),"pending-operations"));
    }
    synchronized DiagnosticReport beginPending(PendingOperations.Slot slot){
        DiagnosticReport report=capture(new DiagnosticEvent(slot.failure));
        return pending.begin(slot,report)?report:null;
    }
    synchronized boolean finishPending(PendingOperations.Slot slot,DiagnosticReport expected){
        return pending.finish(slot,expected);
    }
    synchronized void recoverPending(){
        for(PendingOperations.Slot slot:PendingOperations.Slot.values()){
            try{
                DiagnosticReport report=pending.read(slot);
                if(report!=null){
                    boolean expired=!DiagnosticRetention.keep(report.event.time.toEpochMilli(),report.encode().length,0,0,System.currentTimeMillis());
                    // Do not retain an expired report; record the currently observed unresolved marker.
                    boolean saved=expired?record(DiagnosticEvent.Kind.PENDING_UNAVAILABLE):record(report);
                    if(saved&&!pending.finish(slot,report))record(DiagnosticEvent.Kind.HISTORY_FAILED);
                }
            }catch(PendingOperations.InvalidMarker invalid){
                // BrowserApplication invokes this only at process startup, before any Activity or worker.
                // The previous destination/remote outcome remains unknown. No file operation is replayed.
                DiagnosticEvent.Kind notice=slot==PendingOperations.Slot.FILE
                    ?DiagnosticEvent.Kind.INVALID_FILE_MARKER:DiagnosticEvent.Kind.INVALID_EXPORT_MARKER;
                if(!pending.repairInvalidAtStartup(slot,()->record(notice)))record(DiagnosticEvent.Kind.PENDING_UNAVAILABLE);
            }catch(Exception failure){record(DiagnosticEvent.failure(DiagnosticEvent.Kind.HISTORY_FAILED,failure));}
        }
    }
    synchronized void note(DiagnosticEvent.Operation operation){note(operation,null);}
    synchronized void note(DiagnosticEvent.Operation operation,UUID session){
        if(trail.size()==20){trail.removeFirst();marks.removeFirst();}
        trail.addLast(operation);marks.addLast(new DiagnosticContext.Mark(java.time.Instant.ofEpochMilli(System.currentTimeMillis()),session));
    }
    synchronized void noteTrim(int level){
        if(level<0)return;
        trimLevel=level;trimTime=java.time.Instant.ofEpochMilli(System.currentTimeMillis());note(DiagnosticEvent.Operation.MEMORY_TRIM);
    }
    void observeBackground(){
        DiagnosticContext.Memory observed=DiagnosticContext.Memory.observe(context,false);
        synchronized(this){background=observed;}
    }
    private static boolean sampleMemory(DiagnosticEvent.Kind kind){
        return kind==DiagnosticEvent.Kind.CONTENT_KILL||kind==DiagnosticEvent.Kind.CONTENT_CRASH||
            kind==DiagnosticEvent.Kind.SESSION_UNAVAILABLE||kind==DiagnosticEvent.Kind.PAINT_TIMEOUT||kind==DiagnosticEvent.Kind.RECOVERY_FAILED;
    }
    static DiagnosticReport build(DiagnosticEvent event,List<DiagnosticEvent.Operation> trail){
        return new DiagnosticReport(event,BuildConfig.VERSION_NAME,BuildConfig.SOURCE_REVISION,BuildConfig.GECKO_VERSION,
            BuildConfig.FLAVOR+"-"+BuildConfig.BUILD_TYPE,android.os.Build.VERSION.SDK_INT,trail);
    }
    synchronized DiagnosticReport capture(DiagnosticEvent event){return capture(event,null);}
    synchronized DiagnosticReport capture(DiagnosticEvent event,DiagnosticContext.Exit exit){
        DiagnosticContext.Memory current=sampleMemory(event.kind)?DiagnosticContext.Memory.observe(context,true):null;
        DiagnosticContext details=new DiagnosticContext(new ArrayList<>(marks),background,current,trimLevel,trimTime,exit);
        return new DiagnosticReport(event,BuildConfig.VERSION_NAME,BuildConfig.SOURCE_REVISION,BuildConfig.GECKO_VERSION,
            BuildConfig.FLAVOR+"-"+BuildConfig.BUILD_TYPE,android.os.Build.VERSION.SDK_INT,new ArrayList<>(trail),details);
    }
    synchronized boolean record(DiagnosticEvent.Kind kind){return record(new DiagnosticEvent(kind));}
    synchronized boolean record(DiagnosticEvent event){return record(capture(event));}
    synchronized boolean record(DiagnosticReport report){
        fallback=report;
        boolean saved=store.write(report);
        if(saved)fallback=null;
        return saved;
    }
    synchronized DiagnosticStore.Snapshot snapshot(){
        long now=System.currentTimeMillis();
        DiagnosticStore.Snapshot saved=store.snapshot(now);
        List<DiagnosticReport> result=new ArrayList<>();long bytes=0;
        if(fallback!=null){
            try{
                int size=fallback.encode().length;
                if(DiagnosticRetention.keep(fallback.event.time.toEpochMilli(),size,0,0,now)){result.add(fallback);bytes=size;}
                else fallback=null;
            }catch(Exception invalid){fallback=null;}
        }
        for(DiagnosticReport r:saved.reports){
            if(result.stream().anyMatch(x->x.event.id.equals(r.event.id)))continue;
            try{
                int size=r.encode().length;
                if(DiagnosticRetention.keep(r.event.time.toEpochMilli(),size,result.size(),bytes,now)){result.add(r);bytes+=size;}
            }catch(Exception invalid){return new DiagnosticStore.Snapshot(result,false);}
        }
        result.sort(Comparator.comparing((DiagnosticReport x)->x.event.time).reversed().thenComparing(x->x.event.id));
        return new DiagnosticStore.Snapshot(result,saved.complete&&fallback==null);
    }
    synchronized boolean clear(){
        boolean success=store.clear();if(success)fallback=null;return success;
    }
}
