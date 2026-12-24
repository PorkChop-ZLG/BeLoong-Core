package com.zonlong.beloong.tutorial;

import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TutorialPayload(UUID visit,String guide,int first,int second,java.util.List<TutorialDefinition.Step> steps) implements CustomPacketPayload {
    public static final Type<TutorialPayload> TYPE = new Type<>(ResourceLocation.parse("beloong:tutorial"));
    private static final StreamCodec<ByteBuf, TutorialDefinition.Step> STEP = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,TutorialDefinition.Step::id, ByteBufCodecs.STRING_UTF8,TutorialDefinition.Step::target,
            ByteBufCodecs.STRING_UTF8,TutorialDefinition.Step::text, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(2)),
            TutorialDefinition.Step::keys, TutorialDefinition.Step::new);
    public static final StreamCodec<ByteBuf,TutorialPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC,TutorialPayload::visit,ByteBufCodecs.STRING_UTF8,TutorialPayload::guide,
            ByteBufCodecs.VAR_INT,TutorialPayload::first,ByteBufCodecs.VAR_INT,TutorialPayload::second,
            STEP.apply(ByteBufCodecs.list(64)),TutorialPayload::steps,TutorialPayload::new);
    public Type<TutorialPayload> type() { return TYPE; }
    public static void receive(TutorialPayload msg,IPayloadContext ctx) {
        com.zonlong.beloong.client.TutorialBridge.receive(msg);
    }
    public record Window(UUID visit,boolean open,int sequence) implements CustomPacketPayload {
        public static final Type<Window> TYPE = new Type<>(ResourceLocation.parse("beloong:tutorial_window"));
        public static final StreamCodec<ByteBuf,Window> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC,Window::visit,ByteBufCodecs.BOOL,Window::open,ByteBufCodecs.VAR_INT,Window::sequence,Window::new);
        public Type<Window> type() { return TYPE; }
        public static void receive(Window msg,IPayloadContext ctx) {
            if (ctx.player() instanceof ServerPlayer p)
                com.zonlong.beloong.npcstory.StoryTutorial.window(p,msg.visit,msg.open,msg.sequence);
        }
    }
}
