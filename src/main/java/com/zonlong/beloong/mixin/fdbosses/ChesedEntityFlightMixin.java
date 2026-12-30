package com.zonlong.beloong.mixin.fdbosses;

import com.finderfeed.fdbosses.content.entities.chesed_boss.ChesedEntity;
import com.zonlong.beloong.compat.fdbosses.BossJumpTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import java.util.List;

@Mixin(value = ChesedEntity.class, remap = false)
public abstract class ChesedEntityFlightMixin {
    @ModifyExpressionValue(method = "electrifiedAir", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdbosses/content/entities/chesed_boss/ChesedEntity;getAffectedEntities(Z)Ljava/util/List;"))
    private List<LivingEntity> beloong$electrifiedAir(List<LivingEntity> candidates) {
        candidates.removeIf(entity -> BossJumpTracker.allows(entity, false));
        return candidates;
    }

    @ModifyArg(method = "hurt", remap = false, index = 1,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdlib/FDLibCalls;setServerPlayerSpeed(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/phys/Vec3;)V"))
    private Vec3 beloong$observeHurt(ServerPlayer player, Vec3 speed) {
        BossJumpTracker.knockUp(player, speed);
        return speed;
    }

    @ModifyArg(method = "rollDamageEntities", remap = false, index = 1,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lcom/finderfeed/fdlib/FDLibCalls;setServerPlayerSpeed(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/phys/Vec3;)V"))
    private Vec3 beloong$observeRollDamageEntities(ServerPlayer player, Vec3 speed) {
        BossJumpTracker.knockUp(player, speed);
        return speed;
    }
}
