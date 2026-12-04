package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.client.NpcClientSyncHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 下发本轮编号和演出分身，等待该玩家确认分身已加载。 */
public record NpcOpeningPreparePayload(UUID openingId, int npcId, UUID npcUuid)
        implements CustomPacketPayload {
    public static final Type<NpcOpeningPreparePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "npc_opening_prepare"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcOpeningPreparePayload> STREAM_CODEC =
            StreamCodec.ofMember(NpcOpeningPreparePayload::write, NpcOpeningPreparePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUUID(this.openingId);
        buf.writeVarInt(this.npcId);
        buf.writeUUID(this.npcUuid);
    }

    private static NpcOpeningPreparePayload read(RegistryFriendlyByteBuf buf) {
        return new NpcOpeningPreparePayload(buf.readUUID(), buf.readVarInt(), buf.readUUID());
    }

    @Override
    public Type<NpcOpeningPreparePayload> type() {
        return TYPE;
    }

    public static void handleClient(NpcOpeningPreparePayload payload, IPayloadContext context) {
        NpcClientSyncHandler.onOpeningPrepare(payload);
    }
}
