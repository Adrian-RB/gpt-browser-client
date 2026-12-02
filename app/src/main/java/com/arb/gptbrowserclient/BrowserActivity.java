package com.arb.gptbrowserclient;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;
import java.util.List;

public final class BrowserActivity extends Activity {
    private GeckoView view;private GeckoSession active;
    private TextView hostname,status,errorMessage;private View errorNotice;private ProgressBar progress;
    private Button back,forward,stop,popup;private DiagnosticHistory history;private BrowserFiles files;
    private DiagnosticScreen diagnosticScreen;private BrowserPrompts browserPrompts;
    private String displayedReport;private boolean detached;
    private final java.util.Set<GeckoSession> reportedLoadErrors=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    @Override public void onCreate(Bundle state){
        super.onCreate(state);setContentView(R.layout.activity_browser);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            View root=findViewById(R.id.browser_root);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
            });
            root.requestApplyInsets();
        }
        view=findViewById(R.id.gecko);hostname=findViewById(R.id.hostname);status=findViewById(R.id.status);
        progress=findViewById(R.id.progress);back=findViewById(R.id.back);forward=findViewById(R.id.forward);
        stop=findViewById(R.id.stop);popup=findViewById(R.id.close_popup);
        errorNotice=findViewById(R.id.error_notice);errorMessage=findViewById(R.id.error_message);
        history=((BrowserApplication)getApplication()).diagnostics();history.note(DiagnosticEvent.Operation.APP_OPEN);
        diagnosticScreen=new DiagnosticScreen(this,history,this::report);
        files=new BrowserFiles(this,history,this::report,this::presentReport,()->status.setText(R.string.file_saved));
        browserPrompts=new BrowserPrompts(this,files,this::report);
        back.setOnClickListener(v->navigate(()->active.goBack()));
        forward.setOnClickListener(v->navigate(()->active.goForward()));
        findViewById(R.id.home).setOnClickListener(v->recoverOrNavigate(true));
        findViewById(R.id.reload).setOnClickListener(v->recoverOrNavigate(false));
        stop.setOnClickListener(v->navigate(()->active.stop()));
        popup.setOnClickListener(v->closePopup());
        findViewById(R.id.diagnostics).setOnClickListener(v->diagnosticScreen.show());
        findViewById(R.id.copy_error).setOnClickListener(v->diagnosticScreen.copyOccurrence(displayedReport));
        findViewById(R.id.error_details).setOnClickListener(v->diagnosticScreen.preview(displayedReport));
        findViewById(R.id.dismiss_error).setOnClickListener(v->errorNotice.setVisibility(View.GONE));
        try{
            BrowserSessions.claim(this);
            GeckoSession primary=BrowserSessions.primary(this),selected=BrowserSessions.active(this);
            if(selected!=primary)bind(primary);
            attach(selected);
        }catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.INIT_FAILED,failure));}
    }
    private boolean live(){return !detached&&!isDestroyed()&&BrowserSessions.owns(this);}
    private void navigate(Runnable action){
        if(active==null||!active.isOpen()||BrowserSessions.state(active).crashed)return;
        try{action.run();}catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.PAGE_FAILED,failure));}
    }
    private void attach(GeckoSession session){
        if(!live())return;
        if(active!=null){view.releaseSession();active=null;}
        bind(session);view.setSession(session);active=session;render(session);
        if(BrowserSessions.consumeInitialLoad(session))session.loadUri(BrowserPolicy.HOME);
    }
    private void render(GeckoSession s){
        if(s!=active||!live())return;
        BrowserState b=BrowserSessions.state(s);
        String host=b.hostname.isEmpty()?getString(R.string.host_unknown):b.hostname;
        hostname.setText(getString(R.string.host_security,host,getString(b.security==1?R.string.transport_secure:b.security==2?R.string.transport_not_secure:R.string.transport_unknown)));
        back.setEnabled(b.back&&!b.crashed);forward.setEnabled(b.forward&&!b.crashed);
        stop.setEnabled(b.loading&&!b.crashed);progress.setVisibility(b.loading?View.VISIBLE:View.GONE);progress.setProgress(b.progress);
        popup.setVisibility(BrowserSessions.isPopup(s)?View.VISIBLE:View.GONE);
        status.setText(b.crashed?R.string.process_stopped:b.loading?R.string.loading:b.failed?R.string.failed:R.string.ready);
    }
    private void bind(GeckoSession session){
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request){
                if(!live())return GeckoResult.deny();
                history.note(DiagnosticEvent.Operation.NAVIGATION_REQUEST);
                BrowserPolicy.Decision d=BrowserPolicy.decide(request.uri);
                if(d==BrowserPolicy.Decision.ALLOW)return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                if(d==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.deny();}
                return browserPrompts.confirmExternal(request.uri,()->report(DiagnosticEvent.Kind.EXTERNAL_OPEN_FAILED));
            }
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){
                if(!live())return;history.note(DiagnosticEvent.Operation.LOCATION_COMMITTED);
                BrowserSessions.state(s).hostname=BrowserPolicy.host(url);render(s);
            }
            @Override public GeckoResult<String> onLoadError(GeckoSession s,String uri,org.mozilla.geckoview.WebRequestError error){
                if(live()){reportedLoadErrors.add(s);BrowserSessions.state(s).stop(false);
                    report(DiagnosticEvent.engineFailure(DiagnosticEvent.Kind.PAGE_FAILED,error.code,error.category,error));render(s);}
                return null; // Halt failed navigation; the native error banner provides recovery. No certificate exception.
            }
            @Override public void onCanGoBack(GeckoSession s,boolean can){if(live()){BrowserSessions.state(s).back=can;render(s);}}
            @Override public void onCanGoForward(GeckoSession s,boolean can){if(live()){BrowserSessions.state(s).forward=can;render(s);}}
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri){
                if(!live())return GeckoResult.fromValue(null);history.note(DiagnosticEvent.Operation.POPUP_REQUESTED);
                BrowserPolicy.Decision d=BrowserPolicy.decide(uri);
                if(d==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.fromValue(null);}
                if(d==BrowserPolicy.Decision.CONFIRM)return browserPrompts.confirmExternal(uri,()->report(DiagnosticEvent.Kind.EXTERNAL_OPEN_FAILED)).map(ignored->(GeckoSession)null);
                GeckoSession child=BrowserSessions.newPopup();
                if(child==null){report(DiagnosticEvent.Kind.POPUP_LIMIT);return GeckoResult.fromValue(null);}
                bind(child);view.post(()->{
                    if(live()&&BrowserSessions.isPopup(child))try{attach(child);}
                    catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.INIT_FAILED,failure));closePopup();}
                });
                return GeckoResult.fromValue(child);
            }
        });
        session.setProgressDelegate(new GeckoSession.ProgressDelegate(){
            @Override public void onPageStart(GeckoSession s,String url){
                if(!live())return;reportedLoadErrors.remove(s);history.note(DiagnosticEvent.Operation.PAGE_STARTED);
                BrowserSessions.state(s).start();render(s);
            }
            @Override public void onProgressChange(GeckoSession s,int value){if(live()){BrowserSessions.state(s).progress=Math.max(0,Math.min(100,value));render(s);}}
            @Override public void onPageStop(GeckoSession s,boolean success){
                if(!live())return;BrowserSessions.state(s).stop(success);render(s);
                history.note(success?DiagnosticEvent.Operation.PAGE_SUCCEEDED:DiagnosticEvent.Operation.PAGE_FAILED);
                if(!success&&!reportedLoadErrors.remove(s))report(DiagnosticEvent.Kind.PAGE_FAILED);
                else reportedLoadErrors.remove(s);
            }
            @Override public void onSecurityChange(GeckoSession s,SecurityInformation info){
                if(live()){BrowserSessions.state(s).security=info.isSecure?1:2;render(s);}
            }
        });
        session.setPromptDelegate(browserPrompts);
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate(){
            @Override public void onAndroidPermissionsRequest(GeckoSession s,String[] permissions,Callback callback){callback.reject();denied();}
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s,ContentPermission permission){
                boolean allowed=(permission.permission==PERMISSION_AUTOPLAY_INAUDIBLE||permission.permission==PERMISSION_PERSISTENT_STORAGE)
                    &&BrowserPolicy.isServiceHost(permission.uri)&&(permission.thirdPartyOrigin==null||permission.thirdPartyOrigin.isEmpty()||BrowserPolicy.isServiceHost(permission.thirdPartyOrigin));
                if(!allowed)denied();
                return GeckoResult.fromValue(allowed?ContentPermission.VALUE_ALLOW:ContentPermission.VALUE_DENY);
            }
            @Override public void onMediaPermissionRequest(GeckoSession s,String uri,MediaSource[] video,MediaSource[] audio,MediaCallback callback){callback.reject();denied();}
            private void denied(){history.note(DiagnosticEvent.Operation.PERMISSION_REQUESTED);report(DiagnosticEvent.Kind.PERMISSION_DENIED);}
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate(){
            @Override public void onExternalResponse(GeckoSession s,org.mozilla.geckoview.WebResponse response){files.save(response);}
            @Override public void onCloseRequest(GeckoSession s){if(live()&&BrowserSessions.isPopup(s))closePopup();}
            @Override public void onCrash(GeckoSession s){stopped(s);}
            @Override public void onKill(GeckoSession s){stopped(s);}
            private void stopped(GeckoSession s){
                if(live()){BrowserSessions.state(s).crash();render(s);report(DiagnosticEvent.Kind.PROCESS_FAILED);}
            }
        });
    }
    private void recoverOrNavigate(boolean home){
        try{
            if(active==null||!active.isOpen()||BrowserSessions.state(active).crashed){
                if(BrowserSessions.isPopup(active))closePopup();
                else attach(BrowserSessions.primary(this));
                return;
            }
            if(home)active.loadUri(BrowserPolicy.HOME);else active.reload();
        }catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.INIT_FAILED,failure));}
    }
    private void closePopup(){
        try{
            GeckoSession previous=active;
            boolean attached=BrowserSessions.isPopup(previous);
            if(attached){view.releaseSession();active=null;}
            BrowserSessions.closePopup();history.note(DiagnosticEvent.Operation.POPUP_CLOSED);
            if(attached||active==null)attach(BrowserSessions.primary(this));else render(active);
        }catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.INIT_FAILED,failure));}
    }
    private void report(DiagnosticEvent.Kind kind){report(new DiagnosticEvent(kind));}
    private void report(DiagnosticEvent event){
        try{
            DiagnosticReport occurrence=history.capture(event);boolean saved=history.record(occurrence);
            if(!live())return;
            presentReport(occurrence,saved);
        }catch(RuntimeException failure){
            if(!live())return;
            displayedReport=getString(R.string.reporter_fallback)+"\nCode: "+event.kind.code;
            errorMessage.setText(displayedReport);
        }
        errorNotice.setVisibility(View.VISIBLE);
    }
    private void presentReport(DiagnosticReport occurrence,boolean saved){
        if(!live())return;
        displayedReport=occurrence.text();DiagnosticEvent event=occurrence.event;
        String description=getString(R.string.error_summary,event.kind.code,event.kind.title,event.kind.actual,event.kind.recovery);
        errorMessage.setText(saved?description:description+"\n"+getString(R.string.history_unavailable));
        errorNotice.setVisibility(View.VISIBLE);
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(diagnosticScreen!=null&&diagnosticScreen.result(request,result,data))return;
        if(files!=null)files.result(request,result,data);
    }
    void detachForReplacement(){
        if(detached)return;detached=true;
        if(browserPrompts!=null)browserPrompts.close();
        if(diagnosticScreen!=null)diagnosticScreen.close();
        if(files!=null)files.close();
        if(active!=null){try{view.releaseSession();}catch(RuntimeException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.PROCESS_FAILED,failure));}active=null;}
        BrowserSessions.release(this);
    }
    @Override protected void onDestroy(){
        if(history!=null)history.note(DiagnosticEvent.Operation.APP_DESTROYED);
        detachForReplacement();super.onDestroy();
    }
}
