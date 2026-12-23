package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.zonlong.beloong.client.storytime.StoryTimeController;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** 覆盖 renderLevel 开头的光照贴图更新，以及后续的阴影、天空与地形阶段。 */
@Mixin(value = GameRenderer.class, remap = false)
public abstract class StoryTimeRenderMixin {
    @WrapMethod(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V", remap = false)
    private void beloong$renderStoryTime(DeltaTracker tracker, Operation<Void> original) {
        StoryTimeController.withVisualTime(Minecraft.getInstance().level, () -> original.call(tracker));
    }
}
