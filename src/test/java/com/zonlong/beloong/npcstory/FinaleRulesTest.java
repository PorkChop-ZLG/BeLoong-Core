package com.zonlong.beloong.npcstory;

import com.google.gson.JsonParser;
import com.zonlong.beloong.tutorial.TutorialDefinition;
import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FinaleRulesTest {
    @Test void alarmAndEpilogueUseDistinctChannelsAndRoundTripTheVisit() {
        var id = UUID.randomUUID();
        var alarm = new FinalePayload.AlarmRead(id);
        var ending = new FinalePayload.EpilogueClosed(id);
        assertEquals("beloong:alarm_read",alarm.type().id().toString());
        assertEquals("beloong:epilogue_closed",ending.type().id().toString());
        var buf = Unpooled.buffer();
        try {
            FinalePayload.AlarmRead.CODEC.encode(buf,alarm);
            FinalePayload.EpilogueClosed.CODEC.encode(buf,ending);
            assertEquals(alarm,FinalePayload.AlarmRead.CODEC.decode(buf));
            assertEquals(ending,FinalePayload.EpilogueClosed.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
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

    @Test void growthRequiresOnlyAnAdvancementAndFiniteTimeout() {
        String goal = """
            {"type":"growth","advancement":"beloong:beloong/young_dragon"}
            """;
        assertDoesNotThrow(() -> parse(goal,3600));
        assertThrows(IllegalArgumentException.class, () -> parse(goal,0));
        assertThrows(IllegalArgumentException.class, () -> parse(goal.replace("advancement","missing"),60));
    }

    @Test void curseReferencesAreResourceIds() {
        String goal = """
            {"type":"curse","ability":"dragonsurvival:qi_concentration","advancement":"beloong:beloong/dragon_curse"}
            """;
        assertDoesNotThrow(() -> parse(goal,0));
        assertThrows(net.minecraft.ResourceLocationException.class, () -> parse(goal.replace("qi_concentration","Bad ID"),0));
    }
}
