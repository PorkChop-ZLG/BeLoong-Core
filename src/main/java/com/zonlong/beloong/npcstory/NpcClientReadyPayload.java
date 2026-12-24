package com.zonlong.beloong.npcstory;

import io.netty.buffer.ByteBuf;
import java.util.UUID;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server-issued, single-use opening invitation. */
public record NpcClientReadyPayload(Optional<UUID> id) implements CustomPacketPayload {
    public static final Type<NpcClientReadyPayload> TYPE = new Type<>(ResourceLocation.parse("beloong:narration"));
    public static final StreamCodec<ByteBuf,NpcClientReadyPayload> STREAM_CODEC =
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC).map(NpcClientReadyPayload::new,NpcClientReadyPayload::id);
    public Type<NpcClientReadyPayload> type() { return TYPE; }

    public static void handleClient(NpcClientReadyPayload msg, IPayloadContext context) {
        com.zonlong.beloong.client.OpeningNarration.prepare(msg.id.orElse(null));
    }

    public record Click(UUID id) implements CustomPacketPayload {
        public static final Type<Click> TYPE = new Type<>(ResourceLocation.parse("beloong:narration_click"));
        public static final StreamCodec<ByteBuf,Click> CODEC = UUIDUtil.STREAM_CODEC.map(Click::new,Click::id);
        public Type<Click> type() { return TYPE; }
        public static void receive(Click msg, IPayloadContext ctx) {
            if (ctx.player() instanceof ServerPlayer p) NpcPrologueHandler.confirmNarration(p,msg.id);
        }
    }
}
