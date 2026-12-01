package com.arb.gptbrowserclient;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;

final class DiagnosticHistory {
    private static final long MAX_AGE = 30L * 24 * 60 * 60 * 1000;
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final int MAX_COUNT = 500;
    private final File directory;
    private String fallback = "";
    DiagnosticHistory(Context context) { directory = new File(context.getNoBackupFilesDir(), "diagnostics"); }
    synchronized boolean record(DiagnosticEvent.Kind kind) { return record(new DiagnosticEvent(kind)); }
    synchronized boolean record(DiagnosticEvent event) {
        String text = event.report(BuildConfig.VERSION_NAME, BuildConfig.SOURCE_REVISION, BuildConfig.GECKO_VERSION);
        fallback = text;
        AtomicFile target = null;
        FileOutputStream stream = null;
        try {
            if (!directory.isDirectory() && !directory.mkdirs()) return false;
            target = new AtomicFile(new File(directory, event.id + ".txt"));
            stream = target.startWrite();
            stream.write(text.getBytes(StandardCharsets.UTF_8));
            target.finishWrite(stream);
            prune();
            return true;
        } catch (Exception ignored) {
            if (target != null && stream != null) target.failWrite(stream);
            // Do not recursively log storage failures or disclose paths.
            return false;
        }
    }
    private File[] records() {
        File[] files = directory.listFiles((dir,name)->name.matches("[0-9a-f-]{36}\\.txt"));
        if (files == null) return new File[0];
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        return files;
    }
    private void prune() {
        File[] files = records();
        long total=0; for(File f:files) total+=f.length();
        int remaining=files.length;
        long cutoff=System.currentTimeMillis()-MAX_AGE;
        for(File f:files) {
            if(f.lastModified()<cutoff || remaining>MAX_COUNT || total>MAX_BYTES) {
                long size=f.length(); if(f.delete()){ remaining--;total-=size; }
            }
        }
    }
    synchronized java.util.List<String> reports() {
        prune();
        java.util.ArrayList<String> result=new java.util.ArrayList<>();
        File[] files=records();
        for(int i=files.length-1;i>=0;i--){
            try {
                if(files[i].length()>MAX_BYTES)continue;
                result.add(new String(Files.readAllBytes(files[i].toPath()),StandardCharsets.UTF_8));
            }catch(Exception ignored){}
        }
        if(!fallback.isEmpty()&&!result.contains(fallback)&&result.size()<MAX_COUNT)result.add(0,fallback);
        return result;
    }
    synchronized boolean clear() {
        boolean success=true;
        for(File f:records())if(!f.delete())success=false;
        fallback="";
        return success;
    }
    synchronized String latest() {
        prune();
        File[] files=records();
        if(files.length>0) {
            try { return new String(Files.readAllBytes(files[files.length-1].toPath()), StandardCharsets.UTF_8); }
            catch(Exception ignored) { }
        }
        return fallback;
    }
}
