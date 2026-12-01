package com.arb.gptbrowserclient;

import android.content.Context;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;

/** Access only on Android main thread. No Activity references retained here. */
final class BrowserSessions {
    private static GeckoRuntime runtime;
    private static GeckoSession primary;
    private static GeckoSession popup;
    static GeckoRuntime runtime(Context context) {
        if(runtime==null) runtime=GeckoRuntime.create(context.getApplicationContext());
        return runtime;
    }
    static GeckoSession primary(Context context) {
        if(primary==null || !primary.isOpen()) {
            primary=new GeckoSession();
            primary.open(runtime(context));
            primary.loadUri(BrowserPolicy.HOME);
        }
        return primary;
    }
    static GeckoSession active(Context context) { return popup==null?primary(context):popup; }
    static GeckoSession newPopup() {
        if(popup!=null) return null;
        popup=new GeckoSession(); // Gecko opens returned session itself.
        return popup;
    }
    static boolean isPopup(GeckoSession session) { return popup==session; }
    static void closePopup() {
        if(popup!=null){ GeckoSession old=popup; popup=null; old.close(); }
    }
    private BrowserSessions(){}
}
