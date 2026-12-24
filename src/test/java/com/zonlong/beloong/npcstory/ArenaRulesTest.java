package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.tutorial.TutorialDefinition;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ArenaRulesTest {
    @Test void onlyActualLethalDamageIsLimited() {
        assertEquals(2f, ArenaRules.nonlethalDamage(2f, 20f, 0f));
        assertEquals(19f, ArenaRules.nonlethalDamage(42f, 20f, 0f));
        assertEquals(0f, ArenaRules.nonlethalDamage(8f, .5f, 0f));
        // Absorption is consumed after LivingDamageEvent.Pre in Player.actuallyHurt.
        assertEquals(6f, ArenaRules.nonlethalDamage(48f, 3f, 4f));
        assertEquals(2f, ArenaRules.nonlethalDamage(2f, 1f, 4f));
    }

    @Test void waitForAdvancementBeforeReplayingTheFailure() {
        var rules = new ArenaRules();
        assertFalse(rules.retryReady(600));
        rules.markDeath(100);
        rules.markDeath(101);
        assertFalse(rules.retryReady(119));
        assertTrue(rules.retryReady(120));
        assertTrue(rules.retryReady(121));
    }

    @Test void arenaBoundsIncludeTheLimitRegardlessOfSign() {
        double[] bounds = {-18, 63, 178, 18, 80, 221};
        var goal = new TutorialDefinition.Goal("arena_combat", null, null, "dragonsurvival:breeze_breath",
                null, null, "beloong:pig", "minecraft:pig", new double[]{0, 64, 200}, bounds, 40, "retry", false);
        assertTrue(goal.contains(-18, 63, 178));
        assertTrue(goal.contains(18, 80, 221));
        assertFalse(goal.contains(0, 64, 150));
        assertFalse(goal.contains(18.1, 65, 203.5));
        assertFalse(goal.contains(-18.1, 65, 203.5));
    }
}
