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
    private android.widget.EditText address;private Button go;
    private TextView hostname,status,errorMessage;private View errorNotice,recoveryPanel;private ProgressBar progress;
    private Button back,forward,stop,popup,reload;private DiagnosticHistory history;private BrowserFiles files;
    private DiagnosticScreen diagnosticScreen;private BrowserPrompts browserPrompts;
    private String displayedReport;private boolean detached,foreground,recoveryInProgress;
    private Runnable paintWatch;
    private android.app.AlertDialog recoveryDialog;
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
        view=findViewById(R.id.gecko);view.setSaveEnabled(false);view.setSaveFromParentEnabled(false);
        hostname=findViewById(R.id.hostname);status=findViewById(R.id.status);
        address=findViewById(R.id.address);go=findViewById(R.id.go_address);
        findViewById(R.id.address_bar).setVisibility(BuildConfig.DEBUG?View.VISIBLE:View.GONE);
        TextView build=findViewById(R.id.build_identity);
        build.setVisibility(BuildConfig.DEBUG?View.VISIBLE:View.GONE);
        String revision=BuildConfig.SOURCE_REVISION;
        build.setText(getString(R.string.test_build,revision.substring(0,Math.min(12,revision.length()))));
        address.setSaveEnabled(false);address.setSaveFromParentEnabled(false);
        address.setOnFocusChangeListener((v,focused)->{
            if(focused){address.setError(null);}
            else if(active!=null&&live())updateAddress(BrowserSessions.state(active));
        });
        address.setOnEditorActionListener((v,action,event)->{
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_GO){navigateAddress();return true;}
            return false;
        });
        go.setOnClickListener(v->navigateAddress());
        progress=findViewById(R.id.progress);back=findViewById(R.id.back);forward=findViewById(R.id.forward);
        stop=findViewById(R.id.stop);popup=findViewById(R.id.close_popup);reload=findViewById(R.id.reload);
        errorNotice=findViewById(R.id.error_notice);errorMessage=findViewById(R.id.error_message);recoveryPanel=findViewById(R.id.recovery_panel);
        if(BuildConfig.DEBUG)((TextView)recoveryPanel).setText(R.string.recovery_panel_test);
        history=((BrowserApplication)getApplication()).diagnostics();history.note(DiagnosticEvent.Operation.APP_OPEN);
        if(state!=null)history.note(DiagnosticEvent.Operation.APP_RECREATED);
        diagnosticScreen=new DiagnosticScreen(this,history,this::report);
        files=new BrowserFiles(this,history,this::report,this::presentReport,()->status.setText(R.string.file_saved));
        browserPrompts=new BrowserPrompts(this,files,this::report);
        back.setOnClickListener(v->navigate(()->active.goBack()));
        forward.setOnClickListener(v->navigate(()->active.goForward()));
        findViewById(R.id.home).setOnClickListener(v->recoverOrNavigate(true));
        reload.setOnClickListener(v->recoverOrNavigate(false));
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
            GeckoSession child=BrowserSessions.popup();if(child!=null&&child!=selected)bind(child);
            attach(selected);
            if(child!=null&&child!=selected)awaitPopup(child,0);
        }catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.INIT_FAILED,failure));}
    }
    private boolean live(){return !detached&&!isDestroyed()&&BrowserSessions.owns(this);}
    private boolean live(GeckoSession session){return live()&&BrowserSessions.known(session)&&!BrowserSessions.state(session).crashed;}
    private void note(DiagnosticEvent.Operation operation,GeckoSession session){history.note(operation,BrowserSessions.known(session)?BrowserSessions.state(session).diagnosticId:null);}
    private void updateAddress(BrowserState b){
        if(!BuildConfig.DEBUG||address.hasFocus())return;
        if(!b.address.contentEquals(address.getText()))address.setText(b.address);
    }
    private void navigateAddress(){
        if(!BuildConfig.DEBUG||!live()||recoveryInProgress||recoveryDialog!=null||files.busy()||browserPrompts.busy())return;
        String target=BrowserPolicy.addressInput(address.getText().toString());
        if(target==null){address.requestFocus();address.setError(getString(R.string.invalid_address));return;}
        GeckoSession selected=active;
        if(selected==null)return;
        BrowserState b=BrowserSessions.state(selected);
        if(b.recovering&&!b.needsRecovery(selected.isOpen()))return;
        try{
            // Explicit new GET only; never restore opaque history or replay a request here.
            BrowserSessions.clearRoute(selected);
            if(b.needsRecovery(selected.isOpen())){
                cancelPaintWatch();releaseView();reportedLoadErrors.remove(selected);
                selected=BrowserSessions.replace(this,selected);
                attach(selected);
            }
            address.setError(null);
            android.view.inputmethod.InputMethodManager keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(address.getWindowToken(),0);
            address.clearFocus();view.requestFocus();
            updateAddress(BrowserSessions.state(selected));
            note(DiagnosticEvent.Operation.ADDRESS_NAVIGATION,selected);
            selected.loadUri(target);
        }catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.PAGE_FAILED,failure));}
    }
    private void navigate(Runnable action){
        if(active==null||BrowserSessions.state(active).recovering||BrowserSessions.state(active).needsRecovery(active.isOpen()))return;
        try{action.run();}catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.PAGE_FAILED,failure));}
    }
    private void releaseView(){
        GeckoSession attached=view.getSession();
        if(attached!=null){
            view.releaseSession();note(DiagnosticEvent.Operation.SESSION_DETACHED,attached);
            if(attached.isOpen()){attached.setActive(false);attached.setPriorityHint(GeckoSession.PRIORITY_DEFAULT);}
        }
    }
    private void attach(GeckoSession session){
        if(!live()||!BrowserSessions.known(session))return;
        cancelPaintWatch();
        if(view.getSession()!=session)releaseView();
        active=session;bind(session);
        BrowserState b=BrowserSessions.state(session);
        if(!session.isOpen()){
            releaseView();
            if(!b.crashed){b.crash();note(DiagnosticEvent.Operation.SESSION_CLOSED,session);report(DiagnosticEvent.Kind.SESSION_UNAVAILABLE);}
            render(session);return;
        }
        if(b.crashed){releaseView();render(session);return;}
        if(view.getSession()!=session){
            view.setSession(session);note(DiagnosticEvent.Operation.SESSION_ATTACHED,session);
        }
        session.setPriorityHint(foreground?GeckoSession.PRIORITY_HIGH:GeckoSession.PRIORITY_DEFAULT);
        session.setActive(foreground);
        render(session);
        if(BrowserSessions.consumeInitialLoad(session)){BrowserSessions.initialLoad(this,session,history);render(session);}
        watchPaint();
    }
    void refreshReadingStatus(GeckoSession session){render(session);}
    void readingTimedOut(GeckoSession session){note(DiagnosticEvent.Operation.READING_NOT_RESTORED,session);render(session);}
    void routeCheckpointUnavailable(){report(DiagnosticEvent.Kind.DURABLE_ROUTE_UNAVAILABLE);}
    void initialRouteUnavailable(GeckoSession session){render(session);routeCheckpointUnavailable();}
    void initialRouteFailed(GeckoSession session,RuntimeException failure){render(session);report(DiagnosticEvent.failure(DiagnosticEvent.Kind.RECOVERY_FAILED,failure));}
    private void cancelPaintWatch(){if(paintWatch!=null){view.removeCallbacks(paintWatch);paintWatch=null;}}
    private void watchPaint(){
        cancelPaintWatch();
        final GeckoSession observed=active;
        if(!foreground||!live()||observed==null||!observed.isOpen()||!BrowserSessions.state(observed).canWatchPaint())return;
        paintWatch=()->{
            paintWatch=null;
            if(!foreground||!live()||active!=observed||!BrowserSessions.state(observed).canWatchPaint())return;
            BrowserSessions.state(observed).paintTimeout();render(observed);report(DiagnosticEvent.Kind.PAINT_TIMEOUT);
        };
        view.postDelayed(paintWatch,20000);
    }
    private void awaitPopup(GeckoSession child,int attempt){
        if(!live()||!BrowserSessions.isPopup(child)||active==child)return;
        if(child.isOpen()||BrowserSessions.state(child).crashed){
            try{attach(child);}catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.INIT_FAILED,failure));}
        }else if(attempt<40)view.postDelayed(()->awaitPopup(child,attempt+1),50);
        else if(active!=null)render(active);
    }
    private void render(GeckoSession s){
        if(s!=active||!live())return;
        BrowserState b=BrowserSessions.state(s);
        String host=b.hostname.isEmpty()?getString(R.string.host_unknown):b.hostname;
        updateAddress(b);
        hostname.setText(getString(R.string.host_security,host,getString(BrowserPolicy.isHttp(b.address)?R.string.transport_http:b.security==1?R.string.transport_secure:b.security==2?R.string.transport_not_secure:R.string.transport_unknown)));
        boolean recovery=b.needsRecovery(s.isOpen());
        recoveryPanel.setVisibility(recovery?View.VISIBLE:View.GONE);
        view.setImportantForAccessibility(recovery?View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        reload.setEnabled(!b.recovering&&!recoveryInProgress);
        go.setEnabled(!recoveryInProgress&&(!b.recovering||recovery));
        back.setEnabled(b.back&&!recovery&&!b.recovering);forward.setEnabled(b.forward&&!recovery&&!b.recovering);
        stop.setEnabled(b.loading&&!recovery);progress.setVisibility(b.loading&&!recovery?View.VISIBLE:View.GONE);progress.setProgress(b.progress);
        popup.setVisibility(BrowserSessions.popup()!=null?View.VISIBLE:View.GONE);
        reload.setText(recovery?R.string.recover:R.string.reload);
        status.setText(b.crashed||!s.isOpen()?R.string.process_stopped:b.stalled?R.string.paint_stalled:b.failed?R.string.failed:b.recovering?R.string.recovering:b.loading?R.string.loading:!b.painted?R.string.waiting_for_paint:b.automaticRecovery?(b.positionRestored()?R.string.recovery_reading_restored:b.positionPending()?R.string.recovery_reading_pending:R.string.recovery_review):R.string.ready);
    }
    private void bind(GeckoSession session){
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request){
                if(!live(s))return GeckoResult.deny();
                note(DiagnosticEvent.Operation.NAVIGATION_REQUEST,s);
                BrowserPolicy.Decision d=BrowserPolicy.decide(request.uri);
                if(d==BrowserPolicy.Decision.ALLOW)return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                if(d==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.deny();}
                return browserPrompts.confirmExternal(request.uri,()->report(DiagnosticEvent.Kind.EXTERNAL_OPEN_FAILED));
            }
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){
                if(!live(s))return;note(DiagnosticEvent.Operation.LOCATION_COMMITTED,s);
                BrowserSessions.state(s).location(url);BrowserSessions.observeRoute(s,url);render(s);
            }
            @Override public GeckoResult<String> onLoadError(GeckoSession s,String uri,org.mozilla.geckoview.WebRequestError error){
                if(live(s)){reportedLoadErrors.add(s);BrowserSessions.state(s).stop(false);
                    report(DiagnosticEvent.engineFailure(DiagnosticEvent.Kind.PAGE_FAILED,error.code,error.category,error));render(s);}
                return null; // Halt failed navigation; the native error banner provides recovery. No certificate exception.
            }
            @Override public void onCanGoBack(GeckoSession s,boolean can){if(live(s)){BrowserSessions.state(s).back=can;render(s);}}
            @Override public void onCanGoForward(GeckoSession s,boolean can){if(live(s)){BrowserSessions.state(s).forward=can;render(s);}}
            @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s,String uri){
                if(!live(s))return GeckoResult.fromValue(null);note(DiagnosticEvent.Operation.POPUP_REQUESTED,s);
                BrowserPolicy.Decision d=BrowserPolicy.decide(uri);
                if(d==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.fromValue(null);}
                if(d==BrowserPolicy.Decision.CONFIRM)return browserPrompts.confirmExternal(uri,()->report(DiagnosticEvent.Kind.EXTERNAL_OPEN_FAILED)).map(ignored->(GeckoSession)null);
                GeckoSession child=BrowserSessions.newPopup();
                if(child==null){report(DiagnosticEvent.Kind.POPUP_LIMIT);return GeckoResult.fromValue(null);}
                bind(child);view.post(()->awaitPopup(child,0));
                return GeckoResult.fromValue(child);
            }
        });
        session.setProgressDelegate(new GeckoSession.ProgressDelegate(){
            @Override public void onPageStart(GeckoSession s,String url){
                if(!live(s))return;reportedLoadErrors.remove(s);note(DiagnosticEvent.Operation.PAGE_STARTED,s);
                BrowserSessions.state(s).start();BrowserSessions.observeRoute(s,url);render(s);
                if(BrowserSessions.isPopup(s)&&active!=s)view.post(()->awaitPopup(s,0));
                if(s==active)watchPaint();
            }
            @Override public void onProgressChange(GeckoSession s,int value){if(live(s)){BrowserSessions.state(s).progress=Math.max(0,Math.min(100,value));render(s);}}
            @Override public void onPageStop(GeckoSession s,boolean success){
                if(!live(s))return;BrowserSessions.state(s).stop(success);BrowserSessions.state(s).recovering=false;render(s);
                if(success)BrowserSessions.observeRoute(s,null);
                if(s==active&&!success)cancelPaintWatch();
                note(success?DiagnosticEvent.Operation.PAGE_SUCCEEDED:DiagnosticEvent.Operation.PAGE_FAILED,s);
                if(!success&&!reportedLoadErrors.remove(s))report(DiagnosticEvent.Kind.PAGE_FAILED);
                else reportedLoadErrors.remove(s);
            }
            @Override public void onSecurityChange(GeckoSession s,SecurityInformation info){
                if(live(s)){BrowserSessions.state(s).security=info.isSecure?1:2;render(s);}
            }
            @Override public void onSessionStateChange(GeckoSession s,GeckoSession.SessionState snapshot){
                if(live(s))BrowserSessions.checkpoint(s,snapshot,history);
            }
        });
        session.setPromptDelegate(browserPrompts);
        session.setPermissionDelegate(new GeckoSession.PermissionDelegate(){
            @Override public void onAndroidPermissionsRequest(GeckoSession s,String[] permissions,Callback callback){callback.reject();BrowserPermissions.androidDenied(history,permissions);}
            @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s,ContentPermission permission){
                boolean allowed=BrowserPermissions.allowed(permission);
                if(!allowed)BrowserPermissions.contentDenied(history,permission.permission);
                return GeckoResult.fromValue(allowed?ContentPermission.VALUE_ALLOW:ContentPermission.VALUE_DENY);
            }
            @Override public void onMediaPermissionRequest(GeckoSession s,String uri,MediaSource[] video,MediaSource[] audio,MediaCallback callback){
                callback.reject();BrowserPermissions.mediaDenied(history,video!=null&&video.length>0,audio!=null&&audio.length>0);
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate(){
            @Override public void onExternalResponse(GeckoSession s,org.mozilla.geckoview.WebResponse response){
                if(live(s))files.save(response);
                else try{if(response.body!=null)response.body.close();}catch(java.io.IOException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.FILE_INTERRUPTED,failure));}
            }
            @Override public void onCloseRequest(GeckoSession s){if(live(s)&&BrowserSessions.isPopup(s))closePopup();}
            @Override public void onCrash(GeckoSession s){stopped(s,true);}
            @Override public void onKill(GeckoSession s){stopped(s,false);}
            @Override public void onFirstComposite(GeckoSession s){if(live(s)&&BrowserSessions.state(s).firstComposite())note(DiagnosticEvent.Operation.FIRST_COMPOSITE,s);}
            @Override public void onFirstContentfulPaint(GeckoSession s){
                if(live(s)){
                    BrowserSessions.state(s).firstPaint();BrowserSessions.observeRoute(s,null);note(DiagnosticEvent.Operation.FIRST_PAINT,s);
                    if(s==active){cancelPaintWatch();render(s);}
                }
            }
            @Override public void onPaintStatusReset(GeckoSession s){
                if(live(s)){
                    BrowserSessions.state(s).paintReset();note(DiagnosticEvent.Operation.PAINT_RESET,s);
                    if(s==active){render(s);watchPaint();}
                }
            }
            private void stopped(GeckoSession s,boolean crash){
                if(live()&&BrowserSessions.stopped(s,history,crash)){
                    if(s==active){cancelPaintWatch();render(s);}
                    report(crash?DiagnosticEvent.Kind.CONTENT_CRASH:DiagnosticEvent.Kind.CONTENT_KILL);
                    if(s==active)view.post(()->{
                        if(!live()||active!=s||!BrowserSessions.state(s).crashed)return;
                        try{releaseView();}catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.SESSION_UNAVAILABLE,failure));}
                        if(!crash)maybeAutoRecover(s);
                        // OS exit history is best effort and may not yet contain this process.
                        ProcessExitEvidence.recover(getApplicationContext(),history);
                    });
                }
            }
        });
    }
    private void maybeAutoRecover(GeckoSession requested){
        if(!foreground||!live()||active!=requested||BrowserSessions.isPopup(requested)||
            recoveryInProgress||recoveryDialog!=null||files.busy()||browserPrompts.busy())return;
        String target=BrowserSessions.state(requested).claimAutomaticRecovery(android.os.SystemClock.elapsedRealtime());
        if(target!=null)recover(requested,false,target);
    }
    private void recoverOrNavigate(boolean home){
        if(!live()||recoveryInProgress||(active!=null&&BrowserSessions.state(active).recovering&&!BrowserSessions.state(active).needsRecovery(active.isOpen())))return;
        try{
            if(active==null){attach(BrowserSessions.active(this));return;}
            if(BrowserSessions.state(active).needsRecovery(active.isOpen())){
                if(home){recover(active,true);return;}
                if(recoveryDialog!=null)return;
                GeckoSession requested=active;
                recoveryDialog=new android.app.AlertDialog.Builder(this).setTitle(R.string.recover)
                    .setMessage(R.string.recovery_message).setPositiveButton(R.string.continue_action,(d,w)->{
                        if(live()&&active==requested&&BrowserSessions.state(requested).needsRecovery(requested.isOpen()))recover(requested,false);
                    }).setNegativeButton(R.string.cancel,null).create();
                recoveryDialog.setOnDismissListener(d->recoveryDialog=null);recoveryDialog.show();return;
            }
            if(home){BrowserSessions.clearRoute(active);active.loadUri(BrowserPolicy.HOME);}else active.reload();
        }catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.RECOVERY_FAILED,failure));}
    }
    private void recover(GeckoSession requested,boolean home){recover(requested,home,null);}
    private void recover(GeckoSession requested,boolean home,String automaticTarget){
        if(recoveryInProgress||!live()||active!=requested)return;
        recoveryInProgress=true;
        try{
            note(DiagnosticEvent.Operation.RECOVERY_REQUESTED,requested);
            if(home)BrowserSessions.clearRoute(requested);
            GeckoSession.SessionState snapshot=home||automaticTarget!=null?null:BrowserSessions.recoveryCheckpoint(requested);
            ReadingPosition reading=automaticTarget==null?null:BrowserSessions.state(requested).positionFor(automaticTarget);
            cancelPaintWatch();releaseView();reportedLoadErrors.remove(requested);
            GeckoSession replacement=BrowserSessions.replace(this,requested,automaticTarget!=null);
            BrowserState next=BrowserSessions.state(replacement);
            next.recovering=true;next.automaticRecovery=automaticTarget!=null;
            if(automaticTarget!=null)next.armPosition(automaticTarget,reading);
            attach(replacement);
            if(automaticTarget!=null){
                note(DiagnosticEvent.Operation.RECOVERY_AUTOMATIC,replacement);
                // Fresh ordinary navigation only. Never restore forms/history or replay a POST automatically.
                replacement.loadUri(automaticTarget);
            }else if(snapshot!=null){
                note(DiagnosticEvent.Operation.RECOVERY_RESTORE,replacement);
                replacement.restoreState(snapshot);
            }else{
                note(DiagnosticEvent.Operation.RECOVERY_HOME,replacement);
                replacement.loadUri(BrowserPolicy.HOME);
            }
        }catch(RuntimeException failure){
            if(live()){
                GeckoSession selected=BrowserSessions.active(this);active=selected;
                BrowserSessions.state(selected).crash();render(selected);
            }
            report(DiagnosticEvent.failure(DiagnosticEvent.Kind.RECOVERY_FAILED,failure));
        }finally{
            recoveryInProgress=false;
            if(live()&&active!=null)render(active);
        }
    }
    private void closePopup(){
        try{
            GeckoSession previous=active;
            boolean attached=BrowserSessions.isPopup(previous);
            if(attached){cancelPaintWatch();releaseView();active=null;}
            reportedLoadErrors.remove(BrowserSessions.popup());BrowserSessions.closePopup();history.note(DiagnosticEvent.Operation.POPUP_CLOSED);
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
        if(detached)return;detached=true;foreground=false;cancelPaintWatch();
        if(recoveryDialog!=null)recoveryDialog.dismiss();
        if(browserPrompts!=null)browserPrompts.close();
        if(diagnosticScreen!=null)diagnosticScreen.close();
        if(files!=null)files.close();
        if(active!=null){try{releaseView();}catch(RuntimeException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.SESSION_UNAVAILABLE,failure));}active=null;}
        reportedLoadErrors.clear();BrowserSessions.release(this);
    }
    @Override protected void onStart(){super.onStart();if(history!=null)note(DiagnosticEvent.Operation.APP_START,active);}
    @Override protected void onResume(){
        super.onResume();if(history==null||!live())return;
        foreground=true;note(DiagnosticEvent.Operation.APP_RESUME,active);
        try{
            GeckoSession selected=BrowserSessions.active(this);
            if(active!=selected||view.getSession()!=selected||!selected.isOpen()||BrowserSessions.state(selected).crashed)attach(selected);
            else{selected.setPriorityHint(GeckoSession.PRIORITY_HIGH);selected.setActive(true);render(selected);watchPaint();}
            maybeAutoRecover(selected);
            ProcessExitEvidence.recover(getApplicationContext(),history);
            GeckoSession child=BrowserSessions.popup();if(child!=null&&child!=active)awaitPopup(child,0);
        }catch(RuntimeException failure){report(DiagnosticEvent.failure(DiagnosticEvent.Kind.SESSION_UNAVAILABLE,failure));}
    }
    @Override protected void onPause(){
        foreground=false;cancelPaintWatch();if(history!=null)note(DiagnosticEvent.Operation.APP_PAUSE,active);
        if(live()&&active!=null&&active.isOpen())try{active.flushSessionState();}
        catch(RuntimeException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.SESSION_UNAVAILABLE,failure));}
        super.onPause();
    }
    @Override protected void onStop(){
        if(history!=null){note(DiagnosticEvent.Operation.APP_STOP,active);history.observeBackground();}
        if(live()&&active!=null&&active.isOpen()&&!BrowserSessions.state(active).crashed)try{
            active.setActive(false);active.setPriorityHint(GeckoSession.PRIORITY_DEFAULT);
        }catch(RuntimeException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.SESSION_UNAVAILABLE,failure));}
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        if(history!=null)note(DiagnosticEvent.Operation.APP_STATE_SAVED,active);
        super.onSaveInstanceState(state); // No Gecko snapshot or authentication data is placed in this Bundle.
    }
    @Override protected void onDestroy(){
        if(history!=null)note(DiagnosticEvent.Operation.APP_DESTROYED,active);
        detachForReplacement();super.onDestroy();
    }
}
