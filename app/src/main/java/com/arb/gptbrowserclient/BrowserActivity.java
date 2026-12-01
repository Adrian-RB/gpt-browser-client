package com.arb.gptbrowserclient;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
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

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_browser);
        view=findViewById(R.id.gecko);
        hostname=findViewById(R.id.hostname);status=findViewById(R.id.status);
        progress=findViewById(R.id.progress);back=findViewById(R.id.back);
        forward=findViewById(R.id.forward);stop=findViewById(R.id.stop);
        popup=findViewById(R.id.close_popup);
        history=new DiagnosticHistory(this);
        files=new BrowserFiles(this,this::report,()->status.setText("File saved"));
        back.setOnClickListener(v->{if(active!=null)active.goBack();});
        forward.setOnClickListener(v->{if(active!=null)active.goForward();});
        findViewById(R.id.home).setOnClickListener(v->{if(active!=null)active.loadUri(BrowserPolicy.HOME);});
        findViewById(R.id.reload).setOnClickListener(v->{if(active!=null)active.reload();});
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
    }
    private void bind(GeckoSession session) {
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate(){
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s,LoadRequest request){
                BrowserPolicy.Decision decision=BrowserPolicy.decide(request.uri);
                if(decision==BrowserPolicy.Decision.ALLOW)return GeckoResult.fromValue(AllowOrDeny.ALLOW);
                if(decision==BrowserPolicy.Decision.DENY){report(DiagnosticEvent.Kind.UNSAFE_NAVIGATION);return GeckoResult.fromValue(AllowOrDeny.DENY);}
                GeckoResult<AllowOrDeny> result=new GeckoResult<>();
                new AlertDialog.Builder(BrowserActivity.this).setTitle(R.string.external_title)
                    .setMessage(getString(R.string.external_message)+"\n"+BrowserPolicy.host(request.uri))
                    .setPositiveButton(R.string.continue_action,(d,w)->result.complete(AllowOrDeny.ALLOW))
                    .setNegativeButton(R.string.cancel,(d,w)->result.complete(AllowOrDeny.DENY))
                    .setOnCancelListener(d->result.complete(AllowOrDeny.DENY)).show();
                return result;
            }
            @Override public void onLocationChange(GeckoSession s,String url,List<GeckoSession.PermissionDelegate.ContentPermission> perms,Boolean gesture){
                if(s==active){String host=BrowserPolicy.host(url);hostname.setText(host.isEmpty()?getString(R.string.host_unknown):host);}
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
                if(s==active){status.setText(R.string.loading);progress.setVisibility(View.VISIBLE);progress.setProgress(0);stop.setEnabled(true);}
            }
            @Override public void onProgressChange(GeckoSession s,int value){if(s==active)progress.setProgress(value);}
            @Override public void onPageStop(GeckoSession s,boolean success){
                if(s==active){progress.setVisibility(View.GONE);stop.setEnabled(false);status.setText(success?R.string.ready:R.string.failed);}
                if(!success)report(DiagnosticEvent.Kind.PAGE_FAILED);
            }
        });
        session.setPromptDelegate(new GeckoSession.PromptDelegate(){
            @Override public GeckoResult<PromptResponse> onFilePrompt(GeckoSession s,FilePrompt prompt){
                return files.select(prompt);
            }
            @Override public GeckoResult<PromptResponse> onPopupPrompt(GeckoSession s,PopupPrompt prompt){
                GeckoResult<PromptResponse> result=new GeckoResult<>();
                new AlertDialog.Builder(BrowserActivity.this).setTitle("Open temporary window?")
                    .setMessage("The website requested a temporary window. Continue only if you expected this.")
                    .setPositiveButton(R.string.continue_action,(d,w)->result.complete(prompt.confirm(AllowOrDeny.ALLOW)))
                    .setNegativeButton(R.string.cancel,(d,w)->result.complete(prompt.confirm(AllowOrDeny.DENY)))
                    .setOnCancelListener(d->result.complete(prompt.dismiss())).show();
                return result;
            }
        });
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
    private void closePopup() {
        if(active!=null&&BrowserSessions.isPopup(active)){
            view.releaseSession();active=null;BrowserSessions.closePopup();attach(BrowserSessions.primary(this));
        }
    }
    private void report(DiagnosticEvent.Kind kind){history.record(kind);status.setText(kind.title+" — "+kind.recovery);}
    private void showReport(){
        String latest=history.latest();
        String text="Version: "+BuildConfig.VERSION_NAME+"\nSource: "+BuildConfig.SOURCE_REVISION+
            "\nGeckoView: "+BuildConfig.GECKO_VERSION+"\n\n"+(latest.isEmpty()?getString(R.string.no_reports):latest);
        TextView content=new TextView(this);content.setText(text);content.setTextIsSelectable(true);content.setPadding(20,20,20,20);
        android.widget.ScrollView scroll=new android.widget.ScrollView(this);scroll.addView(content);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(R.string.diagnostics).setView(scroll)
            .setPositiveButton(R.string.copy_report,null).setNegativeButton(R.string.close,null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try{ClipboardManager clipboard=getSystemService(ClipboardManager.class);
                clipboard.setPrimaryClip(ClipData.newPlainText("Diagnostic report",text));
                status.setText(R.string.copied);
            }catch(RuntimeException ex){report(DiagnosticEvent.Kind.COPY_FAILED);status.setText(R.string.copy_failed);}
        }));
        dialog.show();
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,android.content.Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(files!=null)files.result(requestCode,resultCode,data);
    }
    @Override protected void onDestroy(){
        if(files!=null)files.close();
        BrowserSessions.clearDelegates();
        if(active!=null){view.releaseSession();active=null;}
        super.onDestroy();
    }
}
