package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.zonlong.beloong.worldgen.DisasterIslandGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 生成铺雪和服务端天气共用这两个判定。保留降水类型与原版的所有否决条件。 */
@Mixin(value = Biome.class, remap = false)
public abstract class DisasterIslandWeatherMixin {
    @ModifyReturnValue(method = "shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z",
            at = @At(value = "RETURN", remap = false), remap = false)
    private boolean beloong$allowSnow(boolean original, LevelReader level, BlockPos pos) {
        return original && !DisasterIslandGuard.protectsWeather(level, pos, true);
    }

    // 两参数重载委托给此方法，生成时的 mustBeAtEdge=false 也走这里。
    @ModifyReturnValue(method = "shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At(value = "RETURN", remap = false), remap = false)
    private boolean beloong$allowIce(boolean original, LevelReader level, BlockPos water, boolean mustBeAtEdge) {
        return original && !DisasterIslandGuard.protectsWeather(level, water, false);
    }
}
