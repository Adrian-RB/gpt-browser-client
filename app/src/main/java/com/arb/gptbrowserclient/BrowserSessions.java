package com.arb.gptbrowserclient;

import android.content.Context;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;

/** Access only on Android main thread. No Activity references retained here. */
final class BrowserSessions {
    private static GeckoRuntime runtime;
    private static GeckoSession primary;
    private static GeckoSession popup;
    private static boolean needsInitialLoad;
    static GeckoRuntime runtime(Context context) {
        if(runtime==null) runtime=GeckoRuntime.create(context.getApplicationContext());
        return runtime;
    }
    static GeckoSession primary(Context context) {
        if(primary==null || !primary.isOpen()) {
            primary=new GeckoSession();
            primary.open(runtime(context));
            needsInitialLoad=true;
        }
        return primary;
    }
    static boolean consumeInitialLoad(GeckoSession session){
        if(session!=primary||!needsInitialLoad)return false;
        needsInitialLoad=false;
        return true;
    }
    static GeckoSession active(Context context) { return popup==null?primary(context):popup; }
    static GeckoSession newPopup() {
        if(popup!=null) return null;
        popup=new GeckoSession(); // Gecko opens returned session itself.
        return popup;
    }
    static boolean isPopup(GeckoSession session) { return popup==session; }
    static void closePopup() {
        if(popup!=null){ GeckoSession old=popup; popup=null; clear(old); old.close(); }
    }
    private static void clear(GeckoSession session){
        if(session==null)return;
        session.setNavigationDelegate(null);
        session.setProgressDelegate(null);
        session.setContentDelegate(null);
        session.setPromptDelegate(null);
        session.setPermissionDelegate(null);
    }
    static void clearDelegates(){clear(primary);clear(popup);}
    private BrowserSessions(){}
}
