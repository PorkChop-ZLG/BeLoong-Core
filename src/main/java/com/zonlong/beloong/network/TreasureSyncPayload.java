package com.zonlong.beloong.network;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.treasure.ClientTreasureCache;
import com.zonlong.beloong.treasure.TreasureGrowthEntry;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;
import java.util.Optional;

/** 登录或重载后同步展开的方块表。标签名留给客户端翻译。 */
public record TreasureSyncPayload(List<SyncedEntry> entries) implements CustomPacketPayload {
    public static final Type<TreasureSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "treasure_sync"));

    public record SyncedEntry(ResourceLocation blockId, double value, int limit, boolean isDragon,
                              Optional<ResourceLocation> tag) {
        static final StreamCodec<ByteBuf, SyncedEntry> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, SyncedEntry::blockId,
                ByteBufCodecs.DOUBLE, SyncedEntry::value,
                ByteBufCodecs.INT, SyncedEntry::limit,
                ByteBufCodecs.BOOL, SyncedEntry::isDragon,
                ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), SyncedEntry::tag,
                SyncedEntry::new
        );

        public static SyncedEntry of(Block block, TreasureGrowthEntry rule, boolean dragon) {
            return new SyncedEntry(BuiltInRegistries.BLOCK.getKey(block), rule.value().doubleValue(), rule.limit(), dragon, rule.tag());
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, TreasureSyncPayload> STREAM_CODEC =
            SyncedEntry.STREAM_CODEC.apply(ByteBufCodecs.list())
                    .map(TreasureSyncPayload::new, TreasureSyncPayload::entries)
                    .mapStream(buf -> (ByteBuf) buf);

    @Override
    public Type<TreasureSyncPayload> type() {
        return TYPE;
    }

    public static void handleClient(TreasureSyncPayload payload, IPayloadContext context) {
        ClientTreasureCache.INSTANCE.loadFromSync(payload.entries());
    }
}
