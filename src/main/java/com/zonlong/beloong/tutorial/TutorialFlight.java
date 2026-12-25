package com.zonlong.beloong.tutorial;

import by.dragonsurvivalteam.dragonsurvival.server.handlers.ServerFlightHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** Both the route trigger and the HUD require actual clearance under the player's feet. */
public final class TutorialFlight {
    private TutorialFlight() {}

    public static boolean airborne(Player player) {
        if (!ServerFlightHandler.isFlying(player)) return false;
        // A position correction can clear onGround for a tick while wings are still spread.
        // Check only the supporting blocks, never nearby NPCs, walls or the roof overhead.
        var box = player.getBoundingBox();
        var feet = new AABB(box.minX, box.minY - 0.125, box.minZ, box.maxX, box.minY, box.maxZ);
        return !player.level().getBlockCollisions(player, feet).iterator().hasNext();
    }
}
