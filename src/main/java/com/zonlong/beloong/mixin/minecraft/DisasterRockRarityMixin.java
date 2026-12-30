package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.worldgen.DisasterGeneration;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = RarityFilter.class, remap = false)
public abstract class DisasterRockRarityMixin {
    @ModifyExpressionValue(method = "shouldPlace", remap = false,
            at = @At(value = "FIELD", remap = false,
                    target = "Lnet/minecraft/world/level/levelgen/placement/RarityFilter;chance:I"))
    private int beloong$rockChance(int original, PlacementContext context) {
        var top = context.topFeature().orElse(null);
        if (top == null || !top.feature().is(DisasterGeneration.ROCK)
                || !DisasterGeneration.inDisaster(context.getLevel())) return original;
        var placed = context.getLevel().registryAccess().registryOrThrow(Registries.PLACED_FEATURE);
        return placed.get(DisasterGeneration.ROCK) == top ? 8 : original;
    }
}
