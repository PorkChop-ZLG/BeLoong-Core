package com.zonlong.beloong.mixin.legendarymonsters;

import net.miauczel.legendary_monsters.item.custom.FrostbittenShieldHurtEvent;
import net.miauczel.legendary_monsters.item.custom.ShulkerShieldHurtEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 受击时尚未判定格挡。保留公开 execute 入口，交由实际格挡的盾牌调用。 */
@Pseudo
@Mixin(value = {FrostbittenShieldHurtEvent.class, ShulkerShieldHurtEvent.class}, remap = false)
public abstract class ShieldHurtEventMixin {
    @Inject(method = "onEntityAttacked(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V",
            at = @At("HEAD"), remap = false, require = 0, cancellable = true)
    private static void beloong$deferShieldEffect(LivingIncomingDamageEvent event, CallbackInfo ci) {
        ci.cancel();
    }
}
