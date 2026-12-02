package com.arb.gptbrowserclient;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.*;
import java.security.KeyStore;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** Single owner-process worker: bounded latest-state queue, authenticated atomic records, no backup. */
final class RecoveryRouteStore {
    static final class Result {
        final String target;final boolean unavailable;final ReadingPosition position;
        Result(String target,boolean unavailable){this(target,unavailable,null);}
        Result(String target,boolean unavailable,ReadingPosition position){this.target=target;this.unavailable=unavailable;this.position=position;}
    }
    private static final String ALIAS="gbc-working-route-v1";
    private final AtomicFile file;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final DiagnosticHistory history;
    private final Runnable failure;
    // Main-thread scheduling only; worker owns disk/key/current. One pending value, not a callback queue.
    private boolean started,draining,pending,desiredKnown;
    private String desired,next;
    private ReadingPosition desiredPosition,nextPosition;
    private boolean nextHasPosition;
    private java.util.UUID nextSession;
    private RecoveryRoute current=RecoveryRoute.empty();
    private boolean blocked;
    RecoveryRouteStore(Context context,DiagnosticHistory history,Runnable failure){
        file=new AtomicFile(new File(context.getNoBackupFilesDir(),"working-route-v1.bin"));this.history=history;this.failure=failure;
    }
    void initial(Consumer<Result> callback){
        if(started)throw new IllegalStateException("Initial recovery already requested");
        started=true;
        worker.execute(()->{
            Result result;
            try{
                current=read();
                if(current.canClaim(System.currentTimeMillis())){
                    RecoveryRoute claimed=current.claim(System.currentTimeMillis());write(claimed);current=claimed;
                    result=new Result(claimed.target,false,claimed.position);
                }else result=new Result(null,current.target!=null);
            }catch(Exception invalid){blocked=true;result=new Result(null,true);}
            Result delivered=result;
            main.post(()->callback.accept(delivered));
        });
    }
    synchronized void offer(String route,java.util.UUID session){offer(route,null,false,session);}
    synchronized void position(String route,ReadingPosition position,java.util.UUID session){
        if(route==null||position==null||!desiredKnown||!route.equals(desired))return;
        offer(route,position,true,session);
    }
    private void offer(String route,ReadingPosition position,boolean hasPosition,java.util.UUID session){
        if(!started)return;
        if(route!=null&&!route.equals(BrowserPolicy.automaticRecoveryTarget(route)))route=null;
        if(BrowserPolicy.HOME.equals(route))route=null;
        if(route==null){position=null;hasPosition=false;}
        boolean sameRoute=desiredKnown&&Objects.equals(desired,route);
        if(sameRoute&&(!hasPosition||Objects.equals(desiredPosition,position)))return;
        if(!sameRoute)desiredPosition=null;
        if(hasPosition)desiredPosition=position;
        desiredKnown=true;desired=route;next=route;nextPosition=desiredPosition;nextHasPosition=desiredPosition!=null;nextSession=session;pending=true;
        if(!draining){draining=true;worker.execute(this::drain);}
    }
    private void drain(){
        while(true){
            String route;ReadingPosition position;boolean hasPosition;java.util.UUID session;
            synchronized(this){
                if(!pending){draining=false;return;}
                route=next;position=nextPosition;hasPosition=nextHasPosition;session=nextSession;pending=false;next=null;nextPosition=null;nextSession=null;nextHasPosition=false;
            }
            if(blocked)continue;
            try{
                RecoveryRoute updated=current.observe(route);if(hasPosition)updated=updated.withPosition(route,position);
                if(!current.same(updated)){
                    write(updated);current=updated;
                    history.note(route==null?DiagnosticEvent.Operation.DURABLE_ROUTE_CLEARED:DiagnosticEvent.Operation.DURABLE_ROUTE_SAVED,session);
                }
            }catch(Exception invalid){blocked=true;main.post(failure);}
        }
    }
    private boolean exists(){
        File base=file.getBaseFile();
        return base.exists()||new File(base.getPath()+".bak").exists()||new File(base.getPath()+".new").exists();
    }
    private SecretKey key(boolean create)throws Exception{
        KeyStore keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);
        java.security.Key existing=keys.getKey(ALIAS,null);
        if(existing instanceof SecretKey)return (SecretKey)existing;
        if(existing!=null||!create)throw new IOException("Checkpoint key unavailable");
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
    private RecoveryRoute read()throws Exception{
        if(!exists())return RecoveryRoute.empty();
        byte[] bytes;
        try(InputStream in=file.openRead()){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[256];int n;
            while((n=in.read(buffer))!=-1){if(out.size()+n>RecoveryRoute.MAX_BYTES)throw new IOException("Oversize checkpoint");out.write(buffer,0,n);}
            bytes=out.toByteArray();
        }
        return RecoveryRoute.open(bytes,key(false));
    }
    private void write(RecoveryRoute value)throws Exception{
        byte[] bytes=value.seal(key(!exists()));FileOutputStream out=null;
        try{out=file.startWrite();out.write(bytes);out.getFD().sync();file.finishWrite(out);out=null;}
        catch(Exception failure){if(out!=null)file.failWrite(out);throw failure;}
        if(!value.same(read()))throw new IOException("Checkpoint write not confirmed");
    }
}
