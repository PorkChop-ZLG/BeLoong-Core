package com.zonlong.beloong.npcstory;

import io.netty.buffer.ByteBuf;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Only the participating player's connection receives this marker. */
public record ArenaMarkerPayload(int entity, UUID uuid) implements CustomPacketPayload {
    public static final ArenaMarkerPayload CLEAR = new ArenaMarkerPayload(-1, new UUID(0, 0));
    public static final Type<ArenaMarkerPayload> TYPE = new Type<>(ResourceLocation.parse("beloong:arena_marker"));
    public static final StreamCodec<ByteBuf, ArenaMarkerPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ArenaMarkerPayload::entity, UUIDUtil.STREAM_CODEC, ArenaMarkerPayload::uuid,
            ArenaMarkerPayload::new);

    private static Consumer<ArenaMarkerPayload> receiver = ignored -> {};
    public static void bind(Consumer<ArenaMarkerPayload> handler) { receiver = handler; }
    public static void handleClient(ArenaMarkerPayload payload, IPayloadContext context) { receiver.accept(payload); }
    public Type<ArenaMarkerPayload> type() { return TYPE; }
}
