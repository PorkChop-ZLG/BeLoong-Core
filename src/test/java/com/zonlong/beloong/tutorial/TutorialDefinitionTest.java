package com.zonlong.beloong.tutorial;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class TutorialDefinitionTest {
    private static final String GLIDE = """
            {"guide":"glide","mode":"guide","goal":{"type":"dragon_gliding"},"steps":[
            {"id":"flight","target":"flight","text":"test.flight","keys":["toggle"]},
            {"id":"glide","target":"glide","text":"test.glide","keys":["sprint","forward"]}]}
            """;
    private static final ResourceLocation ID = ResourceLocation.parse("test:lesson");

    private static TutorialDefinition parse(String json) {
        JsonElement value = JsonParser.parseString(json);
        return TutorialDefinition.parse(Map.of(ID,value)).get(ID);
    }

    @Test void rejectsUnknownGoalAndDuplicateStep() {
        assertThrows(IllegalArgumentException.class, () -> parse(GLIDE.replace("dragon_gliding","unknown")));
        assertThrows(IllegalArgumentException.class, () -> parse(GLIDE.replace("glide","flight")));
        assertThrows(IllegalArgumentException.class, () -> parse(GLIDE.replace("forward","forward\",\"three")));
    }

    @Test void skillSnapshotsAndSlotBounds() {
        String json = GLIDE.replace("{\"type\":\"dragon_gliding\"}", """
                {"type":"ability_slot","slot":1,"ability":"dragonsurvival:iss_jade3"}
                """);
        var lesson = parse(json);
        assertEquals(1, lesson.goal().slot());
        for (int bad : new int[]{-1, 4}) {
            assertThrows(IllegalArgumentException.class, () -> parse(json.replace(":1,",":"+bad+",")));
        }
        var packet = new TutorialPayload(UUID.randomUUID(), "sword_slot", 0, 0, lesson.steps(),
                lesson.goal().ability(), lesson.goal().slot());
        var buf = Unpooled.buffer();
        try {
            TutorialPayload.CODEC.encode(buf,packet);
            assertEquals(packet,TutorialPayload.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test void treasureChecksAllAxes() {
        String json = GLIDE.replace("{\"type\":\"dragon_gliding\"}", """
                {"type":"treasure_rest","bounds":[25,64,228,38,68,241]}
                """);
        var g = parse(json).goal();
        assertTrue(g.contains(31.5,65.5,235.25));
        assertFalse(g.contains(-31,65,234));
        assertFalse(g.contains(31,65,172));
        assertFalse(g.contains(31,69,234));
        assertThrows(IllegalArgumentException.class, () -> parse(json.replace("38,68", "24,68")));
        assertThrows(IllegalArgumentException.class, () -> parse(json.replace("68,241", "68")));
    }

    @Test void snapshotAndWindowRoundTrip() {
        var lesson = parse(GLIDE);
        var id = UUID.randomUUID();
        var snapshot = new TutorialPayload(id,lesson.guide(),3,1,lesson.steps());
        var close = new TutorialPayload.Window(id,false,12);
        var buffer = Unpooled.buffer();
        try {
            TutorialPayload.CODEC.encode(buffer,snapshot);
            TutorialPayload.Window.CODEC.encode(buffer,close);
            assertEquals(snapshot,TutorialPayload.CODEC.decode(buffer));
            assertEquals(close,TutorialPayload.Window.CODEC.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test void ownerResetDoesNotDuplicateRewards() {
        var state = new CompoundTag();
        var receipts = new CompoundTag();
        receipts.putBoolean("sold",true);
        var lesson = new TutorialRuntime.Session(UUID.randomUUID(),"test:lesson","test:dimension",state,receipts);
        state.putBoolean("lessonDone",true);
        state.putInt("elapsed",2400);
        lesson.hide(true);
        assertTrue(lesson.done());
        assertTrue(lesson.hidden());
        lesson.reset();
        assertFalse(lesson.done());
        assertFalse(lesson.hidden());
        assertEquals(0,state.getInt("elapsed"));
        assertTrue(lesson.receipts().getBoolean("sold"));
    }
}
