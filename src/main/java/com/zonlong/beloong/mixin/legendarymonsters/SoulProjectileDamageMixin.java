package com.zonlong.beloong.mixin.legendarymonsters;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.miauczel.legendary_monsters.damagetype.ModDamageTypes;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile.SoulJavelinEntity;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile.SoulTridentEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** 发射者已移除时，用投射物所在世界完成上游 causeGhostlyDamage 的无归属分支。 */
@Pseudo
@Mixin(value = {SoulJavelinEntity.class, SoulTridentEntity.class}, remap = false)
public abstract class SoulProjectileDamageMixin {
    @WrapOperation(
            method = "onHitEntity(Lnet/minecraft/world/phys/EntityHitResult;)V",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/miauczel/legendary_monsters/damagetype/ModDamageTypes;causeGhostlyDamage("
                            + "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;)"
                            + "Lnet/minecraft/world/damagesource/DamageSource;"),
            remap = false, require = 0)
    private DamageSource beloong$ghostDamage(Entity attacker, LivingEntity caster, Operation<DamageSource> original) {
        // 死亡动画期间发射者仍能解析，保留原有伤害归属。
        if (caster != null) {
            return original.call(attacker, caster);
        }
        Entity projectile = (Entity) (Object) this;
        return new DamageSource(projectile.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(ModDamageTypes.GHOST));
    }
}
