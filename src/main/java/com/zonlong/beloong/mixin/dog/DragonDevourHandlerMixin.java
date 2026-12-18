package com.zonlong.beloong.mixin.dog;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 保留神龙吞噬者对濒死返航末影龙的追踪，等实际死亡后由 DoG 处理演出和奖励。 */
@Pseudo
@Mixin(targets = "it.yuruni.dog.event.DragonDevourHandler", remap = false)
public abstract class DragonDevourHandlerMixin {
    @Inject(
            method = "tickWatches(Lnet/minecraft/server/level/ServerLevel;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/boss/enderdragon/EnderDragon;getHealth()F",
                    ordinal = 0, remap = false),
            cancellable = true, remap = false, require = 0
    )
    private static void beloong$waitForDyingDragon(ServerLevel level, CallbackInfo ci, @Local EnderDragon dragon) {
        // 原版飞行中受致命伤后以 1 血返航，到达祭坛时直接归零，不会再发死亡事件。
        // DoG 仅在 WATCHING 为空时登记一条追踪。暂停本次检查也能避免返航消耗演出超时计数。
        if (dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING
                && dragon.getHealth() > 0.0F) {
            ci.cancel();
        }
    }
}
