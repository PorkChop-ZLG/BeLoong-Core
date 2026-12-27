package com.zonlong.beloong.mixin.legendarymonsters;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.miauczel.legendary_monsters.entity.ai.BigCannonAttackGoal;
import net.miauczel.legendary_monsters.entity.ai.ChoruslingAttackGoal;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 传奇怪物 2.2.4 在结算伤害后重新取目标。击破纠缠根须会在 hurt 返回前清空目标。
 * 两个攻击都用 !isBlocking() 判断是否继续处理目标，目标丢失时跳过该分支。
 */
@Pseudo
@Mixin(value = {BigCannonAttackGoal.class, ChoruslingAttackGoal.class}, remap = false)
public abstract class MeleeTargetGuardMixin {
    @WrapOperation(
            method = "performAttack(Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isBlocking()Z", remap = false),
            remap = false, require = 0)
    private boolean beloong$skipMissingTarget(LivingEntity target, Operation<Boolean> original) {
        return target == null || original.call(target);
    }
}
