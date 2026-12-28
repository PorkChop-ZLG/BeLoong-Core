package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.zonlong.beloong.compat.legendarymonsters.CriticalStrikeContext;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Player.class, remap = false)
public abstract class PlayerAnnihilatorAttackMixin implements CriticalStrikeContext.Owner {
    @Unique
    private CriticalStrikeContext<Entity, DamageSource> beloong$strike;

    // 主击调用 Entity.hurt，横扫调用 LivingEntity.hurt。只在前者的动态范围内传递最终暴击结果。
    @WrapOperation(method = "attack(Lnet/minecraft/world/entity/Entity;)V", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean beloong$withCriticalStrike(Entity victim, DamageSource source, float amount,
            Operation<Boolean> original, @Local CriticalHitEvent criticalHit) {
        Player player = (Player) (Object) this;
        boolean critical = criticalHit.isCriticalHit() && criticalHit.getEntity() == player
                && criticalHit.getTarget() == victim;
        if (beloong$strike == null) {
            if (!critical || player.level().isClientSide || !ModList.get().isLoaded("legendary_monsters")) {
                return original.call(victim, source, amount);
            }
            beloong$strike = new CriticalStrikeContext<>();
        }
        return beloong$strike.during(victim, source, critical, () -> original.call(victim, source, amount));
    }

    @Override
    public boolean beloong$consumeCriticalStrike(Entity target, DamageSource source) {
        return beloong$strike != null && beloong$strike.consume(target, source);
    }
}
