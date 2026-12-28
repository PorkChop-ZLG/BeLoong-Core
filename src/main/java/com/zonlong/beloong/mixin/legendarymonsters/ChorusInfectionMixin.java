package com.zonlong.beloong.mixin.legendarymonsters;

import com.zonlong.beloong.compat.legendarymonsters.ChorusMaskProtection;
import net.miauczel.legendary_monsters.effect.custom.ChorusInfection;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = ChorusInfection.class, remap = false)
public abstract class ChorusInfectionMixin {
    // 同刻换装或其他监听器阻止移除时也不受侵染伤害与传送。
    @Inject(method = "applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)Z",
            at = @At("HEAD"), remap = false, require = 0, cancellable = true)
    private void beloong$skipInfection(LivingEntity target, int amplifier, CallbackInfoReturnable<Boolean> cir) {
        if (ChorusMaskProtection.protects(target)) {
            cir.setReturnValue(true);
        }
    }
}
