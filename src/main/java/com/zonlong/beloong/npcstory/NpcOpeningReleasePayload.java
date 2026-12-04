package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.client.NpcClientSyncHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 服务器中止本轮开场，客户端清理本轮就绪状态及仍在播放的对应镜头。 */
public record NpcOpeningReleasePayload(UUID openingId) implements CustomPacketPayload {
    public static final Type<NpcOpeningReleasePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "npc_opening_release"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcOpeningReleasePayload> STREAM_CODEC =
            StreamCodec.ofMember(NpcOpeningReleasePayload::write, buf -> new NpcOpeningReleasePayload(buf.readUUID()));

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUUID(this.openingId);
    }

    @Override
    public Type<NpcOpeningReleasePayload> type() {
        return TYPE;
    }

    public static void handleClient(NpcOpeningReleasePayload payload, IPayloadContext context) {
        NpcClientSyncHandler.onOpeningRelease(payload.openingId());
    }
}
