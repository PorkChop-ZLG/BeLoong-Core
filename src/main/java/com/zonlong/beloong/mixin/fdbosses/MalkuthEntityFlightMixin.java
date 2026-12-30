package com.zonlong.beloong.mixin.fdbosses;

import com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity;
import com.zonlong.beloong.compat.fdbosses.BossJumpTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.player.Player;
import java.util.List;

@Mixin(value = MalkuthEntity.class, remap = false)
public abstract class MalkuthEntityFlightMixin {
    @ModifyExpressionValue(method = "checkCanPunch", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Player> beloong$checkCanPunch(List<Player> candidates) {
        candidates.removeIf(entity -> BossJumpTracker.allows(entity, true));
        return candidates;
    }

    @ModifyExpressionValue(method = "getPullAndPunchTargets", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<Player> beloong$getPullAndPunchTargets(List<Player> candidates) {
        candidates.removeIf(entity -> BossJumpTracker.allows(entity, true));
        return candidates;
    }

    @ModifyArg(method = "fireballsNPlatforms", remap = false, index = 1,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdlib/FDLibCalls;setServerPlayerSpeed(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/phys/Vec3;)V"))
    private Vec3 beloong$observeFireballsNPlatforms(ServerPlayer player, Vec3 speed) {
        BossJumpTracker.knockUp(player, speed);
        return speed;
    }
}
