package com.zonlong.beloong.mixin.minecraft;

import com.zonlong.beloong.npcstory.NpcPrologueHandler;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class NpcOpeningPlayerMovementMixin {
    @Shadow(remap = false) public ServerPlayer player;

    /** 保留主线程调度和原版包校验。传送确认走另一条处理路径。 */
    @Inject(method = "handleMovePlayer(Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;)V",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;updateAwaitingTeleport()Z"),
            remap = false, cancellable = true)
    private void beloong$ignoreMovementDuringNpcOpening(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (NpcPrologueHandler.isInputLocked(this.player)) {
            ci.cancel();
        }
    }
}
