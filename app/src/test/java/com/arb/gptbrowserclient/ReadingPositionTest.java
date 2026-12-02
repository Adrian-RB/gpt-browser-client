package com.arb.gptbrowserclient;

import org.junit.Test;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import static org.junit.Assert.*;

public class ReadingPositionTest {
    private static final String CHAT="https://chatgpt.com/c/12345678-1234-1234-1234-123456789abc";
    private static final String OTHER="https://chatgpt.com/c/22345678-1234-1234-1234-123456789abc";
    private static ReadingPosition point(){return new ReadingPosition(370,1000,300,4,2,20);}
    @Test public void encryptedGeometrySurvivesClaimAndRoundTrip()throws Exception{
        KeyGenerator generator=KeyGenerator.getInstance("AES");generator.init(256);SecretKey key=generator.generateKey();
        RecoveryRoute record=RecoveryRoute.empty().observe(CHAT).withPosition(CHAT,point()).claim(1000);
        RecoveryRoute decoded=RecoveryRoute.open(record.seal(key),key);
        assertTrue(record.same(decoded));assertEquals(point(),decoded.position);assertFalse(decoded.canClaim(999999));
        assertEquals(point(),decoded.observe(CHAT).position);
        assertNull(decoded.observe(OTHER).position);assertNull(decoded.observe(null).position);
    }
    @Test public void geometryIsBoundedAndCannotCrossRoute(){
        RecoveryRoute r=RecoveryRoute.empty().observe(CHAT);assertNull(r.withPosition(OTHER,point()).position);
        for(int[] v:new int[][]{{-1,10,5,1,0,0},{20,10,5,1,0,0},{0,10,0,1,0,0},{0,10,5,1,1,0},{0,10000001,5,1,0,0}}){
            try{new ReadingPosition(v[0],v[1],v[2],v[3],v[4],v[5]);fail("Invalid geometry");}catch(IllegalArgumentException expected){}
        }
    }
    @Test public void readingClaimRequiresExactSettledRouteAndIsOneShot(){
        BrowserState s=new BrowserState();s.recovering=true;s.automaticRecovery=true;s.armPosition(CHAT,point());
        s.start();s.location(CHAT);assertNull(s.claimPosition(CHAT));s.stop(true);s.firstPaint();
        assertNull(s.claimPosition(OTHER));assertFalse(s.acceptPosition(CHAT,point()));
        assertEquals(point(),s.claimPosition(CHAT));assertNull(s.claimPosition(CHAT));assertFalse(s.completePosition(OTHER,true));
        assertTrue(s.completePosition(CHAT,true));assertTrue(s.positionRestored());assertEquals(point(),s.positionFor(CHAT));
        s.location(OTHER);assertNull(s.positionFor(CHAT));assertFalse(s.positionRestored());
    }
    @Test public void unclaimedOrFailedRestoreDoesNotReportSuccess(){
        BrowserState s=new BrowserState();s.recovering=true;s.armPosition(CHAT,point());s.start();s.location(CHAT);s.stop(true);s.firstPaint();
        assertFalse(s.completePosition(CHAT,true));assertNotNull(s.claimPosition(CHAT));assertTrue(s.completePosition(CHAT,false));
        assertFalse(s.positionRestored());assertFalse(s.positionPending());assertTrue(s.acceptPosition(CHAT,point()));
        s.kill();assertEquals(point(),s.positionFor(CHAT));assertNull(s.claimPosition(CHAT));
    }
    @Test public void timeoutStopsPendingWithoutClaimingSuccess(){
        BrowserState s=new BrowserState();s.recovering=true;s.armPosition(CHAT,point());s.start();s.location(CHAT);s.stop(true);s.firstPaint();
        assertTrue(s.armPositionTimeout());assertFalse(s.armPositionTimeout());assertFalse(s.expirePosition(OTHER));
        assertTrue(s.expirePosition(CHAT));assertFalse(s.positionPending());assertFalse(s.positionRestored());assertNull(s.claimPosition(CHAT));
        assertTrue(s.acceptPosition(CHAT,point()));
    }
}
