package com.zonlong.beloong.dialogue;

import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AdvancementCacheTest {
    private final UUID first = UUID.randomUUID(), second = UUID.randomUUID();
    private final ResourceLocation id = ResourceLocation.parse("beloong:beloong/young_dragon");
    private final AdvancementCache<Boolean> cache = new AdvancementCache<>(2,20);

    @Test void discardExpiredRolledBackAndInvalidatedResults() {
        cache.put(first,id,false,10);
        assertEquals(false,cache.get(first,id,29));
        assertNull(cache.get(first,id,30));
        cache.put(first,id,true,50);
        assertNull(cache.get(first,id,4));
        cache.put(first,id,false,5);
        cache.put(second,id,true,5);
        cache.invalidate(first);
        assertNull(cache.get(first,id,6));
        assertTrue(cache.get(second,id,6));
        cache.clear();
        assertNull(cache.get(second,id,6));
    }

    @Test void repeatedPutDoesNotEvictAndOverflowRemovesLeastRecentlyReadPlayer() {
        cache.put(first,id,false,10);
        cache.put(second,id,true,11);
        cache.put(first,id,true,12);
        assertTrue(cache.get(second,id,12));
        assertTrue(cache.get(first,id,12));
        cache.put(UUID.randomUUID(),id,false,13);
        assertNull(cache.get(second,id,13));
        assertTrue(cache.get(first,id,13));
    }
}
