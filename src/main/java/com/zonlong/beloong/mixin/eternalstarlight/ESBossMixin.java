package com.zonlong.beloong.mixin.eternalstarlight;

import com.zonlong.beloong.trophy.BossTrophies;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "cn.leolezury.eternalstarlight.common.entity.living.boss.ESBoss", remap = false)
public abstract class ESBossMixin {
    // 仅最后一个 return，跳过 defeated 已置位时的提前返回。
    @Inject(method = "bossDefeat()V", at = @At(value = "TAIL", remap = false), require = 0, remap = false)
    private void beloong$dropVictoryTrophy(CallbackInfo ci) {
        BossTrophies.onStarlightVictory((Entity) (Object) this);
    }
}
