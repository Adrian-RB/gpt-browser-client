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
import android.os.Handler;
import android.os.Looper;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/** One selected occurrence or explicit multi-selection, always rendered from validated typed records. */
final class DiagnosticScreen {
    private static final int EXPORT=7201;
    private static final ExecutorService WRITER=Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean EXPORTING=new java.util.concurrent.atomic.AtomicBoolean();
    private final Activity activity;
    private final DiagnosticHistory history;
    private final Consumer<DiagnosticEvent> errors;
    private String pendingExport;private DiagnosticReport pendingMarker;
    private AlertDialog dialog;
    private boolean closed;
    DiagnosticScreen(Activity activity,DiagnosticHistory history,Consumer<DiagnosticEvent> errors){
        this.activity=activity;this.history=history;this.errors=errors;
    }
    void show(){
        String[] filters=activity.getResources().getStringArray(R.array.diagnostic_filters);
        dialog=new AlertDialog.Builder(activity).setTitle(R.string.error_history).setItems(filters,(d,which)->{
            if(which==8){confirmClear();return;}
            choose(which);
        }).setNegativeButton(R.string.close,null).show();
    }
    private void choose(int filter){
        DiagnosticStore.Snapshot snapshot=history.snapshot();
        List<DiagnosticReport> reports=new ArrayList<>();
        String[] keys={"","Critical","Error","Warning","Information","Browser","Files and permissions","Diagnostics"};
        for(DiagnosticReport report:snapshot.reports){
            if(filter==0||keys[filter].equals(filter<=4?report.event.severity():report.event.component()))reports.add(report);
        }
        if(reports.isEmpty()){
            preview(activity.getString(snapshot.complete?R.string.no_reports:R.string.history_unavailable)+"\n"+buildInfo());return;
        }
        List<List<DiagnosticReport>> groups=DiagnosticGroups.group(reports);
        String[] labels=new String[groups.size()];
        for(int i=0;i<groups.size();i++){
            List<DiagnosticReport> group=groups.get(i);DiagnosticReport latest=group.get(0);
            String revision=latest.revision.length()==40?latest.revision.substring(0,12):latest.revision;
            labels[i]=activity.getResources().getQuantityString(R.plurals.report_group_label,group.size(),latest.event.kind.code,latest.event.kind.title,group.size(),revision,latest.variant,latest.event.time.toString());
        }
        dialog=new AlertDialog.Builder(activity).setTitle(snapshot.complete?R.string.diagnostic_groups:R.string.select_reports_partial)
            .setItems(labels,(d,w)->chooseOccurrences(groups.get(w),filter,snapshot.complete))
            .setNeutralButton(R.string.all_occurrences,(d,w)->chooseOccurrences(reports,filter,snapshot.complete))
            .setNegativeButton(R.string.cancel,null).show();
    }
    private void chooseOccurrences(List<DiagnosticReport> reports,int filter,boolean complete){
        Map<String,Integer> counts=new HashMap<>();for(DiagnosticReport report:reports)counts.merge(report.event.kind.code,1,Integer::sum);
        String[] labels=new String[reports.size()];boolean[] selected=new boolean[reports.size()];
        for(int i=0;i<reports.size();i++){
            DiagnosticReport report=reports.get(i);
            labels[i]=activity.getString(R.string.report_label,report.event.time.toString(),report.event.kind.code,report.event.kind.title,counts.get(report.event.kind.code));
        }
        dialog=new AlertDialog.Builder(activity).setTitle(complete?R.string.select_reports:R.string.select_reports_partial)
            .setMultiChoiceItems(labels,selected,(d,w,c)->selected[w]=c)
            .setPositiveButton(R.string.preview_selected,(d,w)->{
                List<String> chosen=new ArrayList<>();
                for(int i=0;i<selected.length;i++)if(selected[i])chosen.add(reports.get(i).text());
                if(chosen.isEmpty()){Toast.makeText(activity,R.string.select_at_least_one,Toast.LENGTH_SHORT).show();choose(filter);}
                else preview(String.join("\n\n----------------\n\n",chosen));
            }).setNeutralButton(R.string.select_all,(d,w)->{
                List<String> all=new ArrayList<>();for(DiagnosticReport report:reports)all.add(report.text());
                preview(String.join("\n\n----------------\n\n",all));
            }).setNegativeButton(R.string.cancel,null).show();
    }
    private String buildInfo(){
        return "Version: "+BuildConfig.VERSION_NAME+"\nVariant: "+BuildConfig.FLAVOR+"-"+BuildConfig.BUILD_TYPE+
            "\nSource: "+BuildConfig.SOURCE_REVISION+"\nGeckoView: "+BuildConfig.GECKO_VERSION;
    }
    void preview(String text){
        if(text==null||text.isEmpty()){Toast.makeText(activity,R.string.no_reports,Toast.LENGTH_SHORT).show();return;}
        TextView content=new TextView(activity);content.setText(text);content.setTextIsSelectable(true);
        int pad=(int)(16*activity.getResources().getDisplayMetrics().density);content.setPadding(pad,pad,pad,pad);
        ScrollView scroll=new ScrollView(activity);scroll.addView(content);
        dialog=new AlertDialog.Builder(activity).setTitle(R.string.technical_details).setView(scroll)
            .setPositiveButton(R.string.copy_report,null).setNeutralButton(R.string.export_report,null).setNegativeButton(R.string.close,null).create();
        dialog.setOnShowListener(d->{
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->copy(text));
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->export(text));
        });dialog.show();
    }
    void copyOccurrence(String text){if(text!=null&&!copy(text))preview(text);}
    private boolean copy(String text){
        try{
            DiagnosticActions.copy(text,value->{
                ClipboardManager clipboard=activity.getSystemService(ClipboardManager.class);
                ClipData clip=ClipData.newPlainText("Sanitized diagnostic report",value);
                PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
                clip.getDescription().setExtras(extras);clipboard.setPrimaryClip(clip);
            });
            Toast.makeText(activity,R.string.copied,Toast.LENGTH_SHORT).show();return true;
        }catch(RuntimeException e){errors.accept(DiagnosticEvent.failure(DiagnosticEvent.Kind.COPY_FAILED,e));Toast.makeText(activity,R.string.copy_failed,Toast.LENGTH_LONG).show();return false;}
    }
    private void export(String text){
        if(pendingExport!=null||EXPORTING.get()){Toast.makeText(activity,R.string.export_busy,Toast.LENGTH_SHORT).show();return;}
        pendingMarker=history.beginPending(PendingOperations.Slot.EXPORT);
        if(pendingMarker==null){errors.accept(new DiagnosticEvent(DiagnosticEvent.Kind.PENDING_UNAVAILABLE));return;}
        pendingExport=text;
        try{
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TITLE,"gpt-browser-diagnostics.txt");activity.startActivityForResult(intent,EXPORT);
        }catch(RuntimeException e){pendingExport=null;pendingFailure(DiagnosticEvent.failure(DiagnosticEvent.Kind.EXPORT_FAILED,e),pendingMarker);pendingMarker=null;}
    }
    private void pendingFailure(DiagnosticEvent event,DiagnosticReport marker){
        DiagnosticReport report=history.capture(event);
        boolean stored=history.record(report);
        if(stored&&!history.finishPending(PendingOperations.Slot.EXPORT,marker))history.record(DiagnosticEvent.Kind.PENDING_UNAVAILABLE);
        if(!closed)preview(report.text());
    }
    boolean result(int request,int outcome,Intent data){
        if(request!=EXPORT)return false;
        String text=pendingExport;pendingExport=null;DiagnosticReport marker=pendingMarker;pendingMarker=null;
        if(outcome!=Activity.RESULT_OK){if(!history.finishPending(PendingOperations.Slot.EXPORT,marker))errors.accept(new DiagnosticEvent(DiagnosticEvent.Kind.PENDING_UNAVAILABLE));return true;}
        if(text==null||data==null||data.getData()==null||!"content".equals(data.getData().getScheme())||!EXPORTING.compareAndSet(false,true)){
            pendingFailure(new DiagnosticEvent(DiagnosticEvent.Kind.EXPORT_FAILED),marker);return true;
        }
        android.net.Uri uri=data.getData();
        android.content.ContentResolver resolver=activity.getApplicationContext().getContentResolver();
        DiagnosticHistory retained=history;WeakReference<DiagnosticScreen> owner=new WeakReference<>(this);
        WRITER.execute(()->{
            DiagnosticReport failed=null;boolean stored=false;
            try{
                FileTransfer.transfer(new java.io.ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),resolver.openOutputStream(uri,"w"),()->false);
            }catch(Exception failure){
                failed=retained.capture(DiagnosticEvent.failure(DiagnosticEvent.Kind.EXPORT_FAILED,failure));stored=retained.record(failed);
            }
            try{
                if((failed==null||stored)&&!retained.finishPending(PendingOperations.Slot.EXPORT,marker)){
                    failed=retained.capture(new DiagnosticEvent(DiagnosticEvent.Kind.PENDING_UNAVAILABLE));stored=retained.record(failed);
                }
            }finally{EXPORTING.set(false);}
            DiagnosticReport report=failed;boolean persisted=stored;
            new Handler(Looper.getMainLooper()).post(()->{
                DiagnosticScreen screen=owner.get();
                if(screen==null||screen.closed||screen.activity.isDestroyed())return;
                if(report!=null){screen.preview(report.text());if(!persisted)Toast.makeText(screen.activity,R.string.history_unavailable,Toast.LENGTH_LONG).show();}
                else Toast.makeText(screen.activity,R.string.report_saved,Toast.LENGTH_SHORT).show();
            });
        });return true;
    }
    private void confirmClear(){
        dialog=new AlertDialog.Builder(activity).setTitle(R.string.clear_history).setMessage(R.string.clear_history_message)
            .setPositiveButton(R.string.clear_action,(d,w)->{
                if(!history.clear())errors.accept(new DiagnosticEvent(DiagnosticEvent.Kind.HISTORY_FAILED));
                else Toast.makeText(activity,R.string.history_cleared,Toast.LENGTH_SHORT).show();
            }).setNegativeButton(R.string.cancel,null).show();
    }
    void close(){
        closed=true;
        if(pendingExport!=null){pendingExport=null;pendingFailure(new DiagnosticEvent(DiagnosticEvent.Kind.EXPORT_FAILED),pendingMarker);pendingMarker=null;}
        if(dialog!=null)dialog.dismiss();
    }
}
