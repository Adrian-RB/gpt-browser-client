package com.arb.gptbrowserclient;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;
import java.util.function.Supplier;

/** Browser-owned prompts are distinct from website content; never log prompt text. */
final class BrowserPrompts implements GeckoSession.PromptDelegate {
    private final Activity activity;
    private final BrowserFiles files;
    private final java.util.function.Consumer<DiagnosticEvent> errors;
    private AlertDialog current;
    private boolean closed;
    BrowserPrompts(Activity activity,BrowserFiles files,java.util.function.Consumer<DiagnosticEvent> errors){this.activity=activity;this.files=files;this.errors=errors;}

    private <T> GeckoResult<T> dialog(String title,String message,EditText input,
                                      Supplier<T> allow,Supplier<T> deny){
        if(closed||activity.isFinishing()||activity.isDestroyed()||current!=null){
            errors.accept(new DiagnosticEvent(DiagnosticEvent.Kind.PROMPT_FAILED));return GeckoResult.fromValue(deny.get());
        }
        GeckoResult<T> result=new GeckoResult<>();
        final boolean[] completed={false};
        java.util.function.Consumer<Supplier<T>> finish=choice->{
            if(completed[0])return;
            completed[0]=true;
            try{result.complete(choice.get());}
            catch(RuntimeException ex){errors.accept(DiagnosticEvent.failure(DiagnosticEvent.Kind.PROMPT_FAILED,ex));result.completeExceptionally(ex);}
        };
        AlertDialog.Builder builder=new AlertDialog.Builder(activity).setTitle(title).setMessage(message)
            .setPositiveButton(R.string.continue_action,(d,w)->finish.accept(allow))
            .setNegativeButton(R.string.cancel,(d,w)->finish.accept(deny));
        if(input!=null)builder.setView(input);
        AlertDialog shown=builder.create();
        current=shown;
        shown.setOnDismissListener(d->{if(current==shown)current=null;finish.accept(deny);});
        try{shown.show();}
        catch(RuntimeException failure){current=null;errors.accept(DiagnosticEvent.failure(DiagnosticEvent.Kind.PROMPT_FAILED,failure));finish.accept(deny);}
        return result;
    }
    GeckoResult<AllowOrDeny> confirmExternal(String url,Runnable failure){
        // Never allow an ordinary external destination into this dedicated session.
        if(BrowserPolicy.decide(url)!=BrowserPolicy.Decision.CONFIRM)return GeckoResult.deny();
        return dialog(activity.getString(R.string.external_title),
            activity.getString(R.string.external_message)+"\n"+BrowserPolicy.host(url),null,
            ()->{
                try{
                    android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url));
                    intent.addCategory(android.content.Intent.CATEGORY_BROWSABLE);
                    activity.startActivity(android.content.Intent.createChooser(intent,activity.getString(R.string.external_chooser)));
                }catch(RuntimeException e){errors.accept(DiagnosticEvent.failure(DiagnosticEvent.Kind.EXTERNAL_OPEN_FAILED,e));}
                return AllowOrDeny.DENY;
            },()->AllowOrDeny.DENY);
    }
    @Override public GeckoResult<PromptResponse> onFilePrompt(GeckoSession s,FilePrompt p){
        if(closed||current!=null)return GeckoResult.fromValue(p.dismiss());
        return files.select(p);
    }
    @Override public GeckoResult<PromptResponse> onPopupPrompt(GeckoSession s,PopupPrompt p){
        return dialog(activity.getString(R.string.popup_title),activity.getString(R.string.popup_message),
            null,()->p.confirm(AllowOrDeny.ALLOW),()->p.confirm(AllowOrDeny.DENY));
    }
    @Override public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession s,AlertPrompt p){
        return dialog(activity.getString(R.string.website_message),p.message,null,p::dismiss,p::dismiss);
    }
    @Override public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession s,ButtonPrompt p){
        return dialog(activity.getString(R.string.website_confirmation),p.message,null,
            ()->p.confirm(ButtonPrompt.Type.POSITIVE),()->p.confirm(ButtonPrompt.Type.NEGATIVE));
    }
    @Override public GeckoResult<PromptResponse> onTextPrompt(GeckoSession s,TextPrompt p){
        EditText input=new EditText(activity);input.setText(p.defaultValue);input.setSaveEnabled(false);
        return dialog(activity.getString(R.string.website_text),p.message,input,()->p.confirm(input.getText().toString()),p::dismiss);
    }
    @Override public GeckoResult<PromptResponse> onBeforeUnloadPrompt(GeckoSession s,BeforeUnloadPrompt p){
        return dialog(activity.getString(R.string.leave_title),activity.getString(R.string.leave_message),null,
            ()->p.confirm(AllowOrDeny.ALLOW),()->p.confirm(AllowOrDeny.DENY));
    }
    @Override public GeckoResult<PromptResponse> onRepostConfirmPrompt(GeckoSession s,RepostConfirmPrompt p){
        if(BrowserSessions.known(s)&&BrowserSessions.state(s).recovering){
            errors.accept(new DiagnosticEvent(DiagnosticEvent.Kind.RECOVERY_REPOST_BLOCKED));
            return GeckoResult.fromValue(p.confirm(AllowOrDeny.DENY));
        }
        return dialog(activity.getString(R.string.repost_title),activity.getString(R.string.repost_message),
            null,()->p.confirm(AllowOrDeny.ALLOW),()->p.confirm(AllowOrDeny.DENY));
    }
    boolean busy(){return closed||current!=null;}
    void close(){closed=true;if(current!=null)current.dismiss();}
}
