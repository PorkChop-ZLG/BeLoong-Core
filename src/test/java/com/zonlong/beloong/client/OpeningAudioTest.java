package com.zonlong.beloong.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OpeningAudioTest {
    private static final String TRACK = """
            [{"id":"beloong:echo","start":12360,"volume":0.0585,"pitch":0.96,
              "end":16360,"fadeIn":570,"fadeOut":840},
             {"id":"beloong:wind","start":0,"end":5400,"fadeIn":250,"fadeOut":200},
             {"id":"beloong:beat","start":600},{"id":"beloong:beat","start":2000}]
            """;

    private static OpeningAudio track() {
        return new OpeningAudio(OpeningAudio.parse(JsonParser.parseString(TRACK), 15500));
    }

    @Test void oldTimelinesAreSilentAndBadCuesAreIsolated() {
        assertTrue(OpeningAudio.parse(null, 10500).isEmpty());
        var cues = OpeningAudio.parse(JsonParser.parseString("""
                [null,{"id":"bad id"},{"id":"beloong:bad","pitch":0},
                 {"id":"beloong:ok"},{"id":"beloong:bad","start":2000,"end":2001,"fadeOut":50}]
                """), 15500);
        assertEquals(List.of("beloong:ok"), cues.stream().map(OpeningAudio.Cue::id).toList());
    }

    @Test void clockAdvancesOncePerCueIncludingRepeatedIds() {
        var audio = track();
        List<OpeningAudio.Cue> heard = new ArrayList<>();
        for (long time : new long[]{0, 0, 599, 647, 647, 2000, 2000, 12359, 12360, 15500, 60000})
            audio.advance(time, heard::add);
        assertEquals(List.of(0, 600, 2000, 12360), heard.stream().map(OpeningAudio.Cue::start).toList());
    }

    @Test void skippingNeverPlaysTheRemainderOrReplaysExpiredCues() {
        var audio = track();
        audio.advance(600, cue -> {});
        audio.skip();
        audio.advance(15500, cue -> fail(cue.id()));
        track().advance(5400, cue -> assertNotEquals("beloong:wind", cue.id()));
    }

    @Test void echoCanFadeAcrossTheContinuePrompt() {
        var cue = OpeningAudio.parse(JsonParser.parseString(TRACK), 15500).getLast();
        assertEquals(0f, cue.gain(12360));
        assertEquals(.0585f, cue.gain(12930));
        assertEquals(.0585f, cue.gain(15500));
        assertEquals(.02925f, cue.gain(15940), .00001f);
        assertEquals(0f, cue.gain(16360));
    }
}
