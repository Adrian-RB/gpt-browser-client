package com.arb.gptbrowserclient;

import java.io.*;
import java.time.Instant;
import java.util.*;

/** Typed record, schema-aligned fields and a readable projection. Persist only validated inputs. */
final class DiagnosticReport {
    static final int MAX_RECORD_BYTES=32768;
    private static final int MAGIC=0x47424332, CONTEXT_MAGIC=0x47424333;
    final DiagnosticEvent event;
    final String version,revision,engine,variant;
    final int api;
    final List<DiagnosticEvent.Operation> operations;
    final DiagnosticContext context;
    DiagnosticReport(DiagnosticEvent event,String version,String revision,String engine,String variant,int api,List<DiagnosticEvent.Operation> operations){
        this(event,version,revision,engine,variant,api,operations,null);
    }
    DiagnosticReport(DiagnosticEvent event,String version,String revision,String engine,String variant,int api,List<DiagnosticEvent.Operation> operations,DiagnosticContext context){
        this.event=Objects.requireNonNull(event);
        this.version=version!=null&&version.matches("[0-9]{1,5}\\.[0-9]{1,5}\\.[0-9]{1,5}(?:-dev)?")?version:"Unavailable";
        this.revision=revision!=null&&revision.matches("[0-9a-f]{40}")?revision:"Unavailable";
        this.engine=engine!=null&&engine.matches("[0-9]{1,4}\\.[0-9]{1,2}(?:\\.[0-9]{1,14})?")?engine:"Unavailable";
        this.variant=variant!=null&&variant.matches("(?:arm64|x64)-(?:debug|release)")?variant:"Unavailable";
        this.api=api>=1&&api<=1000?api:0;
        this.operations=Collections.unmodifiableList(new ArrayList<>(operations.subList(Math.max(0,operations.size()-20),operations.size())));
        if(context!=null&&context.marks.size()!=this.operations.size())throw new IllegalArgumentException("Operation/context count mismatch");
        this.context=context;
    }
    private static String code(Integer v){return v==null?"Unavailable":v.toString();}
    Map<String,Object> structured(){
        Map<String,Object> m=new LinkedHashMap<>();
        m.put("schemaVersion",1);m.put("app","GPT Browser Client");m.put("version",version);m.put("variant",variant);m.put("revision",revision);
        m.put("timestamp",event.time.toString());m.put("occurrenceId",event.id);m.put("correlationId",null);m.put("errorId",event.kind.code);
        m.put("severity",event.severity());m.put("component",event.component());m.put("operation",event.kind.title);
        m.put("description",event.kind.title+". "+event.kind.actual);m.put("expected","Requested operation completes safely.");
        m.put("actual",event.kind.actual);m.put("localState",event.kind.local);m.put("remoteState",event.kind.remote);
        m.put("environment","Android API "+(api==0?"Unavailable":api)+"; GeckoView "+engine+(context==null?"":"; "+context.label()));
        m.put("exceptionType",event.exception.label());
        m.put("systemMessage",event.safeMessage.label+"; Engine error code: "+code(event.engineCode)+"; Engine error category: "+code(event.engineCategory));
        m.put("httpStatus",event.httpStatus);m.put("providerResponse","Unavailable; raw provider content omitted");
        List<String> causes=new ArrayList<>();for(DiagnosticEvent.ExceptionType c:event.causes)causes.add(c.label());m.put("causeChain",causes);
        List<String> frames=new ArrayList<>();for(DiagnosticEvent.Frame f:event.frames)frames.add(f.name);m.put("stackFrames",frames);
        List<String> events=new ArrayList<>();for(int i=0;i<operations.size();i++)events.add(context==null?operations.get(i).name():context.marks.get(i).label(operations.get(i)));m.put("events",events);
        m.put("retry",event.kind.retry);m.put("retryCount",null);m.put("recovery",event.kind.recovery);
        m.put("omissions",Arrays.asList("Raw exception messages, URLs, credentials, paths and page contents omitted.",
            "Unrecognized exception types and non-allowlisted stack frames omitted.",
            "Correlation ID, provider response and retry count unavailable; HTTP status only when provided by engine; no private traffic interception.",
            "Operation history may be unavailable after process death; cause and stack evidence may be incomplete."));
        return m;
    }
    String text(){
        Map<String,Object> m=structured();
        return "GPT Browser Client diagnostic\nReport format: "+(context==null?"GBC-text-v2":"GBC-text-v3")+"\nSchema version: 1\nVersion: "+version+"\nSource: "+revision+
            "\nVariant: "+variant+"\nAndroid API: "+(api==0?"Unavailable":api)+"\nGeckoView: "+engine+"\nEvent: "+event.id+
            "\nUTC: "+event.time+"\nCode: "+event.kind.code+"\nSeverity: "+event.severity()+"\nComponent: "+event.component()+
            "\nOperation: "+event.kind.title+"\nExpected: "+m.get("expected")+"\nActual: "+event.kind.actual+
            "\nLocal state: "+event.kind.local+"\nRemote state: "+event.kind.remote+"\nRetry: "+event.kind.retry+
            "\nException type: "+m.get("exceptionType")+"\nEngine error code: "+code(event.engineCode)+"\nEngine error category: "+code(event.engineCategory)+
            "\nSystem message: "+event.safeMessage.label+"\nCorrelation ID: Unavailable\nHTTP status: "+code(event.httpStatus)+"\nProvider response: Unavailable\nRetry count: Unavailable"+
            "\nCause chain: "+m.get("causeChain")+"\nStack frames: "+m.get("stackFrames")+"\nOperation history: "+m.get("events")+
            (context==null?"":"\n"+context.label())+"\nRecovery: "+event.kind.recovery+"\nPrivacy: "+String.join(" ",(List<String>)m.get("omissions"));
    }
    byte[] encode() throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeInt(context==null?MAGIC:CONTEXT_MAGIC);out.writeUTF(event.kind.name());out.writeUTF(event.id);out.writeUTF(event.time.toString());
            nullable(out,event.engineCode);nullable(out,event.engineCategory);nullable(out,event.httpStatus);out.writeUTF(event.exception.name());out.writeUTF(event.safeMessage.name());
            enums(out,event.causes);enums(out,event.frames);out.writeUTF(version);out.writeUTF(revision);out.writeUTF(engine);out.writeUTF(variant);
            out.writeInt(api);enums(out,operations);if(context!=null)context.write(out);
        }
        byte[] result=bytes.toByteArray();if(result.length>MAX_RECORD_BYTES)throw new IOException("Record too large");return result;
    }
    static DiagnosticReport decode(byte[] bytes) throws IOException{
        if(bytes.length>MAX_RECORD_BYTES)throw new IOException("Record too large");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes))){
            int magic=in.readInt();if(magic!=MAGIC&&magic!=CONTEXT_MAGIC)throw new IOException("Unknown record format");
            DiagnosticEvent.Kind kind=DiagnosticEvent.Kind.valueOf(in.readUTF());String id=in.readUTF();Instant time=Instant.parse(in.readUTF());
            Integer code=nullable(in),category=nullable(in),httpStatus=nullable(in);
            DiagnosticEvent.ExceptionType exception=DiagnosticEvent.ExceptionType.valueOf(in.readUTF());
            DiagnosticEvent.SafeMessage message=DiagnosticEvent.SafeMessage.valueOf(in.readUTF());
            List<DiagnosticEvent.ExceptionType> causes=enums(in,DiagnosticEvent.ExceptionType.class,8);
            List<DiagnosticEvent.Frame> frames=enums(in,DiagnosticEvent.Frame.class,32);
            DiagnosticEvent e=new DiagnosticEvent(kind,code,category,httpStatus,id,time,exception,message,causes,frames);
            String version=in.readUTF(),revision=in.readUTF(),engine=in.readUTF(),variant=in.readUTF();int api=in.readInt();
            List<DiagnosticEvent.Operation> operations=enums(in,DiagnosticEvent.Operation.class,20);
            DiagnosticContext context=magic==CONTEXT_MAGIC?DiagnosticContext.read(in):null;
            DiagnosticReport result=new DiagnosticReport(e,version,revision,engine,variant,api,operations,context);
            if(in.read()!=-1||!Arrays.equals(bytes,result.encode()))throw new IOException("Invalid record");
            return result;
        }catch(RuntimeException invalid){throw new IOException("Invalid record");}
    }
    private static void nullable(DataOutputStream out,Integer v)throws IOException{out.writeBoolean(v!=null);if(v!=null)out.writeInt(v);}
    private static Integer nullable(DataInputStream in)throws IOException{return in.readBoolean()?in.readInt():null;}
    private static void enums(DataOutputStream out,List<? extends Enum<?>> list)throws IOException{
        out.writeInt(list.size());for(Enum<?> v:list)out.writeUTF(v.name());
    }
    private static <E extends Enum<E>> List<E> enums(DataInputStream in,Class<E> cls,int limit)throws IOException{
        int n=in.readInt();if(n<0||n>limit)throw new IOException("Invalid list");
        List<E> values=new ArrayList<>();for(int i=0;i<n;i++)values.add(Enum.valueOf(cls,in.readUTF()));return values;
    }
}
