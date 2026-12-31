package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.network.client.ClientProxy;
import by.dragonsurvivalteam.dragonsurvival.network.particle.SyncBreathParticles;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import com.zonlong.beloong.client.BreathParticles;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ClientProxy.class, remap = false)
public abstract class BreathParticleCountMixin {
    // DS 2.0.78 reads the count in both loop conditions (n and n/2). Share only within this call.
    @ModifyExpressionValue(
            method = "handleBreathParticles",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lby/dragonsurvivalteam/dragonsurvival/network/particle/SyncBreathParticles;numParticles()I"),
            remap = false, require = 2, allow = 2)
    private static int beloong$limitBreathCount(int original, SyncBreathParticles packet, Player receiver,
                                               @Share("breathCount") LocalIntRef count) {
        if (count.get() == 0) {
            count.set(BreathParticles.count(original, packet.playerId(), receiver));
        }
        return count.get();
    }
}
