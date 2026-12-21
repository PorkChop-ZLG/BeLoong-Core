package com.zonlong.beloong.mixin.darkdoppelganger;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.compat.darkdoppelganger.DoppelgangerTranslations;
import net.bandit.darkdoppelganger.entity.DarkDoppelgangerEntity;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import net.minecraft.network.chat.Component;

@Pseudo
@Mixin(value = DarkDoppelgangerEntity.class, remap = false)
public abstract class DarkDoppelgangerTextMixin {
    // Only the default entity label, never the ServerBossEvent or the summoner's name.
    @ModifyArg(method = "<init>", index = 0, require = 0, remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/bandit/darkdoppelganger/entity/DarkDoppelgangerEntity;setCustomName(Lnet/minecraft/network/chat/Component;)V"))
    private static Component beloong$defaultName(Component name) {
        return DoppelgangerTranslations.defaultName(name);
    }

    @ModifyExpressionValue(
            method = {"triggerSecondPhase", "triggerThirdPhase", "summonMinions", "teleportSafelyNearPlayer",
                    "tickSignatureExposure", "tryMirrorTheft", "warnShadowstep", "spawnMirrorClones", "spawnMovementEcho"},
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"),
            require = 0, remap = false)
    private static MutableComponent beloong$fixed(MutableComponent original) {
        return DoppelgangerTranslations.fixed(original);
    }

    @ModifyExpressionValue(
            method = "learnFromDamage",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"),
            require = 0, remap = false)
    private static MutableComponent beloong$adaptation(MutableComponent original) {
        return DoppelgangerTranslations.adaptation(original);
    }

    @ModifyArg(method = "die", index = 0, require = 0, remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
    private static Component beloong$death(Component message) {
        return DoppelgangerTranslations.death(message);
    }
}
