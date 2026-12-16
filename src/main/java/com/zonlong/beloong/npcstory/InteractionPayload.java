package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.client.NpcInteraction;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.List;
import java.util.UUID;

/** 只同步附近的可用入口。服务器不向客户端下发动作、指令或隐藏的剧情选项。 */
public record InteractionPayload(List<Target> targets) implements CustomPacketPayload {
    public record Target(int entity, UUID uuid, String name, String icon, int flags, float range) {
        static final StreamCodec<ByteBuf, Target> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Target::entity, net.minecraft.core.UUIDUtil.STREAM_CODEC, Target::uuid,
                ByteBufCodecs.STRING_UTF8, Target::name, ByteBufCodecs.STRING_UTF8, Target::icon,
                ByteBufCodecs.VAR_INT, Target::flags, ByteBufCodecs.FLOAT, Target::range, Target::new);
    }
    public static final int KEY = 1, RIGHT = 2, PROMPT = 4, EMPTY = 8;
    public static final Type<InteractionPayload> TYPE = new Type<>(ResourceLocation.parse("beloong:npc_targets"));
    public static final StreamCodec<ByteBuf, InteractionPayload> CODEC = Target.CODEC
            .apply(ByteBufCodecs.list()).map(InteractionPayload::new, InteractionPayload::targets);
    public Type<InteractionPayload> type() { return TYPE; }
    public static void receive(InteractionPayload data, IPayloadContext ctx) {
        NpcInteraction.targets(data.targets);
    }

    public record Talk(int entity, UUID uuid, boolean right) implements CustomPacketPayload {
        public static final Type<Talk> TYPE = new Type<>(ResourceLocation.parse("beloong:npc_talk"));
        public static final StreamCodec<ByteBuf, Talk> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Talk::entity, net.minecraft.core.UUIDUtil.STREAM_CODEC, Talk::uuid, ByteBufCodecs.BOOL, Talk::right, Talk::new);
        public Type<Talk> type() { return TYPE; }
        public static void receive(Talk data, IPayloadContext ctx) {
            if (ctx.player() instanceof ServerPlayer p) {
                var e = p.serverLevel().getEntity(data.entity);
                if (e != null && data.uuid.equals(e.getUUID())) ScriptTalk.open(p,e,data.right);
            }
        }
    }

    public record Voice(String chatbox, String text, int token) implements CustomPacketPayload {
        public static final Type<Voice> TYPE = new Type<>(ResourceLocation.parse("beloong:npc_voice"));
        public static final StreamCodec<ByteBuf, Voice> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Voice::chatbox, ByteBufCodecs.STRING_UTF8, Voice::text, ByteBufCodecs.VAR_INT, Voice::token, Voice::new);
        public Type<Voice> type() { return TYPE; }
        public static void receive(Voice data, IPayloadContext ctx) {
            NpcInteraction.voice(data);
        }
    }

    /** 仅确认提示，不接受来自客户端的剧情 ID、幕或目标。 */
    public record Acknowledge(int token) implements CustomPacketPayload {
        public static final Type<Acknowledge> TYPE = new Type<>(ResourceLocation.parse("beloong:npc_voice_ack"));
        public static final StreamCodec<ByteBuf,Acknowledge> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,Acknowledge::token,Acknowledge::new);
        public Type<Acknowledge> type() { return TYPE; }
        public static void receive(Acknowledge data, IPayloadContext ctx) {
            if (ctx.player() instanceof ServerPlayer p) ScriptTalk.confirm(p,data.token);
        }
    }
}
