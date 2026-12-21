package com.zonlong.beloong.mixin.darkdoppelganger;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.compat.darkdoppelganger.DoppelgangerTranslations;
import net.bandit.darkdoppelganger.client.gui.DarkDoppelBossBar;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

@Pseudo
@Mixin(value = DarkDoppelBossBar.class, remap = false)
public abstract class DarkDoppelgangerBossBarMixin {
    // The first getName() identifies the bar by its English prefix. Only translate after cancellation,
    // before the original renderer measures and draws the same Component.
    @ModifyExpressionValue(method = "renderBossBar", require = 0, remap = false,
            slice = @Slice(from = @At(value = "INVOKE", remap = false,
                    target = "Lnet/neoforged/neoforge/client/event/CustomizeGuiOverlayEvent$BossEventProgress;setCanceled(Z)V")),
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/BossEvent;getName()Lnet/minecraft/network/chat/Component;"))
    private static Component beloong$bar(Component name, CustomizeGuiOverlayEvent.BossEventProgress event) {
        // A missing slice boundary can fall back to the method start on an upstream update.
        return event.isCanceled() ? DoppelgangerTranslations.bar(name) : name;
    }
}
