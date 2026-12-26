package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.tutorial.TutorialDefinition.Trade;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShopAccessTest {
    private static final String FINISH = "beloong:beloong/finish_beginner_tutorial";
    private static final String SKIP = "beloong:beloong/skip_beginner_tutorial";
    private static final List<Trade> BUY = List.of(new Trade("buy","wood",6),new Trade("buy","iron",1));
    private static final List<Trade> SELL = List.of(new Trade("sell","shield",1));

    @Test void partialEarlyOrderSurvivesReloadAndRequiresOnlyTheRemainder() {
        var original = new CompoundTag();
        StoryTutorial.creditRow(BUY,SELL,original,"buy","wood",4);
        var f = original.copy();
        int[] cart = new int[2];
        assertTrue(StoryTutorial.allowRow(BUY,SELL,f,cart,"buy","wood",2));
        assertFalse(StoryTutorial.allowRow(BUY,SELL,f,cart,"buy","wood",1));
        assertTrue(StoryTutorial.allowRow(BUY,SELL,f,cart,"buy","iron",1));
        assertFalse(StoryTutorial.allowRow(BUY,SELL,f,cart,"buy","iron",Integer.MAX_VALUE));
        assertEquals(4,f.getInt("qty0"));
        StoryTutorial.creditRow(BUY,SELL,f,"buy","wood",2);
        assertFalse(f.getBoolean("purchased"));
        StoryTutorial.creditRow(BUY,SELL,f,"buy","iron",1);
        assertTrue(f.getBoolean("purchased"));
        assertFalse(original.getBoolean("purchased"));
    }

    @Test void earlySaleAndLargeOrdersDoNotBypassCraftOrRejection() {
        var f = new CompoundTag();
        assertTrue(StoryTutorial.allowRow(BUY,SELL,f,new int[2],"sell","shield",1));
        assertFalse(f.getBoolean("sold"));
        StoryTutorial.creditRow(BUY,SELL,f,"sell","shield",1);
        assertTrue(f.getBoolean("sold"));
        assertFalse(f.getBoolean("purchased"));
        StoryTutorial.creditRow(BUY,SELL,f,"buy","wood",5);
        StoryTutorial.creditRow(BUY,SELL,f,"buy","wood",Integer.MAX_VALUE);
        StoryTutorial.creditRow(BUY,SELL,f,"buy","iron",32);
        assertEquals(6,f.getInt("qty0"));
        assertEquals(1,f.getInt("qty1"));
        assertTrue(f.getBoolean("purchased"));
        assertTrue(f.getBoolean("sold"));
        assertFalse(f.getBoolean("crafted"));
        assertFalse(f.getBoolean("rejected"));
    }

    @Test void wrongCategoryMerchantAndNonPositiveRowsAreIgnored() {
        var f = new CompoundTag();
        StoryTutorial.creditRow(BUY,SELL,f,"buy","shield",1);
        StoryTutorial.creditRow(BUY,SELL,f,"other","wood",6);
        StoryTutorial.creditRow(BUY,SELL,f,"buy","iron",-1);
        StoryTutorial.creditRow(BUY,SELL,f,"sell","shield",0);
        assertTrue(f.isEmpty());
        assertFalse(StoryTutorial.allowRow(BUY,SELL,f,new int[2],"sell","other",1));
        assertFalse(StoryTutorial.allowRow(BUY,List.of(),f,new int[2],"sell","shield",1));
    }

    @Test void oldCompletedPurchaseAndSubsequentSaleRemainIndependent() {
        var f = new CompoundTag();
        f.putBoolean("purchased",true);
        f.putBoolean("rejected",true);
        StoryTutorial.creditRow(BUY,SELL,f,"sell","shield",1);
        StoryTutorial.creditRow(BUY,SELL,f,"buy","wood",6);
        assertTrue(f.getBoolean("sold"));
        assertTrue(f.getBoolean("rejected"));
        assertFalse(f.contains("qty0"));
    }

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
