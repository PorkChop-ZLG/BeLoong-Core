package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.zonlong.beloong.client.StoryNotifications;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.multiplayer.ClientAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Drop only the notification, before any toast wrapper can split it into a separate queue. */
@Mixin(value = ClientAdvancements.class, remap = false)
public abstract class ClientAdvancementsMixin {
    @WrapWithCondition(method = "update", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/client/gui/components/toasts/ToastComponent;addToast(Lnet/minecraft/client/gui/components/toasts/Toast;)V"))
    private boolean beloong$showAdvancement(ToastComponent component, Toast toast) {
        return !(toast instanceof AdvancementToast) || !StoryNotifications.suppressed();
    }
}
