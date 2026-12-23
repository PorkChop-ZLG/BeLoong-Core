package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.zonlong.beloong.client.storytime.StoryTimeController;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 龙宫天空及 Iris worldTime 读取 Level.getDayTime。 */
@Mixin(value = Level.class, remap = false)
public abstract class StoryTimeLevelMixin {
    @ModifyReturnValue(method = "getDayTime()J", at = @At(value = "RETURN", remap = false), remap = false)
    private long beloong$visualDayTime(long original) {
        return StoryTimeController.time(this, original);
    }
}
