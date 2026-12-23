package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.zonlong.beloong.client.storytime.StoryTimeController;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 原版 getTimeOfDay 经此默认方法取值，绕过了 Level.getDayTime。 */
@Mixin(value = LevelAccessor.class, remap = false)
public interface StoryTimeAccessorMixin {
    @ModifyReturnValue(method = "dayTime()J", at = @At(value = "RETURN", remap = false), remap = false)
    private long beloong$visualCalendar(long original) {
        return StoryTimeController.time(this, original);
    }
}
