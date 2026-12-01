package com.arb.gptbrowserclient;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse;
import org.mozilla.geckoview.WebResponse;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/** Owner-selected content URIs only. No auth headers, URLs, names or raw errors in reports. */
final class BrowserFiles {
    private static final int PICK=7101, SAVE=7102;
    private final Activity activity;
    private final Consumer<DiagnosticEvent.Kind> errors;
    private final Runnable saved;
    private final ExecutorService writer=Executors.newSingleThreadExecutor();
    private FilePrompt prompt;
    private GeckoResult<PromptResponse> pending;
    private InputStream download;
    private volatile boolean closed;
    private boolean saving;

    BrowserFiles(Activity activity,Consumer<DiagnosticEvent.Kind> errors,Runnable saved){
        this.activity=activity;this.errors=errors;this.saved=saved;
    }
    GeckoResult<PromptResponse> select(FilePrompt request){
        if(pending!=null||download!=null||saving||closed){
            errors.accept(DiagnosticEvent.Kind.PICKER_FAILED);
            return GeckoResult.fromValue(request.dismiss());
        }
        prompt=request;pending=new GeckoResult<>();
        GeckoResult<PromptResponse> result=pending;
        try {
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            if(request.mimeTypes!=null&&request.mimeTypes.length>0)
                intent.putExtra(Intent.EXTRA_MIME_TYPES,request.mimeTypes);
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,request.type==FilePrompt.Type.MULTIPLE);
            activity.startActivityForResult(intent,PICK);
        }catch(RuntimeException failure){dismiss();errors.accept(DiagnosticEvent.Kind.PICKER_FAILED);}
        return result;
    }
    void save(WebResponse response){
        InputStream body=response.body;
        if(body==null||pending!=null||download!=null||saving||closed){
            closeStream(body);errors.accept(DiagnosticEvent.Kind.DOWNLOAD_FAILED);return;
        }
        download=body;
        try {
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_TITLE,"chatgpt-download");
            activity.startActivityForResult(intent,SAVE);
        }catch(RuntimeException failure){closeStream(download);download=null;errors.accept(DiagnosticEvent.Kind.DOWNLOAD_FAILED);}
    }
    void result(int code,int outcome,Intent data){
        if(code==PICK&&pending!=null){
            if(outcome!=Activity.RESULT_OK||data==null){dismiss();return;}
            ArrayList<Uri> uris=new ArrayList<>();
            ClipData clips=data.getClipData();
            if(clips!=null){for(int i=0;i<clips.getItemCount();i++)uris.add(clips.getItemAt(i).getUri());}
            else if(data.getData()!=null)uris.add(data.getData());
            if(uris.isEmpty()||uris.stream().anyMatch(u->u==null||!"content".equals(u.getScheme()))){dismiss();errors.accept(DiagnosticEvent.Kind.PICKER_FAILED);return;}
            try{
                PromptResponse response=prompt.type==FilePrompt.Type.MULTIPLE
                    ?prompt.confirm(activity.getApplicationContext(),uris.toArray(new Uri[0]))
                    :prompt.confirm(activity.getApplicationContext(),uris.get(0));
                GeckoResult<PromptResponse> result=pending;prompt=null;pending=null;result.complete(response);
            }catch(RuntimeException failure){dismiss();errors.accept(DiagnosticEvent.Kind.PICKER_FAILED);}
        }else if(code==SAVE&&download!=null){
            InputStream body=download;download=null;
            Uri destination=data==null?null:data.getData();
            if(outcome!=Activity.RESULT_OK||destination==null||!"content".equals(destination.getScheme())){
                closeStream(body);return;
            }
            saving=true;
            writer.execute(()->{
                boolean success=false;
                try(InputStream in=body;OutputStream out=activity.getContentResolver().openOutputStream(destination,"w")){
                    if(out==null)throw new IOException("Output stream unavailable");
                    byte[] buffer=new byte[32768];int size;
                    while((size=in.read(buffer))!=-1){
                        if(closed||Thread.currentThread().isInterrupted())throw new IOException("Transfer interrupted");
                        out.write(buffer,0,size);
                    }
                    out.flush();
                }catch(Exception failure){
                    // A provider may retain a partial output. Never delete owner data automatically.
                    activity.runOnUiThread(()->{saving=false;if(!closed)errors.accept(DiagnosticEvent.Kind.DOWNLOAD_FAILED);});
                    return;
                }
                success=true;
                if(success)activity.runOnUiThread(()->{saving=false;if(!closed)saved.run();});
            });
        }
    }
    private void dismiss(){
        if(pending==null)return;
        GeckoResult<PromptResponse> result=pending;FilePrompt request=prompt;
        pending=null;prompt=null;
        try{result.complete(request.dismiss());}catch(RuntimeException ignored){}
    }
    void close(){
        closed=true;dismiss();closeStream(download);download=null;writer.shutdownNow();
    }
    private static void closeStream(InputStream stream){
        if(stream!=null)try{stream.close();}catch(IOException ignored){}
    }
}
