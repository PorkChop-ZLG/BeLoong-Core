package com.zonlong.beloong.client;

import com.zonlong.beloong.Config.BreathQuality;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BreathParticlesTest {
    @Test
    void perPacketCapsKeepYoungDragonCounts() {
        int[] expected = {100, 60, 40, 24, 12};
        for (BreathQuality quality : BreathQuality.values()) {
            assertEquals(expected[quality.ordinal()], Math.min(100, quality.limit));
            assertEquals(12, Math.min(12, quality.limit));
        }
    }

    @Test
    void pathDistanceIncludesBothEndsAndClampsBehindCaster() {
        Vec3 start = new Vec3(20, 5, 10);
        Vec3 forward = new Vec3(0, 0, -1);
        assertEquals(0, BreathParticles.distanceToPath(new Vec3(20, 5, -20), start, forward, 36));
        assertEquals(5, BreathParticles.distanceToPath(new Vec3(23, 9, -1), start, forward, 36));
        assertEquals(10, BreathParticles.distanceToPath(new Vec3(20, 5, -36), start, forward, 36));
        assertEquals(40, BreathParticles.distanceToPath(new Vec3(20, 5, 50), start, forward, 36));
    }

    @Test
    void distanceScalingIsMonotoneAndNeverAddsParticles() {
        int[] expected = {40, 40, 30, 20, 10, 4};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], BreathParticles.scaleByDistance(40, 16 * i));
        }
        for (int n = 0; n <= 100; n++) {
            int previous = n;
            for (int d = 0; d <= 1200; d++) {
                int scaled = BreathParticles.scaleByDistance(n, d / 10.0);
                assertTrue(scaled <= previous && scaled >= Math.min(n, 4));
                previous = scaled;
            }
        }
    }
}
