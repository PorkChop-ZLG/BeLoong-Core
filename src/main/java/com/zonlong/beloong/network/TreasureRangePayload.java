package com.zonlong.beloong.network;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.treasure.TreasurePreview;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 仅发送给休息者。半径 0 结束预览。 */
public record TreasureRangePayload(BlockPos center, int radius) implements CustomPacketPayload {
    public static final Type<TreasureRangePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "treasure_range"));
    public static final StreamCodec<ByteBuf, TreasureRangePayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, TreasureRangePayload::center,
            ByteBufCodecs.VAR_INT, TreasureRangePayload::radius, TreasureRangePayload::new);

    @Override
    public Type<TreasureRangePayload> type() {
        return TYPE;
    }

    public static void handleClient(TreasureRangePayload payload, IPayloadContext context) {
        TreasurePreview.receive(payload);
    }
}
