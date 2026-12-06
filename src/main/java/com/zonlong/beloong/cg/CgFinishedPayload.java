package com.zonlong.beloong.cg;

import com.zonlong.beloong.BeLoongCore;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 客户端发现本次 CG 的镜头已结束，服务端按播放编号结算。 */
public record CgFinishedPayload(UUID sessionId) implements CustomPacketPayload {
    public static final Type<CgFinishedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "cg_finished"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CgFinishedPayload> STREAM_CODEC =
            StreamCodec.composite(UUIDUtil.STREAM_CODEC, CgFinishedPayload::sessionId, CgFinishedPayload::new)
                    .mapStream(buf -> (ByteBuf) buf);

    @Override
    public Type<CgFinishedPayload> type() {
        return TYPE;
    }

    public static void handleServer(CgFinishedPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            CgCompletionHandler.settleFromClient(player, payload.sessionId());
        }
    }
}
