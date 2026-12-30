package com.zonlong.beloong.mixin.fdbosses;

import com.zonlong.beloong.compat.fdbosses.BossJumpTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "artifacts.component.ability.DoubleJump", remap = false)
public abstract class ArtifactsDoubleJumpMixin {
    @Inject(method = "jump", at = @At("RETURN"), require = 0, remap = false)
    private static void beloong$afterJump(Player player, CallbackInfo ci) {
        BossJumpTracker.doubleJump(player);
    }
}
