package com.zonlong.beloong.client;

import by.dragonsurvivalteam.dragonsurvival.registry.DSAttributes;
import com.zonlong.beloong.Config;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class BreathParticles {
    private BreathParticles() {}

    public static int count(int original, int sourceId, Player receiver) {
        int capped = Math.min(original, Config.BREATH_QUALITY.get().limit);
        if (sourceId == receiver.getId() || !Config.BREATH_DISTANCE_SCALING.get()
                || !(receiver.level().getEntity(sourceId) instanceof Player source)) {
            return capped;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        if (!camera.isInitialized()) return capped;

        // SyncBreathParticles carries neither skill ID nor range. Protect the longest current
        // breath (2x base), including when the distant caster is aiming towards the camera.
        var attribute = source.getAttribute(DSAttributes.DRAGON_BREATH_RANGE);
        double length = attribute == null ? 36.0 : 2.0 * attribute.getValue();
        double distance = distanceToPath(camera.getPosition(), source.getEyePosition(), source.getLookAngle(), length);
        return scaleByDistance(capped, distance);
    }

    static double distanceToPath(Vec3 camera, Vec3 origin, Vec3 unitLook, double length) {
        Vec3 offset = camera.subtract(origin);
        double along = Math.clamp(offset.dot(unitLook), 0.0, Math.max(0.0, length));
        return offset.distanceTo(unitLook.scale(along));
    }

    static int scaleByDistance(int count, double distance) {
        // 100% through 16 blocks, 75/50/25% at 32/48/64, then 10% beyond 73.6.
        double fraction = Math.clamp(1.0 - (distance - 16.0) / 64.0, 0.1, 1.0);
        return Math.min(count, Math.max(4, (int) Math.round(count * fraction)));
    }
}
