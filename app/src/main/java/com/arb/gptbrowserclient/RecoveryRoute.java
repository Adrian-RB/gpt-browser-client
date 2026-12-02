package com.arb.gptbrowserclient;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** A bounded route and numeric reading-position checkpoint. Never contains Gecko snapshots, form values or tokens. */
final class RecoveryRoute {
    static final int MAX_BYTES=1024;
    static final long COOLDOWN_MS=60000;
    private static final int VERSION=2, IV_BYTES=12;
    private static final byte[] AAD="GBC-recovery-route-v1".getBytes(StandardCharsets.US_ASCII);
    final String target; // null is an authenticated tombstone
    final boolean settled;
    final long lastAttempt;
    final ReadingPosition position;
    RecoveryRoute(String target,boolean settled,long lastAttempt){this(target,settled,lastAttempt,null);}
    RecoveryRoute(String target,boolean settled,long lastAttempt,ReadingPosition position){
        if(target!=null&&(BrowserPolicy.HOME.equals(target)||!target.equals(BrowserPolicy.automaticRecoveryTarget(target))))
            throw new IllegalArgumentException("Unsupported recovery target");
        if(lastAttempt<0||(target==null&&(!settled||lastAttempt!=0))||(!settled&&lastAttempt==0))
            throw new IllegalArgumentException("Invalid recovery state");
        if(target==null&&position!=null)throw new IllegalArgumentException("Geometry without route");
        this.target=target;this.settled=settled;this.lastAttempt=lastAttempt;this.position=position;
    }
    static RecoveryRoute empty(){return new RecoveryRoute(null,true,0);}
    RecoveryRoute observe(String candidate){
        if(candidate==null||BrowserPolicy.HOME.equals(candidate))return empty();
        return new RecoveryRoute(candidate,true,candidate.equals(target)?lastAttempt:0,candidate.equals(target)?position:null);
    }
    RecoveryRoute withPosition(String candidate,ReadingPosition p){return candidate!=null&&candidate.equals(target)?new RecoveryRoute(target,settled,lastAttempt,p):this;}
    boolean canClaim(long now){return target!=null&&settled&&now>0&&(lastAttempt==0||(now>=lastAttempt&&now-lastAttempt>=COOLDOWN_MS));}
    RecoveryRoute claim(long now){
        if(!canClaim(now))throw new IllegalStateException("Recovery not eligible");
        return new RecoveryRoute(target,false,now,position);
    }
    boolean same(RecoveryRoute other){return java.util.Objects.equals(target,other.target)&&settled==other.settled&&lastAttempt==other.lastAttempt&&java.util.Objects.equals(position,other.position);}
    byte[] seal(SecretKey key)throws GeneralSecurityException,IOException{
        ByteArrayOutputStream plain=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(plain)){
            out.writeInt(VERSION);out.writeUTF(target==null?"":target);out.writeBoolean(settled);out.writeLong(lastAttempt);out.writeBoolean(position!=null);if(position!=null)position.write(out);
        }
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key);cipher.updateAAD(AAD);
        byte[] iv=cipher.getIV();if(iv==null||iv.length!=IV_BYTES)throw new GeneralSecurityException("Invalid IV");
        byte[] encrypted=cipher.doFinal(plain.toByteArray());
        ByteArrayOutputStream result=new ByteArrayOutputStream();result.write(iv);result.write(encrypted);
        byte[] bytes=result.toByteArray();if(bytes.length>MAX_BYTES)throw new IOException("Oversize checkpoint");
        return bytes;
    }
    static RecoveryRoute open(byte[] bytes,SecretKey key)throws GeneralSecurityException,IOException{
        if(bytes.length<IV_BYTES+16||bytes.length>MAX_BYTES)throw new IOException("Invalid checkpoint length");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,bytes,0,IV_BYTES));cipher.updateAAD(AAD);
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(cipher.doFinal(bytes,IV_BYTES,bytes.length-IV_BYTES)))){
            int version=in.readInt();if(version!=1&&version!=VERSION)throw new IOException("Unsupported checkpoint version");
            String value=in.readUTF();boolean settled=in.readBoolean();long attempt=in.readLong();
            ReadingPosition position=version==VERSION&&in.readBoolean()?ReadingPosition.read(in):null;
            if(in.read()!=-1)throw new IOException("Unexpected checkpoint fields");
            try{return new RecoveryRoute(value.isEmpty()?null:value,settled,attempt,position);}
            catch(IllegalArgumentException invalid){throw new IOException("Invalid checkpoint values");}
        }
    }
}
