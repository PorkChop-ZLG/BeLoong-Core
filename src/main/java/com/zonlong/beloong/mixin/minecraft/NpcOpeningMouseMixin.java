package com.zonlong.beloong.mixin.minecraft;

import com.zonlong.beloong.client.NpcClientSyncHandler;
import net.minecraft.client.MouseHandler;
import net.minecraft.util.SmoothDouble;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class NpcOpeningMouseMixin {
    @Shadow(remap = false) @Final private SmoothDouble smoothTurnX;
    @Shadow(remap = false) @Final private SmoothDouble smoothTurnY;

    @Inject(method = "turnPlayer(D)V", at = @At("HEAD"), remap = false, cancellable = true)
    private void beloong$holdOpeningView(double movementTime, CallbackInfo ci) {
        if (NpcClientSyncHandler.isOpeningInputLocked()) {
            // 原版调用方会清除当前鼠标位移，这里只丢弃平滑相机尚未应用的位移。
            this.smoothTurnX.reset();
            this.smoothTurnY.reset();
            ci.cancel();
        }
    }
}
