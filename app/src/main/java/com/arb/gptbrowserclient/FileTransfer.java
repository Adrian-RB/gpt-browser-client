package com.arb.gptbrowserclient;

import java.io.*;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.regex.*;

/** Only owner-approved destination metadata; never used in diagnostics. */
final class FileTransfer {
    static String mime(String header){
        String candidate=header==null?"":header.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
        return candidate.matches("[a-z0-9!#$&^_.+-]{1,64}/[a-z0-9!#$&^_.+-]{1,64}")?candidate:"application/octet-stream";
    }
    static String name(String disposition,String mime){
        String candidate="";
        if(disposition!=null&&disposition.length()<=4096){
            Matcher m=Pattern.compile("(?:^|;)\\s*filename\\s*=\\s*(?:\"([^\"]*)\"|([^;]*))",Pattern.CASE_INSENSITIVE).matcher(disposition);
            if(m.find())candidate=m.group(1)!=null?m.group(1):m.group(2).trim();
        }
        if(candidate.matches("[A-Za-z0-9][A-Za-z0-9 _.-]{0,79}")&&!candidate.endsWith(".")&&!candidate.contains(".."))return candidate;
        switch(mime){
            case "application/pdf":return "chatgpt-download.pdf";
            case "image/png":return "chatgpt-download.png";
            case "image/jpeg":return "chatgpt-download.jpg";
            case "text/plain":return "chatgpt-download.txt";
            case "text/csv":return "chatgpt-download.csv";
            case "application/zip":return "chatgpt-download.zip";
            case "application/json":return "chatgpt-download.json";
            default:return "chatgpt-download";
        }
    }
    static void transfer(InputStream in,OutputStream out,BooleanSupplier cancelled)throws IOException{
        try(InputStream source=in;OutputStream destination=out){
            if(destination==null)throw new IOException("Output stream unavailable");
            byte[] buffer=new byte[32768];int n;
            while(true){
                if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Transfer interrupted");
                n=source.read(buffer);
                if(cancelled.getAsBoolean())throw new InterruptedIOException("Transfer interrupted");
                if(n==-1)break;
                destination.write(buffer,0,n);
            }
            destination.flush();
        }
    }
}
