package com.arb.gptbrowserclient;

import android.content.Context;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;

/** Main-thread session ownership; replace stale Activity delegates before reattachment. */
final class BrowserSessions {
    private static GeckoRuntime runtime;
    private static GeckoSession primary,popup;
    private static boolean needsInitialLoad;
    private static WeakReference<BrowserActivity> owner=new WeakReference<>(null);
    private static final IdentityHashMap<GeckoSession,BrowserState> states=new IdentityHashMap<>();
    static void claim(BrowserActivity next){
        BrowserActivity previous=owner.get();
        if(previous!=null&&previous!=next)previous.detachForReplacement();
        owner=new WeakReference<>(next);
    }
    static boolean owns(BrowserActivity candidate){return owner.get()==candidate;}
    static void release(BrowserActivity candidate){
        if(owns(candidate)){
            DiagnosticHistory history=((BrowserApplication)candidate.getApplication()).diagnostics();
            owner.clear();
            if(primary!=null)DetachedBrowser.bind(primary,state(primary),history,()->{});
            if(popup!=null){
                GeckoSession child=popup;
                DetachedBrowser.bind(child,state(child),history,()->{if(isPopup(child))closePopup();});
            }
        }
    }
    static GeckoRuntime runtime(Context context){
        if(runtime==null)runtime=GeckoRuntime.create(context.getApplicationContext());
        return runtime;
    }
    static BrowserState state(GeckoSession s){return states.computeIfAbsent(s,ignored->new BrowserState());}
    static GeckoSession primary(Context context){
        if(primary==null||!primary.isOpen()||state(primary).crashed){
            GeckoSession old=primary;
            if(old!=null){clear(old);states.remove(old);if(old.isOpen())old.close();}
            primary=null;
            GeckoSession replacement=new GeckoSession();
            replacement.open(runtime(context));primary=replacement;state(primary);needsInitialLoad=true;
        }
        return primary;
    }
    static boolean consumeInitialLoad(GeckoSession session){
        if(session!=primary||!needsInitialLoad)return false;
        needsInitialLoad=false;return true;
    }
    static GeckoSession active(Context context){
        if(popup!=null&&(!popup.isOpen()||state(popup).crashed))closePopup();
        return popup==null?primary(context):popup;
    }
    static GeckoSession newPopup(){
        if(popup!=null)return null;
        popup=new GeckoSession();state(popup);return popup;
    }
    static boolean isPopup(GeckoSession session){return popup!=null&&popup==session;}
    static void closePopup(){
        if(popup!=null){
            GeckoSession old=popup;popup=null;clear(old);states.remove(old);if(old.isOpen())old.close();
        }
    }
    private static void clear(GeckoSession session){
        if(session==null)return;
        session.setNavigationDelegate(null);session.setProgressDelegate(null);session.setContentDelegate(null);
        session.setPromptDelegate(null);session.setPermissionDelegate(null);
    }
    private BrowserSessions(){}
}
