package com.zonlong.beloong.compat.fdbosses;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JumpArcTest {
    @Test
    void vanillaProgenitorBootsAndBoost() {
        for (double speed : new double[]{.42, .96, 1.36, 1.65}) {
            var jump = new JumpArc(0, 0, speed, .08, false);
            double y = 0, v = speed;
            for (int tick = 0; (y += v) > 0; tick++, v = (v - .08) * .98) {
                assertTrue(jump.allows(tick, y, false));
                assertTrue(jump.allows(tick, y, true));
            }
        }
    }

    @Test
    void pendingNeedsActualRiseWithinTwoTicks() {
        var arc = new JumpArc(0, 10, 1, .08, false);
        assertFalse(arc.allows(0, 10, false));
        assertFalse(arc.allows(2, 9, true));
        assertFalse(arc.allows(3, 11, false));
        assertTrue(arc.ended());
    }

    @Test
    void absoluteLimits() {
        var normal = new JumpArc(0, 0, .96, .08, false);
        assertTrue(normal.allows(0, .96, true));
        assertTrue(normal.allows(39, -25, true));
        assertFalse(normal.allows(40, -26, true));
        var high = new JumpArc(0, 0, 3, .04, false);
        assertTrue(high.allows(0, 3, false));
        high.doubleJump(20, 34, 3, .04);
        assertTrue(high.allows(21, 37, false));
        high.knockUp(58, 42, 2, .08);
        assertTrue(high.allows(59, 44, false));
        assertFalse(high.allows(60, 45, false));
    }

    @Test
    void onlyOneDoubleJumpAndNoPhantomExtension() {
        var arc = new JumpArc(0, 0, .96, .08, false);
        assertTrue(arc.allows(0, .96, true));
        arc.doubleJump(10, 5, 1.36, .08);
        assertFalse(arc.allows(10, 5, true));
        assertTrue(arc.allows(11, 6.36, true));
        assertTrue(arc.allows(24, 15, true));
        arc.doubleJump(24, 15, 2, .08);
        for (int t = 25; t <= 27; t++) arc.allows(t, 18 + t - 25, true);
        assertTrue(arc.ended());
    }

    @Test
    void knockUpWinsBeforeOrAfterJumpAndCannotBeOverwritten() {
        for (boolean first : new boolean[]{false, true}) {
            var arc = new JumpArc(0, 0, 1.5, .08, first);
            if (!first) {
                assertTrue(arc.allows(0, 1, true));
                arc.knockUp(0, 1, 1.5, .08);
            }
            assertFalse(arc.allows(1, 2.5, true));
            arc.doubleJump(1, 2.5, 1.5, .08);
            assertFalse(arc.allows(2, 3.7, true));
            assertTrue(arc.allows(2, 3.7, false));
        }
    }

    @Test
    void repeatedChecksDoNotAdvanceStrikesAndFlightDoesNotRecover() {
        var arc = new JumpArc(0, 0, .96, .08, false);
        for (int t = 0; t < 2; t++) {
            for (int i = 0; i < 8; i++) assertTrue(arc.allows(t, 7, false));
        }
        assertFalse(arc.allows(2, 7, true));
        assertFalse(arc.allows(3, 3, true));
    }

    @Test
    void hoverEvenBelowCeilingExpires() {
        var arc = new JumpArc(0, 0, 1.36, .08, false);
        for (int t = 0; t < 25; t++) arc.allows(t, 1, true);
        assertTrue(arc.ended());
    }
}
