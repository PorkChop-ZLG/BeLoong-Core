package com.zonlong.beloong.mixin.minecraft;

import com.finderfeed.fdlib.systems.cutscenes.CutsceneCameraHandler;
import com.finderfeed.fdlib.systems.hud.FDHuds;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * FDLib 过场激活期间在 {@link GameRenderer#render} 外围拦截对 {@link Gui#render} 的调用，
 * 隐藏所有第三方模组 HUD（如 Health Bars、Jade 等挂载在 {@code RenderGuiEvent.Pre/Post} 或
 * {@code Gui#render} 尾部的叠加层），同时直接向主帧缓冲渲染 FDLib 自身的
 * {@link FDHuds#SCREEN_EFFECT_OVERLAY}（黑场淡入淡出与屏幕特效）。
 *
 * <p>若整合包安装了 Gnetum，需在 {@code config/gnetum.json} 中将 {@code "fdlib:screen_effect"}
 * 的 {@code enabled.value} 设为 {@code "OFF"}，避免过场黑场过渡受 HUD 离屏缓存影响。
 *
 * <p>目标为原版客户端类 {@link GameRenderer}，归入 {@code mixin/minecraft/} 包并只注册在
 * {@code beloong.mixins.json} 的 {@code "client"} 数组中。
 */
@Mixin(value = GameRenderer.class, priority = 2000, remap = false)
public abstract class CutsceneGuiRenderMixin {

    @WrapOperation(
            method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
                    remap = false),
            remap = false)
    private void beloong$hideAllModHudsDuringCutscene(final Gui gui,
                                                      final GuiGraphics guiGraphics,
                                                      final DeltaTracker deltaTracker,
                                                      final Operation<Void> original) {
        if (!CutsceneCameraHandler.isCutsceneActive()) {
            original.call(gui, guiGraphics, deltaTracker);
            return;
        }
        RenderSystem.enableDepthTest();
        FDHuds.SCREEN_EFFECT_OVERLAY.render(guiGraphics, deltaTracker);
        guiGraphics.flush();
        RenderSystem.disableDepthTest();
    }
}
