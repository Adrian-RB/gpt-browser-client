package com.arb.gptbrowserclient;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.widget.TextView;
import android.widget.ScrollView;
import android.widget.Toast;
import android.os.PersistableBundle;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Local diagnostic history; export only following explicit selection and preview. */
final class DiagnosticScreen {
    private static final int EXPORT=7201;
    private final Activity activity;
    private final DiagnosticHistory history;
    private final Consumer<DiagnosticEvent.Kind> errors;
    private String pendingExport;
    private AlertDialog dialog;
    DiagnosticScreen(Activity activity,DiagnosticHistory history,Consumer<DiagnosticEvent.Kind> errors){
        this.activity=activity;this.history=history;this.errors=errors;
    }
    void show(){
        String[] filters={"All reports","Critical","Error","Warning","Browser","Files and permissions","Diagnostics","Clear history"};
        dialog=new AlertDialog.Builder(activity).setTitle("Error History & Diagnostics").setItems(filters,(d,which)->{
            if(which==7){confirmClear();return;}
            choose(which==0?"":(which<=3?"Severity: ":"Component: ")+filters[which]);
        }).setNegativeButton(R.string.close,null).show();
    }
    private void choose(String filter){
        List<String> reports=new ArrayList<>();
        for(String report:history.reports())if(filter.isEmpty()||report.contains("\n"+filter+"\n"))reports.add(report);
        if(reports.isEmpty()){
            preview("Version: "+BuildConfig.VERSION_NAME+"\nSource: "+BuildConfig.SOURCE_REVISION+
                "\nGeckoView: "+BuildConfig.GECKO_VERSION+"\nNo matching records.");return;
        }
        String[] labels=new String[reports.size()];boolean[] selected=new boolean[reports.size()];
        for(int i=0;i<reports.size();i++){
            String report=reports.get(i);
            labels[i]=field(report,"UTC: ")+ " — "+field(report,"Code: ")+ " — "+field(report,"Operation: ");
        }
        dialog=new AlertDialog.Builder(activity).setTitle("Select diagnostic records")
            .setMultiChoiceItems(labels,selected,(d,w,c)->selected[w]=c)
            .setPositiveButton("Preview selected",(d,w)->{
                List<String> chosen=new ArrayList<>();
                for(int i=0;i<selected.length;i++)if(selected[i])chosen.add(reports.get(i));
                if(chosen.isEmpty()){Toast.makeText(activity,"Select at least one report.",Toast.LENGTH_SHORT).show();choose(filter);}
                else preview(String.join("\n\n----------------\n\n",chosen));
            }).setNeutralButton("Select all",(d,w)->preview(String.join("\n\n----------------\n\n",reports)))
            .setNegativeButton(R.string.cancel,null).show();
    }
    private static String field(String report,String key){
        for(String line:report.split("\n"))if(line.startsWith(key))return line.substring(key.length());
        return "Unavailable";
    }
    private void preview(String text){
        TextView content=new TextView(activity);content.setText(text);content.setTextIsSelectable(true);content.setPadding(24,24,24,24);
        ScrollView scroll=new ScrollView(activity);scroll.addView(content);
        dialog=new AlertDialog.Builder(activity).setTitle("Sanitized diagnostic report").setView(scroll)
            .setPositiveButton(R.string.copy_report,null).setNeutralButton("Export",null).setNegativeButton(R.string.close,null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->copy(text));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->export(text));
        });dialog.show();
    }
    void copyLatest(){
        String text=history.latest();
        if(text.isEmpty()){Toast.makeText(activity,R.string.no_reports,Toast.LENGTH_SHORT).show();return;}
        if(!copy(text))preview(text);
    }
    private boolean copy(String text){
        try{
            if(text.getBytes(StandardCharsets.UTF_8).length>500000)throw new IllegalStateException("Large report");
            ClipboardManager clipboard=activity.getSystemService(ClipboardManager.class);
            ClipData clip=ClipData.newPlainText("Sanitized diagnostic report",text);
            PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
            clip.getDescription().setExtras(extras);clipboard.setPrimaryClip(clip);
            Toast.makeText(activity,R.string.copied,Toast.LENGTH_SHORT).show();return true;
        }catch(RuntimeException e){errors.accept(DiagnosticEvent.Kind.COPY_FAILED);Toast.makeText(activity,R.string.copy_failed,Toast.LENGTH_LONG).show();return false;}
    }
    private void export(String text){
        if(pendingExport!=null)return;
        pendingExport=text;
        try{
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TITLE,"gpt-browser-diagnostics.txt");
            activity.startActivityForResult(intent,EXPORT);
        }catch(RuntimeException e){pendingExport=null;errors.accept(DiagnosticEvent.Kind.EXPORT_FAILED);}
    }
    boolean result(int request,int outcome,Intent data){
        if(request!=EXPORT)return false;
        String text=pendingExport;pendingExport=null;
        if(outcome!=Activity.RESULT_OK||text==null)return true;
        if(data==null||data.getData()==null||!"content".equals(data.getData().getScheme())){
            errors.accept(DiagnosticEvent.Kind.EXPORT_FAILED);return true;
        }
        // Bounded local text; perform provider I/O off the UI thread.
        android.net.Uri uri=data.getData();android.content.ContentResolver resolver=activity.getContentResolver();
        new Thread(()->{
            try(OutputStream stream=resolver.openOutputStream(uri,"w")){
                if(stream==null)throw new java.io.IOException("Unavailable");
                stream.write(text.getBytes(StandardCharsets.UTF_8));stream.flush();
            }catch(Exception e){activity.runOnUiThread(()->{if(!activity.isDestroyed())errors.accept(DiagnosticEvent.Kind.EXPORT_FAILED);});return;}
            activity.runOnUiThread(()->{if(!activity.isDestroyed())Toast.makeText(activity,"Report saved.",Toast.LENGTH_SHORT).show();});
        },"diagnostic-export").start();
        return true;
    }
    private void confirmClear(){
        dialog=new AlertDialog.Builder(activity).setTitle("Clear diagnostic history?")
            .setMessage("Only local diagnostic reports will be removed. Browser and account data will be preserved.")
            .setPositiveButton("Clear",(d,w)->{
                if(!history.clear())errors.accept(DiagnosticEvent.Kind.HISTORY_FAILED);
                else Toast.makeText(activity,"History cleared.",Toast.LENGTH_SHORT).show();
            }).setNegativeButton(R.string.cancel,null).show();
    }
    void close(){pendingExport=null;if(dialog!=null)dialog.dismiss();}
}
