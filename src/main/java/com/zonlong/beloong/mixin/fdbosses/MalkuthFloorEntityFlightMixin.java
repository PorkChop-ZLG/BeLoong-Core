package com.zonlong.beloong.mixin.fdbosses;

import com.finderfeed.fdbosses.content.entities.malkuth_boss.malkuth_floor.MalkuthFloorEntity;
import com.zonlong.beloong.compat.fdbosses.BossJumpTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

@Mixin(value = MalkuthFloorEntity.class, remap = false)
public abstract class MalkuthFloorEntityFlightMixin {
    @ModifyArg(method = "damageAndThrowUp", remap = false, index = 1,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdlib/FDLibCalls;setServerPlayerSpeed(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/phys/Vec3;)V"))
    private Vec3 beloong$observeDamageAndThrowUp(ServerPlayer player, Vec3 speed) {
        BossJumpTracker.knockUp(player, speed);
        return speed;
    }
}
