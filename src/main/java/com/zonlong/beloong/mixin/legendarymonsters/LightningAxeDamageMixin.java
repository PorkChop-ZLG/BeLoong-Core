package com.zonlong.beloong.mixin.legendarymonsters;

import net.miauczel.legendary_monsters.LegendaryMonsters;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(value = LegendaryMonsters.class, remap = false)
public abstract class LightningAxeDamageMixin {
    // 仅雷霆之钺读取了历史来源。同方法后续的摔落、爆炸减伤保持原样。
    @Redirect(method = "onLivingHurt(Lnet/neoforged/neoforge/event/entity/living/LivingIncomingDamageEvent;)V",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/entity/LivingEntity;getLastDamageSource()Lnet/minecraft/world/damagesource/DamageSource;"),
            remap = false, require = 0)
    private DamageSource beloong$currentStrike(LivingEntity victim, LivingIncomingDamageEvent event) {
        return event.getSource();
    }
}
