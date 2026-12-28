package com.zonlong.beloong.mixin.legendarymonsters;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.IAnimatedBoss.CloudGolem.Cloud_GolemEntity;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.CollapsedKingdom.PosessedPaladinEntity;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Frostbitten_GolemEntity;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** AreaAttack 第一次开方用于判定命中范围，只有第二次开方的结果会用作击退除数。 */
@Pseudo
@Mixin(value = {Cloud_GolemEntity.class, Frostbitten_GolemEntity.class,
        Overgrown_colossusEntity.class, PosessedPaladinEntity.class}, remap = false)
public abstract class AreaKnockbackDistanceMixin {
    @ModifyExpressionValue(
            method = "AreaAttack(FFFFIZFZFZ)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;sqrt(D)D", ordinal = 1, remap = false),
            remap = false, require = 0)
    private double beloong$areaKnockbackDistance(double distance) {
        return distance == 0.0 ? 1.0 : distance;
    }
}
