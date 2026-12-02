package com.arb.gptbrowserclient;

import org.junit.Test;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import static org.junit.Assert.*;

public class RecoveryRouteTest {
    private static final String CHAT="https://chatgpt.com/c/12345678-1234-1234-1234-123456789abc";
    private static final String PROJECT="https://chatgpt.com/g/g-p-12345678123412341234123456789abc-demo/project";
    private static final String PROJECT_CHAT=PROJECT.substring(0,PROJECT.length()-7)+"c/12345678-1234-1234-1234-123456789abc";
    private static SecretKey key()throws Exception{KeyGenerator generator=KeyGenerator.getInstance("AES");generator.init(256);return generator.generateKey();}
    @Test public void supportedRoutesAndExactOriginOnly(){
        for(String target:new String[]{CHAT,PROJECT,PROJECT_CHAT})assertEquals(target,BrowserPolicy.automaticRecoveryTarget(target));
        for(String target:new String[]{CHAT+"?token=abc",CHAT+"#x",PROJECT+"/",PROJECT.replace("chatgpt.com","chatgpt.com.invalid"),
            PROJECT.replace("https://","http://"),"https://chatgpt.com/g/g-p-bad/project","https://chatgpt.com/auth/login",
            "https://chatgpt.com/share/12345678-1234-1234-1234-123456789abc","https://chatgpt.com/g/g-p-12345678123412341234123456789abc/../project"})
            assertNull(BrowserPolicy.automaticRecoveryTarget(target));
    }
    @Test public void sealedRecordRoundTripsWithRandomIvAndNoPlaintext()throws Exception{
        SecretKey key=key();RecoveryRoute route=RecoveryRoute.empty().observe(PROJECT_CHAT);
        byte[] first=route.seal(key),second=route.seal(key);
        assertFalse(java.util.Arrays.equals(first,second));assertTrue(route.same(RecoveryRoute.open(first,key)));
        assertFalse(new String(first,java.nio.charset.StandardCharsets.ISO_8859_1).contains("chatgpt.com"));
    }
    @Test public void rejectsTamperedWrongKeyTruncatedAndOversizeRecords()throws Exception{
        SecretKey key=key();byte[] bytes=RecoveryRoute.empty().observe(CHAT).seal(key);
        byte[] tampered=bytes.clone();tampered[tampered.length-1]^=1;
        for(byte[] invalid:new byte[][]{tampered,new byte[1],new byte[RecoveryRoute.MAX_BYTES+1]}){
            try{RecoveryRoute.open(invalid,key);fail("Accepted invalid record");}catch(java.security.GeneralSecurityException|java.io.IOException expected){}
        }
        try{RecoveryRoute.open(bytes,key());fail("Accepted wrong key");}catch(java.security.GeneralSecurityException expected){}
    }
    @Test public void claimPersistsBeforeRetryAndRequiresNewSettledEvidence()throws Exception{
        SecretKey key=key();RecoveryRoute claimed=RecoveryRoute.empty().observe(CHAT).claim(1000);
        RecoveryRoute restarted=RecoveryRoute.open(claimed.seal(key),key);
        assertFalse(restarted.canClaim(999999));assertEquals(CHAT,restarted.target);
        RecoveryRoute settled=restarted.observe(CHAT);
        assertFalse(settled.canClaim(999));assertFalse(settled.canClaim(60999));assertTrue(settled.canClaim(61000));
        assertTrue(settled.observe(PROJECT).canClaim(1001));
    }
    @Test public void tombstoneAndUnsupportedRouteNeverRestore()throws Exception{
        SecretKey key=key();RecoveryRoute cleared=RecoveryRoute.empty().observe(CHAT).observe(null);
        assertNull(RecoveryRoute.open(cleared.seal(key),key).target);assertFalse(cleared.canClaim(1000));
        assertNull(cleared.observe(BrowserPolicy.HOME).target);
        try{cleared.observe("https://chatgpt.com/auth/login");fail("Accepted authentication route");}catch(IllegalArgumentException expected){}
    }
    @Test public void checkpointRequiresSettledAndPaintedLiveSession(){
        BrowserState state=new BrowserState();state.start();state.location(CHAT);state.stop(true);
        assertNull(state.settledRoute());state.firstPaint();assertEquals(CHAT,state.settledRoute());
        state.location(PROJECT_CHAT);assertEquals(PROJECT_CHAT,state.settledRoute());
        state.start();state.location(CHAT);state.stop(false);state.firstPaint();assertNull(state.settledRoute());
        state.crash();assertNull(state.settledRoute());
    }
}
