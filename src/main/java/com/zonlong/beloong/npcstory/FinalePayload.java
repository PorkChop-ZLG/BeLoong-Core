package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.client.OpeningNarration;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record FinalePayload(UUID visit, boolean ending) implements CustomPacketPayload {
    private static final Type<FinalePayload> TYPE = new Type<>(ResourceLocation.parse("beloong:finale"));
    private static final StreamCodec<ByteBuf,FinalePayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, FinalePayload::visit, ByteBufCodecs.BOOL, FinalePayload::ending, FinalePayload::new);
    public Type<FinalePayload> type() { return TYPE; }

    public record AlarmRead(UUID visit) implements CustomPacketPayload {
        static final Type<AlarmRead> TYPE = new Type<>(ResourceLocation.parse("beloong:alarm_read"));
        static final StreamCodec<ByteBuf,AlarmRead> CODEC = UUIDUtil.STREAM_CODEC.map(AlarmRead::new,AlarmRead::visit);
        public Type<AlarmRead> type() { return TYPE; }
    }

    public record EpilogueClosed(UUID visit) implements CustomPacketPayload {
        static final Type<EpilogueClosed> TYPE = new Type<>(ResourceLocation.parse("beloong:epilogue_closed"));
        static final StreamCodec<ByteBuf,EpilogueClosed> CODEC = UUIDUtil.STREAM_CODEC.map(EpilogueClosed::new,EpilogueClosed::visit);
        public Type<EpilogueClosed> type() { return TYPE; }
    }

    /** Sent only for the successful-route teleport. A failed attempt releases its own visit. */
    public record Transfer(UUID visit, boolean departing) implements CustomPacketPayload {
        static final Type<Transfer> TYPE = new Type<>(ResourceLocation.parse("beloong:finale_transfer"));
        static final StreamCodec<ByteBuf,Transfer> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Transfer::visit, ByteBufCodecs.BOOL, Transfer::departing, Transfer::new);
        public Type<Transfer> type() { return TYPE; }
    }

    public static void register(PayloadRegistrar registrar) {
        registrar.playToClient(TYPE,CODEC,(data,ctx)->OpeningNarration.finale(data.visit,data.ending));
        registrar.playToClient(Transfer.TYPE, Transfer.CODEC,
                (data,ctx)->OpeningNarration.transfer(data.visit, data.departing));
        registrar.playToServer(AlarmRead.TYPE, AlarmRead.CODEC,
                (data,ctx)->PrologueExit.alarmRead((ServerPlayer)ctx.player(),data.visit));
        registrar.playToServer(EpilogueClosed.TYPE, EpilogueClosed.CODEC,
                (data,ctx)->PrologueExit.epilogueClosed((ServerPlayer)ctx.player(),data.visit));
    }
}
