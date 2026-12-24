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
