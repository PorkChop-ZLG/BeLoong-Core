package com.zonlong.beloong.perf;

import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DragonSoulData;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DragonSoulSnapshotTest {
    private static DragonSoulData soul(int hue, int level, double scale) {
        CompoundTag skin = new CompoundTag();
        skin.putInt("hue", hue);
        CompoundTag dragon = new CompoundTag();
        dragon.put("skin", skin);
        CompoundTag magic = new CompoundTag();
        magic.putInt("level", level);
        return new DragonSoulData(dragon, magic, scale);
    }

    @Test void ignoresMissingEmptyAndAlreadySharedValues() {
        var value = soul(7, 2, 1);
        assertFalse(DragonSoulSnapshot.needsComparison(null, value));
        assertFalse(DragonSoulSnapshot.needsComparison(value, null));
        assertFalse(DragonSoulSnapshot.needsComparison(DragonSoulData.EMPTY, value));
        assertFalse(DragonSoulSnapshot.needsComparison(value, DragonSoulData.EMPTY));
        assertFalse(DragonSoulSnapshot.needsComparison(value, value));
    }

    @Test void distinctReferencesAlwaysRequireTheFullStackComparison() {
        var value = soul(7, 2, 1);
        var equal = soul(7, 2, 1);
        assertNotSame(value, equal);
        assertEquals(value, equal);
        assertTrue(DragonSoulSnapshot.needsComparison(value, equal));
        for (var other : new DragonSoulData[]{soul(8, 2, 1), soul(7, 3, 1), soul(7, 2, 2)}) {
            assertNotEquals(value, other);
            assertTrue(DragonSoulSnapshot.needsComparison(value, other));
        }
    }
}
