package com.arb.gptbrowserclient;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;

/** Two bounded private interruption markers. Never store URLs, destinations or file contents. */
final class PendingOperations {
    enum Slot {
        FILE("pending-file.gbc",DiagnosticEvent.Kind.FILE_INTERRUPTED),
        EXPORT("pending-export.gbc",DiagnosticEvent.Kind.EXPORT_FAILED);
        final String filename;final DiagnosticEvent.Kind failure;
        Slot(String filename,DiagnosticEvent.Kind failure){this.filename=filename;this.failure=failure;}
    }
    private final Path directory;
    PendingOperations(File directory){this.directory=directory.toPath();}
    boolean begin(Slot slot,DiagnosticReport report){
        Path file=directory.resolve(slot.filename),temp=directory.resolve(slot.filename+".tmp");
        try{
            if(report.event.kind!=slot.failure)return false;
            Files.createDirectories(directory);
            if(!Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return false;
            Files.deleteIfExists(temp);
            byte[] bytes=report.encode();
            try(FileOutputStream out=new FileOutputStream(temp.toFile())){out.write(bytes);out.flush();out.getFD().sync();}
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE);
            DiagnosticReport restored=read(slot);
            return restored!=null&&restored.event.id.equals(report.event.id)&&Arrays.equals(bytes,restored.encode());
        }catch(Exception failure){return false;}
        finally{try{Files.deleteIfExists(temp);}catch(IOException ignored){}}
    }
    DiagnosticReport read(Slot slot)throws IOException{
        Path file=directory.resolve(slot.filename);
        if(Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return null;
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>DiagnosticReport.MAX_RECORD_BYTES)throw new IOException("Invalid pending marker");
        DiagnosticReport report=DiagnosticReport.decode(Files.readAllBytes(file));
        if(report.event.kind!=slot.failure)throw new IOException("Invalid pending operation");
        return report;
    }
    boolean finish(Slot slot,DiagnosticReport expected){
        if(expected==null)return true;
        try{
            DiagnosticReport current=read(slot);
            if(current==null)return true;
            if(!current.event.id.equals(expected.event.id))return false;
            Path file=directory.resolve(slot.filename);Files.delete(file);
            return Files.notExists(file,LinkOption.NOFOLLOW_LINKS);
        }catch(Exception failure){return false;}
    }
}
