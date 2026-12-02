package com.arb.gptbrowserclient;

/** Last engine-reported state belongs to a session, never a particular Activity. */
final class BrowserState {
    String hostname="";
    boolean back,forward,loading,failed,crashed;
    int progress,security; // 0 unknown, 1 secure, 2 not secure
    void start(){loading=true;failed=false;progress=0;security=0;}
    void stop(boolean success){loading=false;failed=!success;progress=success?100:progress;}
    void crash(){crashed=true;loading=false;failed=true;back=false;forward=false;security=0;}
}
