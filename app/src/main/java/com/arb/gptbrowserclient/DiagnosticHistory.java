package com.arb.gptbrowserclient;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

final class DiagnosticHistory {
    private final File directory;
    private final ArrayDeque<DiagnosticEvent.Operation> trail=new ArrayDeque<>();
    private String fallback="";
    private long fallbackTime;
    DiagnosticHistory(Context context){directory=new File(context.getNoBackupFilesDir(),"diagnostics");}
    synchronized void note(DiagnosticEvent.Operation operation){
        if(trail.size()==20)trail.removeFirst();
        trail.addLast(operation);
    }
    synchronized boolean record(DiagnosticEvent.Kind kind){return record(new DiagnosticEvent(kind));}
    synchronized boolean record(DiagnosticEvent event){
        String text=event.report(BuildConfig.VERSION_NAME,BuildConfig.SOURCE_REVISION,BuildConfig.GECKO_VERSION,
            BuildConfig.FLAVOR+"-"+BuildConfig.BUILD_TYPE,android.os.Build.VERSION.SDK_INT,new ArrayList<>(trail));
        fallback=text;fallbackTime=event.time.toEpochMilli();
        AtomicFile target=null;FileOutputStream stream=null;
        try{
            if(!directory.isDirectory()&&!directory.mkdirs())return false;
            File file=new File(directory,event.id+".txt");
            target=new AtomicFile(file);
            stream=target.startWrite();stream.write(text.getBytes(StandardCharsets.UTF_8));target.finishWrite(stream);stream=null;
            if(!file.setLastModified(fallbackTime))return false;
            if(!prune())return false;
            fallback="";return true;
        }catch(Exception ignored){
            if(target!=null&&stream!=null)try{target.failWrite(stream);}catch(Exception ignoredAgain){}
            return false;
        }
    }
    private File[] records(){
        File[] files=directory.listFiles((dir,name)->name.matches("[0-9a-f-]{36}\\.txt"));
        if(files==null)return new File[0];
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
        return files;
    }
    private boolean prune(){
        int count=0;long bytes=0;boolean success=true;long now=System.currentTimeMillis();
        for(File f:records()){
            long size=f.length();
            if(DiagnosticRetention.keep(f.lastModified(),size,count,bytes,now)){count++;bytes+=size;}
            else if(!f.delete())success=false;
        }
        if(!fallback.isEmpty()&&!DiagnosticRetention.keep(fallbackTime,fallback.getBytes(StandardCharsets.UTF_8).length,0,0,now))fallback="";
        return success;
    }
    synchronized List<String> reports(){
        prune();
        ArrayList<String> result=new ArrayList<>();long bytes=0;long now=System.currentTimeMillis();
        if(!fallback.isEmpty()){result.add(fallback);bytes=fallback.getBytes(StandardCharsets.UTF_8).length;}
        for(File file:records()){
            long size=file.length();
            if(!DiagnosticRetention.keep(file.lastModified(),size,result.size(),bytes,now))continue;
            try{
                String text=new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8);
                if(!result.contains(text)){result.add(text);bytes+=size;}
            }catch(Exception ignored){}
        }
        return result;
    }
    synchronized boolean clear(){
        boolean success=true;
        for(File f:records())if(!f.delete())success=false;
        fallback="";return success;
    }
    synchronized String latest(){
        List<String> current=reports();
        return current.isEmpty()?"":current.get(0);
    }
}
