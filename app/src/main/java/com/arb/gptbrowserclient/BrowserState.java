package com.arb.gptbrowserclient;

/** Last engine-reported state belongs to a session, never a particular Activity. */
final class BrowserState {
    String hostname="";
    boolean back,forward,loading,failed,crashed,painted,stalled,recovering;
    int progress,security; // 0 unknown, 1 secure, 2 not secure
    void start(){loading=true;failed=false;painted=false;stalled=false;progress=0;security=0;}
    void firstPaint(){if(!crashed){painted=true;stalled=false;}}
    void paintReset(){painted=false;stalled=false;}
    boolean needsRecovery(boolean open){return crashed||!open||stalled;}
    boolean canWatchPaint(){return !painted&&!failed&&!crashed&&!stalled;}
    void paintTimeout(){if(canWatchPaint())stalled=true;}
    void stop(boolean success){loading=false;failed=!success;progress=success?100:progress;}
    void crash(){crashed=true;loading=false;failed=true;painted=false;stalled=false;recovering=false;back=false;forward=false;security=0;}
}
