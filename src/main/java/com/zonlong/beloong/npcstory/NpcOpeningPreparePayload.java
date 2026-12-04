package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.client.NpcClientSyncHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 服务器先锁定输入，再用同一编号下发演出分身。首次报文的实体 ID 为负数。 */
public record NpcOpeningPreparePayload(UUID openingId, int npcId, UUID npcUuid,
                                       double x, double y, double z, float yaw, float pitch)
        implements CustomPacketPayload {
    public static final Type<NpcOpeningPreparePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "npc_opening_prepare"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcOpeningPreparePayload> STREAM_CODEC =
            StreamCodec.ofMember(NpcOpeningPreparePayload::write, NpcOpeningPreparePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUUID(this.openingId);
        buf.writeVarInt(this.npcId);
        buf.writeUUID(this.npcUuid);
        buf.writeDouble(this.x);
        buf.writeDouble(this.y);
        buf.writeDouble(this.z);
        buf.writeFloat(this.yaw);
        buf.writeFloat(this.pitch);
    }

    private static NpcOpeningPreparePayload read(RegistryFriendlyByteBuf buf) {
        return new NpcOpeningPreparePayload(buf.readUUID(), buf.readVarInt(), buf.readUUID(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat());
    }

    @Override
    public Type<NpcOpeningPreparePayload> type() {
        return TYPE;
    }

    public static void handleClient(NpcOpeningPreparePayload payload, IPayloadContext context) {
        NpcClientSyncHandler.onOpeningPrepare(payload);
    }
}
