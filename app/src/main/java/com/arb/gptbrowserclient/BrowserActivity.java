package com.arb.gptbrowserclient;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;
import java.util.List;

public final class BrowserActivity extends Activity {
    private GeckoView view;
    private GeckoSession active;
    private TextView hostname,status,errorMessage;
    private View errorNotice;
    private ProgressBar progress;
    private Button back,forward,stop,popup;
    private DiagnosticHistory history;
    private BrowserFiles files;
    private DiagnosticScreen diagnosticScreen;
    private BrowserPrompts browserPrompts;
    private final java.util.Set<GeckoSession> reportedLoadErrors = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_browser);
        view=findViewById(R.id.gecko);
        hostname=findViewById(R.id.hostname);status=findViewById(R.id.status);
        progress=findViewById(R.id.progress);back=findViewById(R.id.back);
        forward=findViewById(R.id.forward);stop=findViewById(R.id.stop);
        popup=findViewById(R.id.close_popup);
        history=((BrowserApplication)getApplication()).diagnostics();
        errorNotice=findViewById(R.id.error_notice);
        errorMessage=findViewById(R.id.error_message);
        history.note(DiagnosticEvent.Operation.APP_OPEN);
        diagnosticScreen=new DiagnosticScreen(this,history,this::report);
        files=new BrowserFiles(this,this::report,()->{history.note(DiagnosticEvent.Operation.FILE_OPERATION_COMPLETED);status.setText(R.string.file_saved);});
        browserPrompts=new BrowserPrompts(this,files);
        back.setOnClickListener(v->{if(active!=null)active.goBack();});
        forward.setOnClickListener(v->{if(active!=null)active.goForward();});
        findViewById(R.id.home).setOnClickListener(v->recoverOrNavigate(true));
        findViewById(R.id.reload).setOnClickListener(v->recoverOrNavigate(false));
        stop.setOnClickListener(v->{if(active!=null)active.stop();});
        popup.setOnClickListener(v->closePopup());
        findViewById(R.id.diagnostics).setOnClickListener(v->showReport());
        findViewById(R.id.copy_error).setOnClickListener(v->diagnosticScreen.copyLatest());
        findViewById(R.id.dismiss_error).setOnClickListener(v->errorNotice.setVisibility(View.GONE));
        try {
            // Rebind the primary session too when restoring an active temporary window.
            GeckoSession primary=BrowserSessions.primary(this);
            GeckoSession selected=BrowserSessions.active(this);
            if(selected!=primary)bind(primary);
            attach(selected);
        }
        catch(RuntimeException ex) { report(DiagnosticEvent.Kind.INIT_FAILED); }
    }
    private void attach(GeckoSession session) {
        if(active!=null) view.releaseSession();
        active=session;
        back.setEnabled(false);forward.setEnabled(false);
        bind(session);
        view.setSession(session);
        popup.setVisibility(BrowserSessions.isPopup(session)?View.VISIBLE:View.GONE);
        if(BrowserSessions.consumeInitialLoad(session))session.loadUri(BrowserPolicy.HOME);
    }
    private void bind(GeckoSession session) {
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request){
                history.note(DiagnosticEvent.Operation.NAVIGATION_REQUEST);
                BrowserPolicy.Decision decision=BrowserPolicy.decide(request.uri);
                if(decision==BrowserPolicy.Decision.ALLOW)return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                if(decision==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.fromValue(AllowOrDeny.DENY);}
                return browserPrompts.confirmExternal(request.uri,()->report(DiagnosticEvent.Kind.EXTERNAL_OPEN_FAILED));

            }
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){
                history.note(DiagnosticEvent.Operation.LOCATION_COMMITTED);
                if(s==active){String host=BrowserPolicy.host(url);hostname.setText(host.isEmpty()?getString(R.string.host_unknown):host);}
            }
            @Override public GeckoResult<String> onLoadError(GeckoSession s,String uri,org.mozilla.geckoview.WebRequestError error){
                reportedLoadErrors.add(s);
                report(new DiagnosticEvent(DiagnosticEvent.Kind.PAGE_FAILED,error.code,error.category));
                if(s==active)status.setText(R.string.failed);
                return null; // Preserve Gecko's standard security/error page.
            }
            @Override public void onCanGoBack(GeckoSession s,boolean can){if(s==active)back.setEnabled(can);}
            @Override public void onCanGoForward(GeckoSession s,boolean can){if(s==active)forward.setEnabled(can);}
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri){
                history.note(DiagnosticEvent.Operation.POPUP_REQUESTED);
                BrowserPolicy.Decision decision=BrowserPolicy.decide(uri);
                if(decision==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.fromValue(null);}
                if(decision==BrowserPolicy.Decision.CONFIRM)
                    return browserPrompts.confirmExternal(uri,()->report(DiagnosticEvent.Kind.EXTERNAL_OPEN_FAILED)).map(ignored->(GeckoSession)null);
                GeckoSession child=BrowserSessions.newPopup();
                if(child==null){report(DiagnosticEvent.Kind.POPUP_LIMIT);return GeckoResult.fromValue(null);}
                bind(child);
                view.post(()->{if(!isFinishing()&&!isDestroyed()&&BrowserSessions.isPopup(child))attach(child);});
                return GeckoResult.fromValue(child);
            }
        });
        session.setProgressDelegate(new GeckoSession.ProgressDelegate(){
            @Override public void onPageStart(GeckoSession s,String url){
                reportedLoadErrors.remove(s);
                history.note(DiagnosticEvent.Operation.PAGE_STARTED);
                if(s==active){status.setText(R.string.loading);progress.setVisibility(View.VISIBLE);progress.setProgress(0);stop.setEnabled(true);}
            }
            @Override public void onProgressChange(GeckoSession s,int value){if(s==active)progress.setProgress(value);}
            @Override public void onPageStop(GeckoSession s,boolean success){
                if(s==active){progress.setVisibility(View.GONE);stop.setEnabled(false);status.setText(success?R.string.ready:R.string.failed);}
                history.note(success?DiagnosticEvent.Operation.PAGE_SUCCEEDED:DiagnosticEvent.Operation.PAGE_FAILED);
                boolean detailed=reportedLoadErrors.remove(s);
                if(!success&&!detailed)report(DiagnosticEvent.Kind.PAGE_FAILED);
            }
        });
        session.setPromptDelegate(browserPrompts);
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate(){
            @Override public void onAndroidPermissionsRequest(GeckoSession s,String[] permissions,Callback callback){
                history.note(DiagnosticEvent.Operation.PERMISSION_REQUESTED);callback.reject();report(DiagnosticEvent.Kind.PERMISSION_DENIED);
            }
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s,ContentPermission permission){
                // Allow only browser capabilities needed for ordinary service media/storage;
                // sensitive site permissions, camera/mic and local network remain denied.
                if(permission.permission==PERMISSION_AUTOPLAY_INAUDIBLE||permission.permission==PERMISSION_PERSISTENT_STORAGE)
                    return GeckoResult.fromValue(BrowserPolicy.isServiceHost(permission.uri)?ContentPermission.VALUE_ALLOW:ContentPermission.VALUE_DENY);
                history.note(DiagnosticEvent.Operation.PERMISSION_REQUESTED);
                report(DiagnosticEvent.Kind.PERMISSION_DENIED);
                return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
            }
            @Override public void onMediaPermissionRequest(GeckoSession s,String uri,MediaSource[] video,MediaSource[] audio,MediaCallback callback){
                callback.reject();report(DiagnosticEvent.Kind.PERMISSION_DENIED);
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate(){
            @Override public void onExternalResponse(GeckoSession s,org.mozilla.geckoview.WebResponse response){
                history.note(DiagnosticEvent.Operation.FILE_OPERATION_STARTED);
                files.save(response);
            }
            @Override public void onCloseRequest(GeckoSession s){if(BrowserSessions.isPopup(s))closePopup();}
            @Override public void onCrash(GeckoSession s){report(DiagnosticEvent.Kind.PROCESS_FAILED);}
            @Override public void onKill(GeckoSession s){report(DiagnosticEvent.Kind.PROCESS_FAILED);}
        });
    }
    private void recoverOrNavigate(boolean home){
        try{
            if(active==null||!active.isOpen()){
                if(active!=null&&BrowserSessions.isPopup(active))closePopup();
                else attach(BrowserSessions.primary(this));
                return; // Recovery opens the homepage, never automatically replays a request.
            }
            if(home)active.loadUri(BrowserPolicy.HOME);else active.reload();
        }catch(RuntimeException ex){report(DiagnosticEvent.Kind.INIT_FAILED);}
    }
    private void closePopup() {
        if(active!=null&&BrowserSessions.isPopup(active)){
            history.note(DiagnosticEvent.Operation.POPUP_CLOSED);
            view.releaseSession();active=null;BrowserSessions.closePopup();attach(BrowserSessions.primary(this));
        }
    }
    private void report(DiagnosticEvent.Kind kind){report(new DiagnosticEvent(kind));}
    private void report(DiagnosticEvent event){
        boolean stored=history.record(event);
        errorMessage.setText(stored?getString(R.string.error_summary,event.kind.title,event.kind.recovery):
            getString(R.string.error_summary_unsaved,event.kind.title,event.kind.recovery,getString(R.string.history_unavailable)));
        errorNotice.setVisibility(View.VISIBLE);
    }
    private void showReport(){diagnosticScreen.show();}
    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(diagnosticScreen!=null&&diagnosticScreen.result(requestCode,resultCode,data))return;
        if(files!=null)files.result(requestCode,resultCode,data);
    }
    @Override protected void onDestroy(){
        if(history!=null)history.note(DiagnosticEvent.Operation.APP_DESTROYED);
        if(browserPrompts!=null)browserPrompts.close();
        if(diagnosticScreen!=null)diagnosticScreen.close();
        if(files!=null)files.close();
        BrowserSessions.clearDelegates();
        if(active!=null){view.releaseSession();active=null;}
        super.onDestroy();
    }
}
