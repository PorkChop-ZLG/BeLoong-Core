package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** 客户端确认本轮已落位，或确认 FDLib 已经接管本轮镜头。 */
public record NpcOpeningSignalPayload(UUID openingId, boolean playing) implements CustomPacketPayload {
    public static final Type<NpcOpeningSignalPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "npc_opening_signal"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcOpeningSignalPayload> STREAM_CODEC =
            StreamCodec.ofMember(NpcOpeningSignalPayload::write,
                    buf -> new NpcOpeningSignalPayload(buf.readUUID(), buf.readBoolean()));

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUUID(this.openingId);
        buf.writeBoolean(this.playing);
    }

    @Override
    public Type<NpcOpeningSignalPayload> type() {
        return TYPE;
    }

    public static void handleServer(NpcOpeningSignalPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            NpcPrologueHandler.onOpeningSignal(player, payload.openingId(), payload.playing());
        }
    }
}
