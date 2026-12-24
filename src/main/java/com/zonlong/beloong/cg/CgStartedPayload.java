package com.zonlong.beloong.cg;

import com.zonlong.beloong.BeLoongCore;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 先于 FDLib 的镜头启动包通知客户端本次播放编号。 */
public record CgStartedPayload(UUID sessionId, String cgName, int durationTicks, boolean storyTransition) implements CustomPacketPayload {
    public static final Type<CgStartedPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "cg_started"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CgStartedPayload> STREAM_CODEC =
            StreamCodec.composite(
                    UUIDUtil.STREAM_CODEC, CgStartedPayload::sessionId,
                    ByteBufCodecs.STRING_UTF8, CgStartedPayload::cgName,
                    ByteBufCodecs.VAR_INT, CgStartedPayload::durationTicks,
                    ByteBufCodecs.BOOL, CgStartedPayload::storyTransition,
                    CgStartedPayload::new
            ).mapStream(buf -> (ByteBuf) buf);

    @Override
    public Type<CgStartedPayload> type() {
        return TYPE;
    }

    public static void handleClient(CgStartedPayload payload, IPayloadContext context) {
        com.zonlong.beloong.client.NpcClientSyncHandler.onCgStarted(
                payload.sessionId(), payload.cgName(), payload.durationTicks(), payload.storyTransition());
    }
}
