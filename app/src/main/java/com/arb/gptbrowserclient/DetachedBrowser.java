package com.arb.gptbrowserclient;

import org.mozilla.geckoview.*;
import java.util.List;

/** Keep the same top-level navigation boundary and observed state during Activity replacement. */
final class DetachedBrowser {
    static void bind(GeckoSession session,BrowserState state,DiagnosticHistory history,Runnable close){
        session.setPromptDelegate(null);
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request){
                if(BrowserPolicy.allowedWhileDetached(request.uri))return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                history.record(DiagnosticEvent.Kind.DETACHED_NAVIGATION);return GeckoResult.deny();
            }
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> permissions,Boolean gesture){
                state.hostname=BrowserPolicy.host(url);
            }
            @Override public void onCanGoBack(GeckoSession s,boolean can){state.back=can;}
            @Override public void onCanGoForward(GeckoSession s,boolean can){state.forward=can;}
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri){
                history.record(DiagnosticEvent.Kind.PROMPT_FAILED);return GeckoResult.fromValue(null);
            }
            @Override public GeckoResult<String> onLoadError(GeckoSession s,String uri,WebRequestError error){
                state.stop(false);
                history.record(DiagnosticEvent.engineFailure(DiagnosticEvent.Kind.PAGE_FAILED,error.code,error.category,error));
                return null;
            }
        });
        session.setProgressDelegate(new GeckoSession.ProgressDelegate(){
            @Override public void onPageStart(GeckoSession s,String url){state.start();}
            @Override public void onProgressChange(GeckoSession s,int value){state.progress=Math.max(0,Math.min(100,value));}
            @Override public void onPageStop(GeckoSession s,boolean success){
                boolean alreadyFailed=state.failed;state.stop(success);
                if(!success&&!alreadyFailed)history.record(DiagnosticEvent.Kind.PAGE_FAILED);
            }
            @Override public void onSecurityChange(GeckoSession s,SecurityInformation info){state.security=info.isSecure?1:2;}
        });
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate(){
            @Override public void onAndroidPermissionsRequest(GeckoSession s,String[] requested,Callback callback){callback.reject();history.record(DiagnosticEvent.Kind.PERMISSION_DENIED);}
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s,ContentPermission permission){
                boolean allowed=(permission.permission==PERMISSION_AUTOPLAY_INAUDIBLE||permission.permission==PERMISSION_PERSISTENT_STORAGE)
                    &&BrowserPolicy.isServiceHost(permission.uri)&&(permission.thirdPartyOrigin==null||permission.thirdPartyOrigin.isEmpty()||BrowserPolicy.isServiceHost(permission.thirdPartyOrigin));
                if(!allowed)history.record(DiagnosticEvent.Kind.PERMISSION_DENIED);
                return GeckoResult.fromValue(allowed?ContentPermission.VALUE_ALLOW:ContentPermission.VALUE_DENY);
            }
            @Override public void onMediaPermissionRequest(GeckoSession s,String uri,MediaSource[] video,MediaSource[] audio,MediaCallback callback){callback.reject();history.record(DiagnosticEvent.Kind.PERMISSION_DENIED);}
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate(){
            @Override public void onExternalResponse(GeckoSession s,WebResponse response){
                try{if(response.body!=null)response.body.close();history.record(DiagnosticEvent.Kind.FILE_INTERRUPTED);}
                catch(java.io.IOException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.FILE_INTERRUPTED,failure));}
            }
            @Override public void onCloseRequest(GeckoSession s){close.run();}
            @Override public void onCrash(GeckoSession s){state.crash();history.record(DiagnosticEvent.Kind.PROCESS_FAILED);}
            @Override public void onKill(GeckoSession s){state.crash();history.record(DiagnosticEvent.Kind.PROCESS_FAILED);}
        });
    }
}
