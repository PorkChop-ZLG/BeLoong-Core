package com.zonlong.beloong.npcstory;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrialSummonTest {
    @Test
    void confirmAndRetryUseGameTimeNotInvocationCount() {
        for (long start : new long[]{123,8249}) {
            for (int offset=0; offset<5; offset++) {
                var summon = new TrialSummon(start);
                assertEquals(0,summon.poll(start));
                int flashes = 0;
                long tick = start + offset;
                for (; !summon.due(tick); tick+=5) {
                    if (summon.poll(tick) == TrialSummon.FLASH) flashes++;
                    assertEquals(-1,summon.poll(tick));
                }
                assertEquals(start + 60 + offset,tick);
                assertEquals(1,flashes);
                assertEquals(-1,summon.poll(tick));
            }
        }
    }

    @Test
    void noCatchUpBurstOrLateFlash() {
        var summon = new TrialSummon(500);
        assertEquals(-1,summon.poll(499));
        assertEquals(3,summon.poll(515));
        assertEquals(TrialSummon.FLASH,summon.poll(559));
        assertTrue(summon.due(560));
        assertEquals(-1,summon.poll(560));
        for (int i=4; i<TrialSummon.FLASH; i++)
            assertTrue(TrialSummon.radius(i) < TrialSummon.radius(i-1));
    }

    @Test
    void readyAndRetryCannotSubmitEachOthersOutcome() {
        var stage = new NpcScripts.Stage();
        stage.result="retry_trial";
        stage.trial=new NpcScripts.Trial();
        stage.trial.ready_result="ready_trial";
        var choice = new NpcScripts.Choice();
        assertFalse(NpcScripts.validOutcome(stage,choice));
        choice.trial_phase="ready";
        choice.result="ready_trial";
        assertTrue(NpcScripts.validOutcome(stage,choice));
        choice.result="retry_trial";
        assertFalse(NpcScripts.validOutcome(stage,choice));
        choice.trial_phase="retry";
        assertTrue(NpcScripts.validOutcome(stage,choice));
        choice.result="ready_trial";
        assertFalse(NpcScripts.validOutcome(stage,choice));
        stage.trial=null;
        assertFalse(NpcScripts.validOutcome(stage,choice));
    }

    @Test
    void reloadIndexesLiveStagesWithoutAcceptingDuplicatesOrDone() {
        var line = new NpcScripts.Line();
        var ready = new NpcScripts.Stage();
        ready.id="golem_trial";
        line.stages=List.of(ready);
        line.indexStages();
        assertSame(ready,line.at(ready.id));
        assertNull(line.at("done"));
        assertNull(line.at(null));
        line.stages=List.of(ready,ready);
        assertThrows(IllegalArgumentException.class,line::indexStages);
    }
}
