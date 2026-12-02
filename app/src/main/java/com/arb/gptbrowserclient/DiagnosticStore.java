package com.arb.gptbrowserclient;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Private, bounded, typed store. All methods called under the application history lock. */
final class DiagnosticStore {
    final File directory;
    private static final String ID="[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    DiagnosticStore(File directory){this.directory=directory;}
    static final class Snapshot{
        final List<DiagnosticReport> reports;final boolean complete;
        Snapshot(List<DiagnosticReport> reports,boolean complete){this.reports=reports;this.complete=complete;}
    }
    private boolean owned(String name){return name.matches(ID+"\\.(?:gbc|txt)")||name.matches(ID+"-[0-9]+\\.tmp");}
    private File[] records() throws IOException{
        if(Files.notExists(directory.toPath(),LinkOption.NOFOLLOW_LINKS))return new File[0];
        if(!Files.isDirectory(directory.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("Diagnostic store unavailable");
        File[] files=directory.listFiles((dir,name)->owned(name));
        if(files==null)throw new IOException("Diagnostic store unavailable");
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
        return files;
    }
    boolean write(DiagnosticReport report){
        Path temp=null;
        try{
            Files.createDirectories(directory.toPath());
            byte[] bytes=report.encode();
            Path target=directory.toPath().resolve(report.event.id+".gbc");
            temp=Files.createTempFile(directory.toPath(),report.event.id+"-",".tmp");
            try(FileOutputStream stream=new FileOutputStream(temp.toFile())){
                stream.write(bytes);stream.flush();stream.getFD().sync();
            }
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);temp=null;
            Files.setLastModifiedTime(target,java.nio.file.attribute.FileTime.fromMillis(report.event.time.toEpochMilli()));
            if(!Arrays.equals(bytes,Files.readAllBytes(target)))return false;
            Snapshot result=snapshot(System.currentTimeMillis());
            return result.complete&&result.reports.stream().anyMatch(x->x.event.id.equals(report.event.id));
        }catch(Exception failure){return false;}
        finally{if(temp!=null)try{Files.deleteIfExists(temp);}catch(IOException ignored){}}
    }
    Snapshot snapshot(long now){
        List<DiagnosticReport> result=new ArrayList<>();boolean complete=true;int count=0;long bytes=0;
        try{
            for(File file:records()){
                String name=file.getName();
                if(name.endsWith(".tmp")){
                    // A temporary write left by a dead process cannot be treated as committed.
                    if(!file.delete())complete=false;
                    continue;
                }
                long size=file.length(),timestamp=file.lastModified();
                if(!DiagnosticRetention.keep(timestamp,size,count,bytes,now)){
                    if(!file.delete())complete=false;
                    continue;
                }
                count++;bytes+=size;
                if(!name.endsWith(".gbc")||size>DiagnosticReport.MAX_RECORD_BYTES){complete=false;continue;}
                try{
                    if(!Files.isRegularFile(file.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid record");
                    byte[] raw=Files.readAllBytes(file.toPath());
                    DiagnosticReport report=DiagnosticReport.decode(raw);
                    if(!name.equals(report.event.id+".gbc")||!DiagnosticRetention.keep(report.event.time.toEpochMilli(),raw.length,0,0,now))
                        throw new IOException("Invalid record identity");
                    result.add(report);
                }catch(Exception invalid){complete=false;}
            }
        }catch(Exception unreadable){complete=false;}
        result.sort(Comparator.comparing((DiagnosticReport x)->x.event.time).reversed().thenComparing(x->x.event.id));
        return new Snapshot(result,complete);
    }
    boolean clear(){
        boolean success=true;
        try{
            for(File f:records())if(!f.delete())success=false;
            return success&&records().length==0;
        }catch(Exception failure){return false;}
    }
}
