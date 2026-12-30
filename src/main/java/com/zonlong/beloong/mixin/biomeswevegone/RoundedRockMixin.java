package com.zonlong.beloong.mixin.biomeswevegone;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.worldgen.DisasterGeneration;
import com.zonlong.beloong.worldgen.DisasterIslandGuard;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.potionstudios.biomeswevegone.world.level.levelgen.feature.RoundedRock;
import net.potionstudios.biomeswevegone.world.level.levelgen.feature.config.RoundedRockConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = RoundedRock.class, remap = false)
public abstract class RoundedRockMixin {
    @Unique private static final IntProvider BELOONG_HEIGHT = UniformInt.of(20, 36);

    @Unique
    private static boolean beloong$isLush(FeaturePlaceContext<RoundedRockConfig> context) {
        if (!DisasterGeneration.inDisaster(context.level())) return false;
        var features = context.level().registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var lush = features.get(DisasterGeneration.ROCK);
        return lush != null && lush.config() == context.config();
    }

    @ModifyExpressionValue(method = "place", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/potionstudios/biomeswevegone/world/level/levelgen/feature/config/RoundedRockConfig;height()Lnet/minecraft/util/valueproviders/IntProvider;"))
    private IntProvider beloong$shorterRock(IntProvider original, FeaturePlaceContext<RoundedRockConfig> context) {
        return beloong$isLush(context) ? BELOONG_HEIGHT : original;
    }

    @Inject(method = "place", remap = false, cancellable = true, at = @At(value = "HEAD", remap = false))
    private void beloong$avoidIslands(FeaturePlaceContext<RoundedRockConfig> context, CallbackInfoReturnable<Boolean> cir) {
        if (!beloong$isLush(context)) return;
        // BWG 自 y=-5 起逐层收缩，最矮的柱子底部最宽。预检必须覆盖相邻区块。
        int radius = (int) Math.ceil(context.config().radius().getMaxValue() * (1 + 5.0 / BELOONG_HEIGHT.getMinValue()));
        var pos = context.origin();
        var area = BoundingBox.fromCorners(pos.offset(-radius, -5, -radius),
                pos.offset(radius, BELOONG_HEIGHT.getMaxValue() - 1, radius));
        if (!DisasterIslandGuard.conflicts(context.level(), area).isEmpty()) cir.setReturnValue(false);
    }
}
