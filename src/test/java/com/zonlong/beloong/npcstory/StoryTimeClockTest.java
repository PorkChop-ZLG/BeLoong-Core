package com.zonlong.beloong.npcstory;

import com.google.gson.JsonParser;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static com.zonlong.beloong.npcstory.StoryTimeClock.*;
import static org.junit.jupiter.api.Assertions.*;

class StoryTimeClockTest {
    private static NpcScripts.Stage stage(int day, int value) {
        var s = new NpcScripts.Stage();
        s.environment = new StoryTimeData.Environment();
        var t = new StoryTimeData.Time();
        t.value = value;
        t.rate = 2;
        t.day = day;
        s.environment.time = t;
        return s;
    }

    private static CompoundTag start(int day, int time) {
        var book = new CompoundTag();
        resume(book,stage(day,time).environment.time);
        return book;
    }

    private static CompoundTag move(CompoundTag book, NpcScripts.Stage stage) {
        var next = new CompoundTag();
        carry(book,next,stage);
        if (moving(stage)) resume(next,stage.environment.time);
        return next;
    }

    @Test void advancesOnlyOnTicksAndClampsAtEachLimit() {
        var book = move(start(0,22500),stage(0,23500));
        for (int i=0; i<200; i++) tick(book);
        assertEquals(22900,read(book));
        for (int i=0; i<50; i++) resume(book,stage(0,23500).environment.time);
        var restored = book.copy();
        assertEquals(22900,read(restored));
        for (int i=0; i<300; i++) tick(restored);
        assertEquals(23500,read(restored));
        var saved = restored.copy();
        for (int i=0; i<600; i++) tick(restored);
        assertEquals(saved,restored);
        assertEquals(22900,read(book));
    }

    @Test void fastCutCarriesActualTimeAcrossMidnight() {
        var next = move(start(0,22900),stage(1,1500));
        assertEquals(22900,read(next));
        for (int i=0; i<549; i++) tick(next);
        assertEquals(23998,read(next));
        tick(next);
        assertEquals(24000,read(next));
        assertEquals(0,read(next)%DAY);
        assertEquals(25500,position(read(next),Integer.MAX_VALUE,25500));
        assertEquals(23001,position(23000,1,23001));
    }

    @Test void lowerCapNeverRewindsOrAddsAnExtraDay() {
        var next = move(start(1,6000),stage(1,4000));
        tick(next);
        assertEquals(30000,read(next));
        resume(next,stage(1,7000).environment.time);
        tick(next);
        assertEquals(30002,read(next));
    }

    @Test void migrationUsesFormerDailyTargetOnlyOnce() {
        var time = stage(1,1500).environment.time;
        time.legacy_value = 1000;
        var book = new CompoundTag();
        resume(book,time);
        assertEquals(25000,read(book));
        tick(book);
        resume(book.copy(),time);
        assertEquals(25002,read(book));
        var direct = new CompoundTag();
        direct.putBoolean("restore",true);
        resume(direct,time);
        assertEquals(25500,read(direct));
    }

    @Test void sleepHoldsEntryThenHandsOffToSecondMorning() {
        var sleep = new NpcScripts.Stage();
        sleep.cg_time_cues = List.of(new StoryTimeData.CgCue());
        var book = move(start(1,12725),sleep);
        assertEquals(36725,read(book));
        tick(book);
        assertEquals(36725,read(book));
        book.putBoolean("cgDone",true);
        assertEquals(49000,read(move(book,stage(2,1000))));
        var old = new CompoundTag();
        var line = new NpcScripts.Line();
        line.stages = List.of(stage(1,14500),sleep);
        restoreHold(line,sleep,old);
        assertEquals(38500,read(old));
    }

    @Test void fastSleepSkipsPassedNightCues() {
        var cues = List.of(cue(60,18000),cue(180,22500),cue(260,1000));
        assertEquals(cues,StoryTime.remainingCues(cues,38500));
        assertEquals(cues.subList(1,3),StoryTime.remainingCues(cues,21000));
        assertEquals(cues.subList(2,3),StoryTime.remainingCues(cues,23500));
    }

    private static StoryTimePayload.Cue cue(int tick,int value) {
        return new StoryTimePayload.Cue("",tick,new StoryTimePayload.Target(value,-2,0));
    }

    private static void parse(String json) {
        StoryTimeData.normalize(JsonParser.parseString(json).getAsJsonObject(), StoryTimeData.Time.class,"clock");
    }

    @Test void validatesModeAndRelativeDay() {
        assertDoesNotThrow(() -> parse("{\"value\":1500,\"rate\":2,\"day\":1}"));
        assertDoesNotThrow(() -> parse("{\"value\":\"real\",\"transition\":20}"));
        for (String extra : List.of("\"rate\":0","\"rate\":3","\"rate\":2,\"day\":-1",
                "\"day\":1","\"rate\":2,\"day\":999999","\"rate\":2,\"transition\":1",
                "\"rate\":2,\"legacy_value\":24000")) {
            assertThrows(IllegalArgumentException.class,() -> parse("{\"value\":1500,"+extra+"}"));
        }
        assertThrows(IllegalArgumentException.class,() -> parse("{\"value\":\"real\",\"rate\":2}"));
    }
}
