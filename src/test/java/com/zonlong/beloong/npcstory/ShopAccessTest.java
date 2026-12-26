package com.zonlong.beloong.npcstory;

import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShopAccessTest {
    private static final String FINISH = "beloong:beloong/finish_beginner_tutorial";
    private static final String SKIP = "beloong:beloong/skip_beginner_tutorial";

    @Test void eitherLegacyEndingQualifiesWithoutAStoryBookmark() {
        assertTrue(StoryTutorial.needsShopUnlock(false, Set.of(FINISH)::contains));
        assertTrue(StoryTutorial.needsShopUnlock(false, Set.of(SKIP)::contains));
        assertTrue(StoryTutorial.needsShopUnlock(false, Set.of(FINISH, SKIP)::contains));
    }

    @Test void unfinishedTutorialDoesNotQualify() {
        assertFalse(StoryTutorial.needsShopUnlock(false, id -> false));
        assertFalse(StoryTutorial.needsShopUnlock(false, Set.of("beloong:npc/root", "beloong:npc/1_0")::contains));
    }

    @Test void subsequentLoginSkipsAdvancementQueries() {
        assertFalse(StoryTutorial.needsShopUnlock(true, id -> fail("Unexpected query: " + id)));
    }
}
