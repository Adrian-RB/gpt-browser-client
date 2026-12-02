package com.arb.gptbrowserclient;

/** Shared count, byte and age boundaries for persisted and displayed history. */
final class DiagnosticRetention {
    static final long MAX_AGE=30L*24*60*60*1000;
    static final long MAX_BYTES=10L*1024*1024;
    static final int MAX_COUNT=500;
    private DiagnosticRetention(){}
    static boolean keep(long timestamp,long size,int count,long retainedBytes,long now){
        return timestamp>=now-MAX_AGE && timestamp<=now && size>=0 && size<=MAX_BYTES
            && count>=0 && count<MAX_COUNT && retainedBytes>=0 && retainedBytes<=MAX_BYTES-size;
    }
}
