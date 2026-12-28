package com.zonlong.beloong.compat.legendarymonsters;

import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;
import static org.junit.jupiter.api.Assertions.*;

class WeaponUseStateTest {
    private static final WeaponUseState.SwordItem SWORD = new WeaponUseState.SwordItem() {};
    private static final WeaponUseState.ScytheItem SCYTHE = new WeaponUseState.ScytheItem() {};

    private static WeaponUseState start(Object item, InteractionHand hand) {
        return WeaponUseState.start(item, hand, false, 12, 4);
    }

    @Test void aFreshSwordNeverInheritsThePreviousParryOrAim() {
        var a = (WeaponUseState.Sword) start(SWORD, MAIN_HAND);
        a.ticks = 2;
        a.parried = true;
        a.endX = 100;
        var b = (WeaponUseState.Sword) start(SWORD, MAIN_HAND);
        assertEquals(0, b.ticks);
        assertFalse(b.parried);
        assertEquals(0, b.endX);
        b.ticks++;
        assertEquals(2, a.ticks);
        assertTrue(a.parried);
        assertEquals(100, a.endX);
    }

    @Test void scythesRetainIndependentStartAnglesAndTiming() {
        var a = (WeaponUseState.Scythe) start(SCYTHE, OFF_HAND);
        a.remaining = 2;
        a.grounded = true;
        var b = (WeaponUseState.Scythe) WeaponUseState.start(SCYTHE, OFF_HAND, false, 129, 38);
        assertEquals(12, a.yaw);
        assertEquals(4, a.pitch);
        assertEquals(129, b.yaw);
        assertEquals(38, b.pitch);
        assertEquals(20, b.remaining);
        assertFalse(b.grounded);
        assertEquals(2, a.remaining);
        assertTrue(a.grounded);
    }

    @Test void aSessionIsBoundToOneWeaponAndHand() {
        var a = start(SWORD, OFF_HAND);
        assertTrue(a.matches(SWORD, OFF_HAND));
        assertFalse(a.matches(SWORD, MAIN_HAND));
        assertFalse(a.matches(SCYTHE, OFF_HAND));
        assertNull(start(new Object(), MAIN_HAND));
        assertNull(WeaponUseState.start(SCYTHE, MAIN_HAND, true, 0, 0));
    }
}
