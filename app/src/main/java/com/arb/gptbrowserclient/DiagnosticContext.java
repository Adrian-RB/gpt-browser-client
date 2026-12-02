package com.arb.gptbrowserclient;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Debug;
import java.io.*;
import java.time.Instant;
import java.util.*;

/** Optional typed v3 evidence. No process names, raw URLs, account content or arbitrary strings. */
final class DiagnosticContext {
    static final class Mark {
        final Instant time; final UUID session;
        Mark(Instant time,UUID session){this.time=Objects.requireNonNull(time);this.session=session;}
        String label(DiagnosticEvent.Operation operation){return time+" "+operation.name()+" [session="+(session==null?"Unavailable":session)+"]";}
    }
    static final class Memory {
        final Instant time;
        final long available,total,threshold,heapUsed,heapMax,pssKiB;
        final int low,importance;
        Memory(Instant time,long available,long total,long threshold,long heapUsed,long heapMax,long pssKiB,int low,int importance){
            this.time=Objects.requireNonNull(time);
            if(available < -1||total < -1||threshold < -1||heapUsed < -1||heapMax < -1||pssKiB < -1||low < -1||low > 1||importance < -1)
                throw new IllegalArgumentException("Invalid memory evidence");
            this.available=available;this.total=total;this.threshold=threshold;this.heapUsed=heapUsed;this.heapMax=heapMax;this.pssKiB=pssKiB;
            this.low=low;this.importance=importance;
        }
        static Memory observe(Context context,boolean pss){
            long available=-1,total=-1,threshold=-1,heapUsed=-1,heapMax=-1,pssKiB=-1;
            int low=-1,importance=-1;
            try{
                ActivityManager manager=context.getSystemService(ActivityManager.class);
                if(manager!=null){
                    ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();manager.getMemoryInfo(info);
                    available=info.availMem;total=info.totalMem;threshold=info.threshold;low=info.lowMemory?1:0;
                }
            }catch(RuntimeException ignored){}
            try{
                Runtime runtime=Runtime.getRuntime();heapUsed=runtime.totalMemory()-runtime.freeMemory();heapMax=runtime.maxMemory();
            }catch(RuntimeException ignored){}
            try{ActivityManager.RunningAppProcessInfo process=new ActivityManager.RunningAppProcessInfo();
                ActivityManager.getMyMemoryState(process);importance=process.importance>0?process.importance:-1;
            }catch(RuntimeException ignored){}
            if(pss)try{long value=Debug.getPss();if(value>0)pssKiB=value;}catch(RuntimeException ignored){}
            return new Memory(Instant.now(),available,total,threshold,heapUsed,heapMax,pssKiB,low,importance);
        }
        String label(){return time+"; available bytes="+number(available)+"; total bytes="+number(total)+"; low-memory threshold bytes="+number(threshold)
            +"; system low-memory flag="+(low<0?"Unavailable":low==1?"true":"false")+"; main Java heap used bytes="+number(heapUsed)
            +"; main Java heap max bytes="+number(heapMax)+"; main PSS KiB="+number(pssKiB)+"; main importance="+number(importance);}
        void write(DataOutputStream out)throws IOException{
            out.writeLong(time.toEpochMilli());out.writeLong(available);out.writeLong(total);out.writeLong(threshold);
            out.writeLong(heapUsed);out.writeLong(heapMax);out.writeLong(pssKiB);out.writeInt(low);out.writeInt(importance);
        }
        static Memory read(DataInputStream in)throws IOException{return new Memory(Instant.ofEpochMilli(in.readLong()),in.readLong(),in.readLong(),in.readLong(),in.readLong(),in.readLong(),in.readLong(),in.readInt(),in.readInt());}
    }
    static final class Exit {
        final Instant time;final boolean main;final int reason,status,importance;final long pssKiB,rssKiB;
        Exit(Instant time,boolean main,int reason,int status,int importance,long pssKiB,long rssKiB){
            this.time=Objects.requireNonNull(time);this.main=main;this.reason=reason;this.status=status;
            if(reason<0||importance< -1||pssKiB< -1||rssKiB< -1)throw new IllegalArgumentException("Invalid exit evidence");
            this.importance=importance;this.pssKiB=pssKiB;this.rssKiB=rssKiB;
        }
        String label(){return "OS exit UTC="+time+"; role="+(main?"main":"non-main package process")+"; reason code="+reason
            +"; status="+status+"; importance="+number(importance)+"; last PSS KiB="+number(pssKiB)+"; last RSS KiB="+number(rssKiB)
            +"; earlier build and exact callback correlation unavailable";}
        void write(DataOutputStream out)throws IOException{
            out.writeLong(time.toEpochMilli());out.writeBoolean(main);out.writeInt(reason);out.writeInt(status);out.writeInt(importance);out.writeLong(pssKiB);out.writeLong(rssKiB);
        }
        static Exit read(DataInputStream in)throws IOException{return new Exit(Instant.ofEpochMilli(in.readLong()),in.readBoolean(),in.readInt(),in.readInt(),in.readInt(),in.readLong(),in.readLong());}
    }
    final List<Mark> marks;final Memory background,current;final int trimLevel;final Instant trimTime;final Exit exit;
    DiagnosticContext(List<Mark> marks,Memory background,Memory current,int trimLevel,Instant trimTime,Exit exit){
        if(marks.size()>20||trimLevel< -1||(trimLevel<0)!=(trimTime==null))throw new IllegalArgumentException("Invalid context");
        this.marks=Collections.unmodifiableList(new ArrayList<>(marks));this.background=background;this.current=current;
        this.trimLevel=trimLevel;this.trimTime=trimTime;this.exit=exit;
    }
    static String number(long v){return v<0?"Unavailable":Long.toString(v);}
    String label(){
        return "Last background sample (main process): "+(background==null?"Unavailable":background.label())
            +"\nCurrent sample (main process, not killed child): "+(current==null?"Unavailable":current.label())
            +"\nLast Android trim callback: "+(trimTime==null?"Unavailable":trimTime+"; level="+trimLevel)
            +"\nHistorical process exit: "+(exit==null?"Unavailable":exit.label());
    }
    void write(DataOutputStream out)throws IOException{
        out.writeInt(marks.size());
        for(Mark mark:marks){
            out.writeLong(mark.time.toEpochMilli());out.writeBoolean(mark.session!=null);
            if(mark.session!=null){out.writeLong(mark.session.getMostSignificantBits());out.writeLong(mark.session.getLeastSignificantBits());}
        }
        out.writeBoolean(background!=null);if(background!=null)background.write(out);
        out.writeBoolean(current!=null);if(current!=null)current.write(out);
        out.writeInt(trimLevel);if(trimTime!=null)out.writeLong(trimTime.toEpochMilli());
        out.writeBoolean(exit!=null);if(exit!=null)exit.write(out);
    }
    static DiagnosticContext read(DataInputStream in)throws IOException{
        int n=in.readInt();if(n<0||n>20)throw new IOException("Invalid context");
        List<Mark> marks=new ArrayList<>();for(int i=0;i<n;i++){
            Instant time=Instant.ofEpochMilli(in.readLong());UUID session=in.readBoolean()?new UUID(in.readLong(),in.readLong()):null;
            marks.add(new Mark(time,session));
        }
        Memory background=in.readBoolean()?Memory.read(in):null,current=in.readBoolean()?Memory.read(in):null;
        int trim=in.readInt();Instant time=trim>=0?Instant.ofEpochMilli(in.readLong()):null;
        Exit exit=in.readBoolean()?Exit.read(in):null;
        return new DiagnosticContext(marks,background,current,trim,time,exit);
    }
}
