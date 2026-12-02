package com.arb.gptbrowserclient;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/** Best-effort sanitized observation of the previous main process, never raw traces or descriptions. */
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
    static void recover(Context context,DiagnosticHistory history){
        if(Build.VERSION.SDK_INT<30)return;
        try{
            ActivityManager manager=context.getSystemService(ActivityManager.class);
            if(manager==null)return;
            SharedPreferences prefs=context.getSharedPreferences("exit-observation",Context.MODE_PRIVATE);
            long observed=prefs.getLong("observed",0);
            for(ApplicationExitInfo exit:manager.getHistoricalProcessExitReasons(context.getPackageName(),0,8)){
                if(!context.getPackageName().equals(exit.getProcessName()))continue;
                long timestamp=exit.getTimestamp();
                if(timestamp<=observed)break;
                DiagnosticEvent.Kind kind=classify(exit.getReason());
                if(kind==null||history.record(kind))prefs.edit().putLong("observed",timestamp).apply();
                break;
            }
        }catch(RuntimeException unavailable){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.HISTORY_FAILED,unavailable));}
    }
    private ProcessExitEvidence(){}
}
