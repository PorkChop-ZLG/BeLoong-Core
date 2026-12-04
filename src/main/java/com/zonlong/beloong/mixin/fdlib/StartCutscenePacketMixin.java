package com.zonlong.beloong.mixin.fdlib;

import com.finderfeed.fdlib.systems.cutscenes.packets.StartCutscenePacket;
import com.zonlong.beloong.client.NpcClientSyncHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = StartCutscenePacket.class, remap = false)
abstract class StartCutscenePacketMixin {
    @Inject(method = "clientAction", at = @At("RETURN"), remap = false)
    private void beloong$onCutsceneStarted(IPayloadContext context, CallbackInfo ci) {
        NpcClientSyncHandler.onFdLibStarted();
    }
}
