package com.zonlong.beloong.mixin.darkdoppelganger;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.compat.darkdoppelganger.DoppelgangerTranslations;
import net.bandit.darkdoppelganger.entity.DarkDoppelgangerMinionEntity;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = DarkDoppelgangerMinionEntity.class, remap = false)
public abstract class DoppelgangerMinionTextMixin {
    @ModifyExpressionValue(
            method = "<init>",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"),
            require = 0, remap = false)
    private static MutableComponent beloong$fixed(MutableComponent original) {
        return DoppelgangerTranslations.fixed(original);
    }
}
