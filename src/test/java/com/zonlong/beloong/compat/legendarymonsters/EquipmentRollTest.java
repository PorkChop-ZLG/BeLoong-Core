package com.zonlong.beloong.compat.legendarymonsters;

import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class EquipmentRollTest {
    @Test void spikyShieldReflectsExactlyHalfOfTheRolls() {
        assertTrue(LegendaryShieldEffects.reflects(49));
        assertFalse(LegendaryShieldEffects.reflects(50));
        assertEquals(50, IntStream.range(0, 100).filter(LegendaryShieldEffects::reflects).count());
    }

    @Test void shieldRequiresPositiveAcceptedBlock() {
        assertTrue(LegendaryShieldEffects.successfulBlock(false, true, 0.25F));
        assertFalse(LegendaryShieldEffects.successfulBlock(true, true, 4F));
        assertFalse(LegendaryShieldEffects.successfulBlock(false, false, 4F));
        assertFalse(LegendaryShieldEffects.successfulBlock(false, true, 0F));
        assertFalse(LegendaryShieldEffects.successfulBlock(false, true, Float.NaN));
    }
}
