package com.zonlong.beloong.mixin.darkdoppelganger;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.compat.darkdoppelganger.DoppelgangerTranslations;
import net.bandit.darkdoppelganger.spells.SummonDoppelMinionSpell;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = SummonDoppelMinionSpell.class, remap = false)
public abstract class SummonMinionSpellTextMixin {
    @ModifyExpressionValue(
            method = "onCast",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"),
            require = 0, remap = false)
    private static MutableComponent beloong$owned(MutableComponent original) {
        return DoppelgangerTranslations.owned(original);
    }
}
