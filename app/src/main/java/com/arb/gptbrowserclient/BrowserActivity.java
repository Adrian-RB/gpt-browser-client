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
    private TextView hostname,status;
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
        diagnosticScreen=new DiagnosticScreen(this,history,this::report);
        files=new BrowserFiles(this,this::report,()->status.setText("File saved"));
        browserPrompts=new BrowserPrompts(this,files);
        back.setOnClickListener(v->{if(active!=null)active.goBack();});
        forward.setOnClickListener(v->{if(active!=null)active.goForward();});
        findViewById(R.id.home).setOnClickListener(v->recoverOrNavigate(true));
        findViewById(R.id.reload).setOnClickListener(v->recoverOrNavigate(false));
        stop.setOnClickListener(v->{if(active!=null)active.stop();});
        popup.setOnClickListener(v->closePopup());
        findViewById(R.id.diagnostics).setOnClickListener(v->showReport());
        try { attach(BrowserSessions.active(this)); }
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
                BrowserPolicy.Decision decision=BrowserPolicy.decide(request.uri);
                if(decision==BrowserPolicy.Decision.ALLOW)return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                if(decision==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.fromValue(AllowOrDeny.DENY);}
                return browserPrompts.confirmNavigation(BrowserPolicy.host(request.uri));

            }
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){
                if(s==active){String host=BrowserPolicy.host(url);hostname.setText(host.isEmpty()?getString(R.string.host_unknown):host);}
            }
            @Override public GeckoResult<String> onLoadError(GeckoSession s,String uri,org.mozilla.geckoview.WebRequestError error){
                reportedLoadErrors.add(s);
                boolean stored=history.record(new DiagnosticEvent(DiagnosticEvent.Kind.PAGE_FAILED,error.code,error.category));
                if(s==active)status.setText(stored?getString(R.string.failed):getString(R.string.failed)+" Diagnostic history unavailable; copy the in-memory report.");
                return null; // Preserve Gecko's standard security/error page.
            }
            @Override public void onCanGoBack(GeckoSession s,boolean can){if(s==active)back.setEnabled(can);}
            @Override public void onCanGoForward(GeckoSession s,boolean can){if(s==active)forward.setEnabled(can);}
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri){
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
                if(s==active){status.setText(R.string.loading);progress.setVisibility(View.VISIBLE);progress.setProgress(0);stop.setEnabled(true);}
            }
            @Override public void onProgressChange(GeckoSession s,int value){if(s==active)progress.setProgress(value);}
            @Override public void onPageStop(GeckoSession s,boolean success){
                if(s==active){progress.setVisibility(View.GONE);stop.setEnabled(false);status.setText(success?R.string.ready:R.string.failed);}
                boolean detailed=reportedLoadErrors.remove(s);
                if(!success&&!detailed)report(DiagnosticEvent.Kind.PAGE_FAILED);
            }
        });
        session.setPromptDelegate(browserPrompts);
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate(){
            @Override public void onAndroidPermissionsRequest(GeckoSession s,String[] permissions,Callback callback){
                callback.reject();report(DiagnosticEvent.Kind.PERMISSION_DENIED);
            }
            @Override public void onMediaPermissionRequest(GeckoSession s,String uri,MediaSource[] video,MediaSource[] audio,MediaCallback callback){
                callback.reject();report(DiagnosticEvent.Kind.PERMISSION_DENIED);
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate(){
            @Override public void onExternalResponse(GeckoSession s,org.mozilla.geckoview.WebResponse response){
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
            view.releaseSession();active=null;BrowserSessions.closePopup();attach(BrowserSessions.primary(this));
        }
    }
    private void report(DiagnosticEvent.Kind kind){boolean stored=history.record(kind);status.setText(kind.title+" — "+kind.recovery+(stored?"":" Diagnostic history could not be saved; open Diagnostics to copy the in-memory report."));}
    private void showReport(){diagnosticScreen.show();}
    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(diagnosticScreen!=null&&diagnosticScreen.result(requestCode,resultCode,data))return;
        if(files!=null)files.result(requestCode,resultCode,data);
    }
    @Override protected void onDestroy(){
        if(browserPrompts!=null)browserPrompts.close();
        if(diagnosticScreen!=null)diagnosticScreen.close();
        if(files!=null)files.close();
        BrowserSessions.clearDelegates();
        if(active!=null){view.releaseSession();active=null;}
        super.onDestroy();
    }
}
