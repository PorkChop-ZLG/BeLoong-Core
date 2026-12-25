package com.zonlong.beloong.mixin.minecraft;

import com.zonlong.beloong.client.StoryNotifications;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.BitSet;
import java.util.Deque;
import java.util.List;

@Mixin(value = ToastComponent.class, remap = false)
public abstract class ToastComponentMixin {
    @Shadow(remap = false) @Final private List<?> visible;
    @Shadow(remap = false) @Final private BitSet occupiedSlots;
    @Shadow(remap = false) @Final private Deque<Toast> queued;

    /** Limit only the synchronous clear requested on entry. Disconnect and other clears stay vanilla. */
    @Inject(method = "clear", at = @At("HEAD"), cancellable = true, remap = false)
    private void beloong$clearAdvancementsOnly(CallbackInfo ci) {
        if (!StoryNotifications.clearingAdvancements()) return;
        StoryNotifications.removeAdvancements(queued, visible, occupiedSlots);
        ci.cancel();
    }
}
