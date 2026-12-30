package com.zonlong.beloong.mixin.fdbosses;

import com.finderfeed.fdbosses.content.entities.malkuth_boss.malkuth_earthquake.MalkuthEarthquake;
import com.zonlong.beloong.compat.fdbosses.BossJumpTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

@Mixin(value = MalkuthEarthquake.class, remap = false)
public abstract class MalkuthEarthquakeFlightMixin {
    @ModifyArg(method = "tickDamage", remap = false, index = 1,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdlib/FDLibCalls;setServerPlayerSpeed(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/phys/Vec3;)V"))
    private Vec3 beloong$observeTickDamage(ServerPlayer player, Vec3 speed) {
        BossJumpTracker.knockUp(player, speed);
        return speed;
    }
}
