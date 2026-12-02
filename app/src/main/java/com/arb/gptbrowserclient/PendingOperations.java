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
    /** Confirmed invalid content, distinct from unreadable storage or an unexpected file type. */
    static final class InvalidMarker extends IOException {
        InvalidMarker(){super("Invalid pending marker content");}
    }
    DiagnosticReport read(Slot slot)throws IOException{
        Path file=directory.resolve(slot.filename);
        if(Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return null;
        java.nio.file.attribute.BasicFileAttributes attributes=
            Files.readAttributes(file,java.nio.file.attribute.BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
        if(!attributes.isRegularFile())throw new IOException("Unexpected marker file type");
        if(attributes.size()>DiagnosticReport.MAX_RECORD_BYTES)throw new InvalidMarker();
        byte[] bytes=Files.readAllBytes(file); // Private directory, single process; startup runs before any operations.
        DiagnosticReport report;
        try{report=DiagnosticReport.decode(bytes);}catch(IOException invalid){throw new InvalidMarker();}
        if(report.event.kind!=slot.failure)throw new InvalidMarker();
        return report;
    }
    /** Startup only, before workers/pickers can exist. Never repair a valid or merely unreadable marker.
     * Preserve a durable sanitized notice before removing only the confirmed invalid private record.
     */
    boolean repairInvalidAtStartup(Slot slot,java.util.function.BooleanSupplier persistNotice){
        try{
            try{read(slot);return false;}catch(InvalidMarker confirmed){}
            if(!persistNotice.getAsBoolean())return false;
            // Recheck validity before deletion; do not remove a valid replacement or unknown file type.
            try{read(slot);return false;}catch(InvalidMarker confirmed){}
            Path file=directory.resolve(slot.filename);
            Files.delete(file);
            return Files.notExists(file,LinkOption.NOFOLLOW_LINKS);
        }catch(Exception failure){return false;}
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
