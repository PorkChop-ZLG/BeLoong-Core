package com.zonlong.beloong.mixin.minecraft;

import com.finderfeed.fdlib.systems.cutscenes.CutsceneCameraHandler;
import com.finderfeed.fdlib.systems.hud.FDHuds;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * FDLib 过场激活期间拦截整趟 {@link Gui#render}，隐藏所有第三方模组 HUD（含绕过
 * {@code RenderGuiLayerEvent} 的 {@code RenderGuiEvent.Pre/Post} 与 {@code Gui#render} 尾部注入），
 * 同时保留 FDLib 自身的 {@link FDHuds#SCREEN_EFFECT_OVERLAY}（黑场淡入淡出与屏幕特效）。
 *
 * <p>目标为原版客户端类 {@link Gui}，归入 {@code mixin/minecraft/} 包并只注册在
 * {@code beloong.mixins.json} 的 {@code "client"} 数组中。设 {@code priority = 500}
 * 以便抢在默认优先级（1000）的第三方 HUD 注入点之前取消整趟渲染。
 */
@Mixin(value = Gui.class, priority = 500, remap = false)
public abstract class CutsceneGuiRenderMixin {

    @Inject(
            method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "HEAD", remap = false),
            cancellable = true,
            remap = false)
    private void beloong$hideAllModHudsDuringCutscene(final GuiGraphics guiGraphics,
                                                      final DeltaTracker deltaTracker,
                                                      final CallbackInfo ci) {
        if (!CutsceneCameraHandler.isCutsceneActive()) {
            return;
        }
        RenderSystem.enableDepthTest();
        FDHuds.SCREEN_EFFECT_OVERLAY.render(guiGraphics, deltaTracker);
        guiGraphics.flush();
        RenderSystem.disableDepthTest();
        ci.cancel();
    }
}
