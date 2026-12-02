package com.arb.gptbrowserclient;

/** Last engine-reported state belongs to a session, never a particular Activity. */
final class BrowserState {
    private static final long AUTO_COOLDOWN_MS=60000;
    final java.util.UUID diagnosticId=java.util.UUID.randomUUID();
    String hostname="";
    boolean back,forward,loading,failed,crashed,painted,stalled,recovering;
    boolean successfulPage,composited,automaticRecovery,initialPending;
    private String committedTarget,killTarget;
    private long lastAutomaticAttempt=-1;
    int progress,security; // 0 unknown, 1 secure, 2 not secure
    void location(String value){if(!crashed){hostname=BrowserPolicy.host(value);committedTarget=BrowserPolicy.automaticRecoveryTarget(value);}}
    String settledRoute(){return successfulPage&&painted&&!loading&&!failed&&!crashed?committedTarget:null;}
    void start(){if(crashed)return;if(!recovering)automaticRecovery=false;loading=true;failed=false;painted=false;stalled=false;successfulPage=false;composited=false;progress=0;security=0;committedTarget=null;}
    boolean firstComposite(){if(crashed||composited)return false;composited=true;return true;}
    void firstPaint(){if(!crashed){painted=true;stalled=false;}}
    void paintReset(){if(!crashed){painted=false;stalled=false;composited=false;}}
    boolean needsRecovery(boolean open){return crashed||!open||stalled;}
    boolean canWatchPaint(){return !painted&&!failed&&!crashed&&!stalled;}
    void paintTimeout(){if(canWatchPaint()){stalled=true;recovering=false;}}
    void stop(boolean success){if(crashed)return;loading=false;recovering=false;failed=!success;successfulPage=success;progress=success?100:progress;}
    void crash(){initialPending=false;crashed=true;loading=false;failed=true;painted=false;stalled=false;recovering=false;back=false;forward=false;security=0;successfulPage=false;committedTarget=null;killTarget=null;}
    void kill(){String target=successfulPage&&!loading&&!failed?committedTarget:null;crash();killTarget=target;}
    String claimAutomaticRecovery(long now){
        if(!crashed||killTarget==null||now<0||(lastAutomaticAttempt>=0&&now-lastAutomaticAttempt<AUTO_COOLDOWN_MS))return null;
        String target=killTarget;killTarget=null;lastAutomaticAttempt=now;return target;
    }
    void inheritAutomaticLimit(BrowserState previous){lastAutomaticAttempt=previous.lastAutomaticAttempt;}
}
