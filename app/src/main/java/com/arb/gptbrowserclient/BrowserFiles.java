package com.arb.gptbrowserclient;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse;
import org.mozilla.geckoview.WebResponse;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** User-selected content URIs, no provider paths/headers in diagnostics. */
final class BrowserFiles {
    private static final int PICK=7101,SAVE=7102;
    private static final ExecutorService WRITER=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean TRANSFERRING=new AtomicBoolean();
    private final Activity activity;private final DiagnosticHistory history;
    private final Consumer<DiagnosticEvent> errors;private final java.util.function.BiConsumer<DiagnosticReport,Boolean> recorded;private final Runnable saved;
    private FilePrompt prompt;private GeckoResult<PromptResponse> pending;
    private InputStream download;private volatile boolean closed;private boolean saving;
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private DiagnosticReport marker;
    BrowserFiles(Activity activity,DiagnosticHistory history,Consumer<DiagnosticEvent> errors,java.util.function.BiConsumer<DiagnosticReport,Boolean> recorded,Runnable saved){
        this.activity=activity;this.history=history;this.errors=errors;this.recorded=recorded;this.saved=saved;
    }
    private boolean busy(){return pending!=null||download!=null||saving||closed||TRANSFERRING.get();}
    private void error(DiagnosticEvent.Kind k){errors.accept(new DiagnosticEvent(k));}
    private boolean begin(){
        marker=history.beginPending(PendingOperations.Slot.FILE);
        if(marker==null){error(DiagnosticEvent.Kind.PENDING_UNAVAILABLE);return false;}return true;
    }
    private void settle(boolean confirmed){
        DiagnosticReport old=marker;marker=null;
        if(confirmed&&!history.finishPending(PendingOperations.Slot.FILE,old))error(DiagnosticEvent.Kind.PENDING_UNAVAILABLE);
    }
    private void pendingFailure(DiagnosticEvent event){
        DiagnosticReport report=history.capture(event);boolean persisted=history.record(report);
        settle(persisted);recorded.accept(report,persisted);
    }
    GeckoResult<PromptResponse> select(FilePrompt request){
        if(busy()){error(DiagnosticEvent.Kind.PICKER_FAILED);return GeckoResult.fromValue(request.dismiss());}
        if(!begin())return GeckoResult.fromValue(request.dismiss());
        history.note(DiagnosticEvent.Operation.FILE_OPERATION_STARTED);
        prompt=request;pending=new GeckoResult<>();GeckoResult<PromptResponse> result=pending;
        try{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            if(request.mimeTypes!=null&&request.mimeTypes.length>0)intent.putExtra(Intent.EXTRA_MIME_TYPES,request.mimeTypes);
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,request.type==FilePrompt.Type.MULTIPLE);
            activity.startActivityForResult(intent,PICK);
        }catch(RuntimeException failure){dismiss();pendingFailure(DiagnosticEvent.failure(DiagnosticEvent.Kind.PICKER_FAILED,failure));}
        return result;
    }
    void save(WebResponse response){
        InputStream body=response.body;
        if(busy()||body==null||response.statusCode>=400){
            closeStream(body);
            if(response.statusCode>=400&&response.statusCode<=599)errors.accept(DiagnosticEvent.httpFailure(DiagnosticEvent.Kind.DOWNLOAD_FAILED,response.statusCode));
            else error(DiagnosticEvent.Kind.DOWNLOAD_FAILED);
            return;
        }
        if(!begin()){closeStream(body);return;}
        history.note(DiagnosticEvent.Operation.FILE_OPERATION_STARTED);download=body;
        try{
            String mime=FileTransfer.mime(response.headers.get("content-type"));
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mime);intent.putExtra(Intent.EXTRA_TITLE,FileTransfer.name(response.headers.get("content-disposition"),mime));
            activity.startActivityForResult(intent,SAVE);
        }catch(RuntimeException failure){closeStream(download);download=null;pendingFailure(DiagnosticEvent.failure(DiagnosticEvent.Kind.DOWNLOAD_FAILED,failure));}
    }
    void result(int code,int outcome,Intent data){
        if(code==PICK){
            if(pending==null){if(outcome==Activity.RESULT_OK)error(DiagnosticEvent.Kind.FILE_INTERRUPTED);return;}
            if(outcome!=Activity.RESULT_OK){dismiss();history.note(DiagnosticEvent.Operation.FILE_CANCELLED);settle(true);return;}
            if(data==null){dismiss();pendingFailure(new DiagnosticEvent(DiagnosticEvent.Kind.PICKER_FAILED));return;}
            ArrayList<Uri> uris=new ArrayList<>();ClipData clips=data.getClipData();
            if(clips!=null){for(int i=0;i<clips.getItemCount();i++)uris.add(clips.getItemAt(i).getUri());}
            else if(data.getData()!=null)uris.add(data.getData());
            if(uris.isEmpty()||uris.stream().anyMatch(u->u==null||!"content".equals(u.getScheme()))||
                (prompt.type!=FilePrompt.Type.MULTIPLE&&uris.size()!=1)){dismiss();pendingFailure(new DiagnosticEvent(DiagnosticEvent.Kind.PICKER_FAILED));return;}
            try{
                PromptResponse response=prompt.type==FilePrompt.Type.MULTIPLE
                    ?prompt.confirm(activity.getApplicationContext(),uris.toArray(new Uri[0]))
                    :prompt.confirm(activity.getApplicationContext(),uris.get(0));
                GeckoResult<PromptResponse> result=pending;prompt=null;pending=null;result.complete(response);
                // File selection is not proof that the website completed an upload.
                history.note(DiagnosticEvent.Operation.FILE_OPERATION_COMPLETED);settle(true);
            }catch(RuntimeException failure){dismiss();pendingFailure(DiagnosticEvent.failure(DiagnosticEvent.Kind.PICKER_FAILED,failure));}
        }else if(code==SAVE){
            if(download==null){if(outcome==Activity.RESULT_OK)error(DiagnosticEvent.Kind.FILE_INTERRUPTED);return;}
            InputStream body=download;download=null;Uri destination=data==null?null:data.getData();
            if(outcome!=Activity.RESULT_OK){closeStream(body);history.note(DiagnosticEvent.Operation.FILE_CANCELLED);settle(true);return;}
            if(destination==null||!"content".equals(destination.getScheme())||!TRANSFERRING.compareAndSet(false,true)){
                closeStream(body);pendingFailure(new DiagnosticEvent(DiagnosticEvent.Kind.DOWNLOAD_FAILED));return;
            }
            saving=true;cancelled.set(false);
            DiagnosticReport operation=marker;marker=null;
            DiagnosticHistory retained=history;AtomicBoolean cancel=cancelled;
            android.content.ContentResolver resolver=activity.getApplicationContext().getContentResolver();
            WeakReference<BrowserFiles> owner=new WeakReference<>(this);
            WRITER.execute(()->{
                DiagnosticEvent failed=null;
                try{
                    if(cancel.get())throw new InterruptedIOException("Transfer cancelled before opening destination");
                    OutputStream out;
                    try{out=resolver.openOutputStream(destination,"w");}catch(Exception failure){closeQuietly(body);throw failure;}
                    FileTransfer.transfer(body,out,cancel::get);
                }catch(Exception failure){
                    closeQuietly(body);
                    failed=DiagnosticEvent.failure(cancel.get()?DiagnosticEvent.Kind.FILE_INTERRUPTED:DiagnosticEvent.Kind.DOWNLOAD_FAILED,failure);
                }
                // Persist regardless of Activity lifetime, then settle the exact marker.
                DiagnosticReport result=failed==null?null:retained.capture(failed);boolean persisted=false;
                try{
                    if(result!=null)persisted=retained.record(result);
                    else retained.note(DiagnosticEvent.Operation.FILE_OPERATION_COMPLETED);
                    if((result==null||persisted)&&!retained.finishPending(PendingOperations.Slot.FILE,operation)){
                        result=retained.capture(new DiagnosticEvent(DiagnosticEvent.Kind.PENDING_UNAVAILABLE));
                        persisted=retained.record(result);
                    }
                }finally{TRANSFERRING.set(false);}
                final DiagnosticReport completedReport=result;final boolean stored=persisted;
                new Handler(Looper.getMainLooper()).post(()->{
                    BrowserFiles f=owner.get();if(f==null||f.closed)return;f.saving=false;
                    if(completedReport!=null)f.recorded.accept(completedReport,stored);else f.saved.run();
                });
            });
        }
    }
    private void dismiss(){
        if(pending==null)return;
        GeckoResult<PromptResponse> result=pending;FilePrompt request=prompt;pending=null;prompt=null;
        try{result.complete(request.dismiss());}catch(RuntimeException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.PICKER_FAILED,failure));}
    }
    void close(){
        if(closed)return;closed=true;
        boolean interrupted=pending!=null||download!=null;
        cancelled.set(true);dismiss();closeStream(download);download=null;
        if(interrupted){history.note(DiagnosticEvent.Operation.FILE_INTERRUPTED);pendingFailure(new DiagnosticEvent(DiagnosticEvent.Kind.FILE_INTERRUPTED));}
        // In-flight worker settles its own marker; abrupt process death leaves it for restart.
    }
    private void closeStream(InputStream stream){
        if(stream!=null)try{stream.close();}catch(IOException failure){history.record(DiagnosticEvent.failure(DiagnosticEvent.Kind.FILE_INTERRUPTED,failure));}
    }
    private static void closeQuietly(InputStream stream){if(stream!=null)try{stream.close();}catch(IOException ignored){}}
}
