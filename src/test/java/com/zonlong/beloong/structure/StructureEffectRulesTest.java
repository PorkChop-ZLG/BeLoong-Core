package com.zonlong.beloong.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class StructureEffectRulesTest {
    private static EffectEntry entry(int strength, int duration) {
        // No game bootstrap required: ranking does not dereference the effect holder.
        return new EffectEntry(null, strength, duration, false, Optional.empty());
    }

    @Test void winnerIsOneCompleteEntry() {
        var strong = entry(4, 40);
        var weak = entry(1, 200);
        assertSame(strong, StructureEffectIndex.stronger(strong, weak));
        assertSame(strong, StructureEffectIndex.stronger(weak, strong));
        var longer = entry(4, 100);
        assertSame(longer, StructureEffectIndex.stronger(strong, longer));
        assertSame(longer, StructureEffectIndex.stronger(longer, entry(4, 100)));
        var infinite = entry(4, -1);
        assertSame(infinite, StructureEffectIndex.stronger(longer, infinite));
    }

    @Test void positionAndCollisionMustBothHit() {
        var hit = new StructureCandidates.Hit(null, new AABB(-16, -10, -1, 1, 11, 3));
        var collision = new AABB(-17, -10, -1, 2, 12, 4);
        assertTrue(hit.contains(new BlockPos(-16, -10, -1), collision));
        assertTrue(hit.contains(new BlockPos(0, 10, 2), collision));
        assertFalse(hit.contains(new BlockPos(-17, 0, 0), collision));
        assertFalse(hit.contains(new BlockPos(1, 10, 2), collision));
        assertFalse(hit.contains(new BlockPos(0, 11, 2), collision));
        assertFalse(hit.contains(BlockPos.ZERO, new AABB(1, 0, 0, 2, 1, 1)));
    }

    @Test void recheckIsBoundedAndStaggered() {
        for (long now : new long[]{0, 99, 100, 100_000}) {
            assertNotEquals(StructureCandidates.nextCheck(now, 1), StructureCandidates.nextCheck(now, 2));
            for (long key : new long[]{0, -1, Long.MIN_VALUE, Integer.MIN_VALUE, 101}) {
                long next = StructureCandidates.nextCheck(now, key);
                assertTrue(now < next && next <= now + 100);
                assertEquals(next + 100, StructureCandidates.nextCheck(next, key));
            }
        }
    }
}
