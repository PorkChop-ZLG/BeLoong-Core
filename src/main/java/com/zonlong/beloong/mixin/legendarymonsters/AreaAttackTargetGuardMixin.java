package com.zonlong.beloong.mixin.legendarymonsters;

import net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Overgrown_colossusEntity;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Mobs.Withered_AbominationEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 蔓生巨像和凋零恶煞的范围攻击直接通过 getTarget().level() 查找周围实体。 */
@Pseudo
@Mixin(value = {Overgrown_colossusEntity.class, Withered_AbominationEntity.class}, remap = false)
public abstract class AreaAttackTargetGuardMixin {
    @Inject(method = "performAreaAttack()V", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void beloong$skipUntargetedAreaAttack(CallbackInfo ci) {
        if (((Mob) (Object) this).getTarget() == null) {
            ci.cancel();
        }
    }
}
