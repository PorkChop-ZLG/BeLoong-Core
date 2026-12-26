package com.zonlong.beloong.entity;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static com.zonlong.beloong.entity.PlayerProtection.*;
import static org.junit.jupiter.api.Assertions.*;

class PlayerProtectionTest {
    private final UUID visit = UUID.randomUUID();
    private final CompoundTag data = new CompoundTag();

    @Test void deathStartsExactlyFifteenSecondsAndIgnoresLateEpilogueReads() {
        transfer(new CompoundTag(),data,100,true);
        assertTrue(active(data,100));
        assertEquals(Notice.NONE,update(data,101,visit,false));
        assertEquals(Notice.NONE,update(data,119,null,false));
        assertEquals(Notice.RESPAWN_START,update(data,120,null,false));
        assertEquals(Notice.NONE,update(data,121,null,false));
        assertTrue(active(data,399));
        assertFalse(active(data,400));
        assertEquals(Notice.RESPAWN_END,update(data,400,null,false));
        assertTrue(data.isEmpty());
    }

    @Test void deathReplacesThePrologueAndAttackEndsOnlyTheNewProtection() {
        var dead = new CompoundTag();
        start(dead,visit,0,false);
        transfer(dead,data,10,true);
        assertFalse(active(data,310));
        assertEquals(Notice.RESPAWN_END,update(data,12,null,true));
        assertFalse(active(data,13));
        assertEquals(Notice.NONE,update(data,30,null,false));
        assertEquals(Notice.NONE,update(data,310,null,false));
    }

    @Test void dimensionClonePreservesPrologueDeadlineAndPendingCaption() {
        start(data,visit,0,false);
        var moved = new CompoundTag();
        transfer(data,moved,200,false);
        assertEquals(Notice.START,update(moved,250,visit,false));
        assertTrue(active(moved,1199));
        assertFalse(active(moved,1200));
        assertEquals(Notice.END,update(moved,1200,null,false));
    }

    @Test void dimensionCloneAndRelogKeepOnlyRemainingRespawnTime() {
        transfer(new CompoundTag(),data,100,true);
        assertEquals(Notice.RESPAWN_START,update(data,120,null,false));
        var moved = new CompoundTag();
        transfer(data.copy(),moved,200,false);
        assertEquals(Notice.NONE,update(moved,201,null,false));
        assertTrue(active(moved,399));
        assertEquals(Notice.RESPAWN_END,update(moved,400,null,false));
        assertFalse(active(moved,401));
    }

    @Test void returningFromEndNeverGrantsOrRestoresExpiredProtection() {
        transfer(new CompoundTag(),data,0,false);
        assertTrue(data.isEmpty());
        var old = new CompoundTag();
        transfer(new CompoundTag(),old,50,true);
        transfer(old,data,350,false);
        assertTrue(data.isEmpty());
    }

    @Test void unprotectedPlayerCannotStartProtectionBySendingARead() {
        assertEquals(Notice.NONE,update(data,100,visit,false));
        assertFalse(active(data,100));
        assertTrue(data.isEmpty());
    }

    @Test void normalExitProtectsImmediatelyAndAcknowledgingDoesNotRenewIt() {
        start(data,visit,100,false);
        assertTrue(active(data,100));
        assertEquals(Notice.NONE,update(data,350,UUID.randomUUID(),false));
        assertEquals(Notice.START,update(data,351,visit,false));
        assertEquals(Notice.NONE,update(data,352,visit,false));
        assertEquals(Notice.NONE,update(data,460,null,false));
        assertTrue(active(data,1299));
        assertFalse(active(data,1300));
        assertEquals(Notice.END,update(data,1300,null,false));
        assertEquals(Notice.NONE,update(data,1301,null,false));
        assertTrue(data.isEmpty());
    }

    @Test void skipDoesNotNeedAnEpilogue() {
        start(data,visit,20,true);
        assertEquals(Notice.NONE,update(data,21,visit,false));
        assertEquals(Notice.NONE,update(data,59,null,false));
        assertEquals(Notice.START,update(data,60,null,false));
        assertEquals(Notice.NONE,update(data,61,null,false));
        assertFalse(active(data,1220));
    }

    @Test void legacyClientGetsATimedNoticeAndDelayedReadersStillSeeIt() {
        start(data,visit,0,false);
        assertEquals(Notice.NONE,update(data,359,null,false));
        assertEquals(Notice.START,update(data,360,null,false));
        assertEquals(Notice.NONE,update(data,361,null,false));
        assertEquals(Notice.NONE,update(data.copy(),362,visit,false));
        assertEquals(Notice.START,update(data,600,visit,false));
        assertEquals(Notice.NONE,update(data,601,visit,false));
        assertFalse(active(data,1200));
    }

    @Test void attackingCancelsBothProtectionAndPendingMessages() {
        start(data,visit,10,true);
        assertEquals(Notice.END,update(data,11,null,true));
        assertFalse(active(data,12));
        assertEquals(Notice.NONE,update(data,12,null,true));
        assertEquals(Notice.NONE,update(data,50,null,false));
        assertEquals(Notice.NONE,update(data,1210,null,false));
    }

    @Test void reconnectUsesOriginalDeadlineAndDropsExpiredNotices() {
        start(data,visit,80,false);
        var reloaded = data.copy();
        assertTrue(active(reloaded,1279));
        assertFalse(active(reloaded,1280));
        assertEquals(Notice.NONE,update(reloaded,2000,visit,false));
        assertTrue(reloaded.isEmpty());
    }
}
