package com.zonlong.beloong.compat.legendarymonsters;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CriticalStrikeContextTest {
    private final CriticalStrikeContext<Object, Object> player = new CriticalStrikeContext<>();
    private final Object victim = new String("victim");
    private final Object source = new String("source");

    @Test void onlyTheOriginalMainHitCanConsumeTheRoll() {
        var otherPlayer = new CriticalStrikeContext<Object, Object>();
        assertFalse(player.consume(victim, source));
        assertFalse(player.during(victim, source, true, () -> {
            assertFalse(otherPlayer.consume(victim, source));
            assertFalse(player.consume(new String("victim"), source));
            assertFalse(player.consume(victim, new String("source")));
            assertTrue(player.consume(victim, source));
            assertFalse(player.consume(victim, source));
            return false; // 完全格挡或弹反不撤回本次判定
        }));
        assertFalse(player.consume(victim, source));
        assertTrue(player.during(victim, source, true, () -> player.consume(victim, source)));
    }

    @Test void nestedHitsMaskThenRestoreTheOuterStrike() {
        assertTrue(player.during(victim, source, true, () -> {
            assertFalse(player.during(victim, source, false, () -> player.consume(victim, source)));
            Object other = new Object();
            assertTrue(player.during(other, source, true, () -> {
                assertFalse(player.consume(victim, source));
                return player.consume(other, source);
            }));
            return player.consume(victim, source);
        }));
    }

    @Test void exceptionAndEarlyReturnCannotLeakTheStrike() {
        assertThrows(IllegalStateException.class, () -> player.during(victim, source, true, () -> {
            throw new IllegalStateException();
        }));
        assertFalse(player.consume(victim, source));
        assertTrue(player.during(victim, source, true, () -> true));
        assertFalse(player.consume(victim, source));
    }
}
