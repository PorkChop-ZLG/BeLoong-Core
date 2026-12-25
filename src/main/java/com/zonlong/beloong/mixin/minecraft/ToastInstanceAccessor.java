package com.zonlong.beloong.mixin.minecraft;

import net.minecraft.client.gui.components.toasts.Toast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastComponent$ToastInstance", remap = false)
public interface ToastInstanceAccessor {
    @Accessor(value = "toast", remap = false) Toast beloong$toast();
    @Accessor(value = "index", remap = false) int beloong$index();
    @Accessor(value = "slotCount", remap = false) int beloong$slotCount();
}
