package com.zonlong.beloong.mixin.legendarymonsters;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.IAnimatedBoss.CloudGolem.Cloud_GolemEntity;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.IAnimatedBoss.TheObliterator.TheObliteratorEntity;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.ShulkerTower.Shulker_MimicEntity;
import net.miauczel.legendary_monsters.entity.ai.BigCannonAttackGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** 这些方法只对水平击退距离开方。重合时分子均为零，用 1 作除数，保留原有垂直击飞。 */
@Pseudo
@Mixin(value = {BigCannonAttackGoal.class, Cloud_GolemEntity.class,
        Shulker_MimicEntity.class, TheObliteratorEntity.class}, remap = false)
public abstract class KnockbackDistanceMixin {
    @ModifyExpressionValue(
            method = {
                    "performAttack(Lnet/minecraft/world/entity/LivingEntity;)V",
                    "launchAOE()V",
                    "Grab(FFFIF)V",
                    "Grab(FFIF)V",
                    "PreGrab(FFFIF)V",
                    "StraightLineAreaAttack(FFIFFZ)V",
                    "StraightLineAreaAttack(FDFIFFZLnet/minecraft/sounds/SoundEvent;)V"
            },
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;sqrt(D)D", remap = false),
            remap = false, require = 0)
    private double beloong$knockbackDistance(double distance) {
        return distance == 0.0 ? 1.0 : distance;
    }
}
