package com.arb.gptbrowserclient;

import java.io.*;
import java.util.Objects;

/** Numeric geometry only. No page text, identifiers, selectors or form data. */
final class ReadingPosition {
    static final int MAX_PIXEL=10000000,MAX_TURNS=10000;
    final int top,extent,viewport,count,anchor,offset;
    ReadingPosition(int top,int extent,int viewport,int count,int anchor,int offset){
        if(top<0||extent<0||extent>MAX_PIXEL||top>extent||viewport<1||viewport>MAX_PIXEL||
            count<1||count>MAX_TURNS||anchor<0||anchor>=count||offset < -MAX_PIXEL||offset>MAX_PIXEL)
            throw new IllegalArgumentException("Invalid reading geometry");
        this.top=top;this.extent=extent;this.viewport=viewport;this.count=count;this.anchor=anchor;this.offset=offset;
    }
    void write(DataOutputStream out)throws IOException{
        out.writeInt(top);out.writeInt(extent);out.writeInt(viewport);out.writeInt(count);out.writeInt(anchor);out.writeInt(offset);
    }
    static ReadingPosition read(DataInputStream in)throws IOException{
        try{return new ReadingPosition(in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readInt(),in.readInt());}
        catch(IllegalArgumentException invalid){throw new IOException("Invalid reading geometry");}
    }
    @Override public boolean equals(Object other){
        if(!(other instanceof ReadingPosition))return false;ReadingPosition p=(ReadingPosition)other;
        return top==p.top&&extent==p.extent&&viewport==p.viewport&&count==p.count&&anchor==p.anchor&&offset==p.offset;
    }
    @Override public int hashCode(){return Objects.hash(top,extent,viewport,count,anchor,offset);}
}
