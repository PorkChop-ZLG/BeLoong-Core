package com.zonlong.beloong.npcstory;

import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static com.zonlong.beloong.npcstory.NpcScripts.PrologueBinding;
import static com.zonlong.beloong.npcstory.StoryProgress.finishedPrologue;
import static org.junit.jupiter.api.Assertions.*;

class PrologueVisibilityTest {
    private static final String CHAPTER = "test:chapter";

    private static NpcScripts.Line prologue() {
        var line = new NpcScripts.Line();
        line.prologue = true;
        line.start = "beloong:npc/root";
        return line;
    }

    @Test void onlyMarkedStoryBindsItsActualKey() {
        var other = new NpcScripts.Line();
        other.start = "beloong:npc/root";
        assertNull(PrologueBinding.from(Map.of("test:other", other)));
        var binding = PrologueBinding.from(Map.of("test:other", other, CHAPTER, prologue()));
        assertEquals(ResourceLocation.parse(other.start), binding.start());
        assertEquals(CHAPTER, binding.name());
        assertNull(PrologueBinding.from(Map.of()));
    }

    @Test void duplicatePrologueStillRejectsTheBatch() {
        assertThrows(IllegalArgumentException.class,
                () -> PrologueBinding.from(Map.of(CHAPTER, prologue(), "test:second", prologue())));
    }

    @Test void missingBookmarkDoesNotCreateOrCompleteAStory() {
        assertFalse(finishedPrologue(null, CHAPTER));
        var stories = new CompoundTag();
        assertFalse(finishedPrologue(stories, CHAPTER));
        assertTrue(stories.isEmpty());
        stories.put(CHAPTER, new CompoundTag());
        assertFalse(finishedPrologue(stories, CHAPTER));
        assertTrue(stories.getCompound(CHAPTER).isEmpty());
    }

    @Test void readsOnlyTheCurrentStageOfTheBoundStory() {
        var stories = new CompoundTag();
        var unrelated = new CompoundTag();
        unrelated.putString("stage", "done");
        stories.put("beloong:prologue", unrelated);
        var book = new CompoundTag();
        stories.put(CHAPTER, book);
        book.putString("stage", "meet");
        assertFalse(finishedPrologue(stories, CHAPTER));
        book.putString("stage", "done");
        assertTrue(finishedPrologue(stories, CHAPTER));
        book.putString("stage", "opening");
        assertFalse(finishedPrologue(stories, CHAPTER));
    }
}
