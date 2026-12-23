package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.zonlong.beloong.client.storytime.StoryTimeController;
import net.minecraft.world.level.LevelTimeAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版亮度独立从日期推算，和月亮贴图一起覆盖以保持一致。 */
@Mixin(value = LevelTimeAccess.class, remap = false)
public interface StoryMoonMixin {
    @ModifyReturnValue(method = "getMoonPhase()I", at = @At(value = "RETURN", remap = false), remap = false)
    private int beloong$visualMoonPhase(int original) {
        return StoryTimeController.moonPhase(this, original);
    }

    @ModifyReturnValue(method = "getMoonBrightness()F", at = @At(value = "RETURN", remap = false), remap = false)
    private float beloong$visualMoonBrightness(float original) {
        return StoryTimeController.moonBrightness(this, original);
    }
}
