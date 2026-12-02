package com.arb.gptbrowserclient;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Best-effort OS exit evidence. A non-main record is not proof of which Gecko session was killed. */
final class ProcessExitEvidence {
    static DiagnosticEvent.Kind classify(int reason){
        switch(reason){
            case ApplicationExitInfo.REASON_LOW_MEMORY:return DiagnosticEvent.Kind.APP_EXIT_LOW_MEMORY;
            case ApplicationExitInfo.REASON_CRASH:case ApplicationExitInfo.REASON_CRASH_NATIVE:return DiagnosticEvent.Kind.APP_EXIT_CRASH;
            case ApplicationExitInfo.REASON_ANR:return DiagnosticEvent.Kind.APP_EXIT_ANR;
            case ApplicationExitInfo.REASON_USER_REQUESTED:case ApplicationExitInfo.REASON_USER_STOPPED:
            case ApplicationExitInfo.REASON_PACKAGE_UPDATED:case ApplicationExitInfo.REASON_EXIT_SELF:return null;
            default:return DiagnosticEvent.Kind.APP_EXIT_OTHER;
        }
    }
    static DiagnosticEvent.Kind classifyChild(int reason){
        DiagnosticEvent.Kind main=classify(reason);
        if(main==null)return null;
        if(main==DiagnosticEvent.Kind.APP_EXIT_LOW_MEMORY)return DiagnosticEvent.Kind.CHILD_EXIT_LOW_MEMORY;
        if(main==DiagnosticEvent.Kind.APP_EXIT_CRASH)return DiagnosticEvent.Kind.CHILD_EXIT_CRASH;
        return DiagnosticEvent.Kind.CHILD_EXIT_OTHER;
    }
    static synchronized void recover(Context context,DiagnosticHistory history){
        if(Build.VERSION.SDK_INT<30)return;
        try{
            ActivityManager manager=context.getSystemService(ActivityManager.class);
            if(manager==null)return;
            SharedPreferences prefs=context.getSharedPreferences("exit-observation",Context.MODE_PRIVATE);
            long observed=prefs.getLong("observed",0);
            Set<String> previous=new HashSet<>(prefs.getStringSet("nonmain-observed-v1",Collections.emptySet()));
            Set<String> next=new HashSet<>();Set<String> retained=null;
            List<ApplicationExitInfo> exits=manager.getHistoricalProcessExitReasons(context.getPackageName(),0,32);
            boolean mainSeen=false;
            for(ApplicationExitInfo exit:exits){
                long timestamp=exit.getTimestamp();if(timestamp<=0)continue;
                boolean main=context.getPackageName().equals(exit.getProcessName());
                if(main){
                    if(mainSeen)continue;mainSeen=true;
                    if(timestamp<=observed)continue;
                    DiagnosticEvent.Kind kind=classify(exit.getReason());
                    if(kind==null||record(history,exit,true,kind,null))prefs.edit().putLong("observed",timestamp).apply();
                }else{
                    // Do not retain process names, raw PIDs, traces, or descriptions. UUID identifies only this OS exit.
                    String id=UUID.nameUUIDFromBytes(("nonmain:"+timestamp+":"+exit.getPid()+":"+exit.getReason()).getBytes(StandardCharsets.UTF_8)).toString();
                    if(previous.contains(id)){next.add(id);continue;}
                    DiagnosticEvent.Kind kind=classifyChild(exit.getReason());
                    if(kind==null||timestamp<System.currentTimeMillis()-30L*24*60*60*1000){next.add(id);continue;}
                    if(retained==null){retained=new HashSet<>();for(DiagnosticReport report:history.snapshot().reports)retained.add(report.event.id);}
                    if(retained.contains(id)||record(history,exit,false,kind,id)){next.add(id);retained.add(id);}
                }
            }
            if(!previous.equals(next))prefs.edit().putStringSet("nonmain-observed-v1",next).apply();
        }catch(RuntimeException unavailable){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.HISTORY_FAILED,unavailable));}
    }
    private static boolean record(DiagnosticHistory history,ApplicationExitInfo exit,boolean main,DiagnosticEvent.Kind kind,String id){
        if(Build.VERSION.SDK_INT<30)return false; // Defensive API guard, also establishes the lint contract.
        DiagnosticEvent event=id==null?new DiagnosticEvent(kind):new DiagnosticEvent(kind,null,null,id,Instant.now());
        // Zero memory is OS-unavailable; it is not proof that the process used no memory.
        DiagnosticContext.Exit detail=new DiagnosticContext.Exit(Instant.ofEpochMilli(exit.getTimestamp()),main,exit.getReason(),exit.getStatus(),
            exit.getImportance()>0?exit.getImportance():-1,exit.getPss()>0?exit.getPss():-1,exit.getRss()>0?exit.getRss():-1);
        return history.record(history.capture(event,detail));
    }
    private ProcessExitEvidence(){}
}
