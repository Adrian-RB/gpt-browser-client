package com.arb.gptbrowserclient;

import android.content.Context;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;

/** Main-thread process-scoped ownership. Never serialize Gecko's form-containing snapshots. */
final class BrowserSessions {
    private static GeckoRuntime runtime;
    private static GeckoSession primary,popup;
    private static boolean needsInitialLoad;
    private static RecoveryRouteStore routeStore;
    private static WeakReference<BrowserActivity> owner=new WeakReference<>(null);
    private static final IdentityHashMap<GeckoSession,BrowserState> states=new IdentityHashMap<>();
    private static final IdentityHashMap<GeckoSession,GeckoSession.SessionState> checkpoints=new IdentityHashMap<>();
    static void claim(BrowserActivity next){
        BrowserActivity previous=owner.get();
        if(previous!=null&&previous!=next)previous.detachForReplacement();
        owner=new WeakReference<>(next);
    }
    static boolean owns(BrowserActivity candidate){return owner.get()==candidate;}
    static boolean known(GeckoSession s){return s!=null&&(s==primary||s==popup);}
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
        if(runtime==null){runtime=GeckoRuntime.create(context.getApplicationContext());
            ReadingBridge.install(runtime,((BrowserApplication)context.getApplicationContext()).diagnostics());}
        return runtime;
    }
    static GeckoSession existingPrimary(){return primary;}
    static boolean observePosition(GeckoSession session,String route,ReadingPosition point){
        if(session!=primary||routeStore==null||!state(session).acceptPosition(route,point))return false;
        routeStore.position(route,point,state(session).diagnosticId);return true;
    }
    static void refreshReadingStatus(GeckoSession session){BrowserActivity activity=owner.get();if(activity!=null)activity.refreshReadingStatus(session);}
    static BrowserState state(GeckoSession s){return states.computeIfAbsent(s,ignored->new BrowserState());}
    private static GeckoSession open(Context context){
        GeckoSession replacement=new GeckoSession();
        replacement.open(runtime(context));
        replacement.setPriorityHint(GeckoSession.PRIORITY_DEFAULT);
        state(replacement);return replacement;
    }
    static GeckoSession primary(Context context){
        // Preserve a failed session and its checkpoint until the owner explicitly chooses recovery.
        if(primary==null){primary=open(context);ReadingBridge.bind(primary,((BrowserApplication)context.getApplicationContext()).diagnostics());needsInitialLoad=true;}
        return primary;
    }
    static boolean consumeInitialLoad(GeckoSession session){
        if(session!=primary||!needsInitialLoad)return false;
        needsInitialLoad=false;return true;
    }
    static void initialLoad(Context context,GeckoSession session,DiagnosticHistory history){
        if(session!=primary||routeStore!=null)throw new IllegalStateException("Unexpected initial recovery");
        BrowserState state=state(session);state.initialPending=true;state.recovering=true;
        routeStore=new RecoveryRouteStore(context.getApplicationContext(),history,()->{
            BrowserActivity activity=owner.get();
            if(activity!=null)activity.routeCheckpointUnavailable();
            else history.record(DiagnosticEvent.Kind.DURABLE_ROUTE_UNAVAILABLE);
        });
        routeStore.initial(result->{
            if(session!=primary||!session.isOpen()||state.crashed||state.stalled||!state.initialPending)return;
            state.initialPending=false;state.automaticRecovery=result.target!=null;
            if(result.target!=null)state.armPosition(result.target,result.position);
            BrowserActivity activity=owner.get();
            if(result.unavailable){
                // Do not replace an unconfirmed prior checkpoint with Home. The user can choose Home explicitly.
                state.crash();
                if(activity!=null)activity.initialRouteUnavailable(session);
                else history.record(DiagnosticEvent.Kind.DURABLE_ROUTE_UNAVAILABLE);
                return;
            }
            history.note(result.target==null?DiagnosticEvent.Operation.RECOVERY_HOME:DiagnosticEvent.Operation.DURABLE_ROUTE_CLAIMED,state.diagnosticId);
            ReadingBridge.beforeInitialNavigation(()->{
                if(session!=primary||!session.isOpen()||state.crashed||state.stalled)return;
                try{session.loadUri(result.target==null?BrowserPolicy.HOME:result.target);}
                catch(RuntimeException failure){state.crash();BrowserActivity current=owner.get();if(current!=null)current.initialRouteFailed(session,failure);
                    else history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.RECOVERY_FAILED,failure));}
            });
        });
    }
    static void observeRoute(GeckoSession session,String location){
        if(session!=primary||routeStore==null)return;
        BrowserState state=state(session);
        if(state.crashed||state.initialPending)return;
        if(location!=null&&!"about:blank".equals(location)){
            String candidate=BrowserPolicy.automaticRecoveryTarget(location);
            if(candidate==null||BrowserPolicy.HOME.equals(candidate)){routeStore.offer(null,state.diagnosticId);return;}
        }
        String settled=state.settledRoute();
        if(settled!=null){
            routeStore.offer(settled,state.diagnosticId);
            if(state.armPositionTimeout())new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
                if(session==primary&&state.expirePosition(settled)){
                    BrowserActivity activity=owner.get();
                    if(activity!=null)activity.readingTimedOut(session);
                }
            },9000);
        }
    }
    static void clearRoute(GeckoSession session){
        if(session==primary&&routeStore!=null)routeStore.offer(null,state(session).diagnosticId);
    }
    static GeckoSession active(Context context){
        return popup!=null&&(popup.isOpen()||state(popup).crashed)?popup:primary(context);
    }
    static GeckoSession popup(){return popup;}
    static GeckoSession newPopup(){
        if(popup!=null)return null;
        if(primary!=null)clearRoute(primary); // Authentication/account flows may use a temporary window.
        popup=new GeckoSession();state(popup);return popup;
    }
    static boolean isPopup(GeckoSession session){return popup!=null&&popup==session;}
    static void checkpoint(GeckoSession session,GeckoSession.SessionState snapshot,DiagnosticHistory history){
        if(!known(session)||state(session).crashed)return;
        // All entries must satisfy the existing navigation policy. Never log their values.
        try{
            int count=snapshot.size(),current=snapshot.getCurrentIndex();
            if(count<1||count>200||current<0||current>=count){checkpoints.remove(session);return;}
            for(int i=0;i<count;i++)if(!BrowserPolicy.restoreEntry(snapshot.get(i).getUri(),i==current)){
                checkpoints.remove(session);return;
            }
            boolean first=!checkpoints.containsKey(session);
            checkpoints.put(session,snapshot);
            if(first)history.note(DiagnosticEvent.Operation.SESSION_CHECKPOINT,state(session).diagnosticId);
        }catch(RuntimeException invalid){checkpoints.remove(session);}
    }
    static GeckoSession.SessionState recoveryCheckpoint(GeckoSession session){return checkpoints.get(session);}
    static boolean stopped(GeckoSession session,DiagnosticHistory history,boolean crash){
        if(!known(session)||state(session).crashed)return false;
        if(crash)state(session).crash();else state(session).kill();
        history.note(crash?DiagnosticEvent.Operation.CONTENT_CRASHED:DiagnosticEvent.Operation.CONTENT_KILLED,state(session).diagnosticId);
        return true;
    }
    static GeckoSession replace(Context context,GeckoSession old){return replace(context,old,false);}
    static GeckoSession replace(Context context,GeckoSession old,boolean keepCheckpoint){
        if(!known(old))throw new IllegalStateException("Unknown session");
        GeckoSession replacement=open(context);
        state(replacement).inheritAutomaticLimit(state(old));
        if(keepCheckpoint&&checkpoints.containsKey(old))checkpoints.put(replacement,checkpoints.get(old));
        if(isPopup(old))popup=replacement;
        else{primary=replacement;needsInitialLoad=false;ReadingBridge.bind(primary,((BrowserApplication)context.getApplicationContext()).diagnostics());}
        clear(old);states.remove(old);checkpoints.remove(old);if(old.isOpen())old.close();
        return replacement;
    }
    static void closePopup(){
        if(popup!=null){
            GeckoSession old=popup;popup=null;clear(old);states.remove(old);checkpoints.remove(old);if(old.isOpen())old.close();
        }
    }
    private static void clear(GeckoSession session){
        if(session==null)return;
        session.setNavigationDelegate(null);session.setProgressDelegate(null);session.setContentDelegate(null);
        session.setPromptDelegate(null);session.setPermissionDelegate(null);ReadingBridge.unbind(session);
    }
    private BrowserSessions(){}
}
