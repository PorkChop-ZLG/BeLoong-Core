package com.zonlong.beloong.npcstory;

import com.google.gson.JsonParser;
import com.zonlong.beloong.tutorial.TutorialDefinition;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FinaleRulesTest {
    private static final String AETHER = "dragonsurvival:aether_dragon";

    @Test void anyStageFromYoungOnwardsSkipsTheMaterialCheck() {
        for (String age : new String[]{"young","adult","ancient","archean","progenitor"})
            assertTrue(FinaleRules.grown(AETHER,"dragonsurvival:aether_" + age), age);
        assertFalse(FinaleRules.grown(AETHER,"dragonsurvival:aether_newborn"));
        assertFalse(FinaleRules.grown(AETHER,"another:aether_young"));
        assertFalse(FinaleRules.grown("other:dragon","dragonsurvival:aether_young"));
    }

    @Test void foldWingsAtTheActualStoppingPointButNotAtWatchHeight() {
        // Reproduced on the template: the waypoint is one block above the ground.
        assertTrue(FinaleRules.canLand(-.40755,2.24458,.17929));
        assertTrue(FinaleRules.canLand(0,2.5,0));
        assertTrue(FinaleRules.canLand(0,0,0));
        assertFalse(FinaleRules.canLand(0,15,0));
        assertFalse(FinaleRules.canLand(3,1,0));
    }

    private static void parse(String goal, int ticks) {
        var file = JsonParser.parseString("""
            {"mode":"guide","guide":"test","goal":%s,"timeout":%d,
             "steps":[{"id":"first","text":"test","target":"test","keys":[]}]}
            """.formatted(goal,ticks));
        TutorialDefinition.parse(Map.of(ResourceLocation.parse("beloong:test"),file));
    }

    @Test void growthHasTwoDistinctMaterialsAndFiniteTimeout() {
        String goal = """
            {"type":"growth","items":["test:bone","test:heart"]}
            """;
        assertDoesNotThrow(() -> parse(goal,3600));
        assertThrows(IllegalArgumentException.class, () -> parse(goal,0));
        assertThrows(IllegalArgumentException.class, () -> parse(goal.replace("heart","bone"),60));
    }

    @Test void curseReferencesAreResourceIds() {
        String goal = """
            {"type":"curse","ability":"dragonsurvival:qi_concentration","advancement":"beloong:beloong/dragon_curse"}
            """;
        assertDoesNotThrow(() -> parse(goal,0));
        assertThrows(net.minecraft.ResourceLocationException.class, () -> parse(goal.replace("qi_concentration","Bad ID"),0));
    }
}
