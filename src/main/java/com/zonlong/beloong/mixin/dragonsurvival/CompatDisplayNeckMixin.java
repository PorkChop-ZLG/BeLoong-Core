package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.compat.Compat;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneCameraHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * FDLib 过场期间让龙模型保留头部与颈部。
 *
 * <p>Dragon Survival 的 {@code DragonRenderer} 用 {@code Compat.displayNeck()} 作为
 * "现在是否要显示颈部/头部"的统一出口（已内置 Iris 阴影、Freecam、Vista、Create 示意图四个特判），
 * 但不知道 FDLib 正在接管相机。FDLib 换相机后 {@code options.getCameraType()} 仍是第一人称，
 * {@code RenderingUtils.isFirstPerson(player)} 因而为真 ⇒ 渲染器把颈部骨骼隐藏 ⇒ 第三人称过场里
 * 看到"无头龙"。这里补上第五个特判：过场激活期间强制返回 {@code true}。
 *
 * <p>只注册在 {@code beloong.mixins.json} 的 {@code "client"} 数组：目标类与判定类都是客户端类，
 * 不能进公共 {@code mixins} 数组（否则专用服务端启动即崩）。
 */
@Mixin(value = Compat.class, remap = false)
public class CompatDisplayNeckMixin {

    @Inject(method = "displayNeck", at = @At("HEAD"), cancellable = true, remap = false)
    private static void beloong$keepNeckDuringCutscene(CallbackInfoReturnable<Boolean> cir) {
        if (CutsceneCameraHandler.isCutsceneActive()) {
            cir.setReturnValue(true);
        }
    }
}
