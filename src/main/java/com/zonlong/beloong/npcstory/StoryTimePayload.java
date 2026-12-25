package com.zonlong.beloong.npcstory;

import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** 完整替换当前玩家的视觉环境。只下发正在播放的会话所需的节点。 */
public record StoryTimePayload(ResourceLocation dimension, String source, Target base, Target preview,
                               String session, List<Cue> cues) implements CustomPacketPayload {
    public static final int INHERIT = -2, REAL = -1;
    public static final Target NONE = new Target(INHERIT, INHERIT, 0);
    public static final Target LIVE = new Target(REAL, REAL, 0);

    /** anchor、limit 是相对开场的绝对日刻。负数沿用原固定过渡。 */
    public record Target(int value, int moon, int ticks, int anchor, int limit, int rate) {
        public Target(int value, int moon, int ticks) {
            this(value, moon, ticks, REAL, REAL, 0);
        }

        public Target over(Target lower) {
            return new Target(value == INHERIT ? lower.value : value, moon == INHERIT ? lower.moon : moon, ticks,
                    value == INHERIT ? lower.anchor : anchor, value == INHERIT ? lower.limit : limit,
                    value == INHERIT ? lower.rate : rate);
        }

        static final StreamCodec<ByteBuf, Target> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Target::value, ByteBufCodecs.VAR_INT, Target::moon,
                ByteBufCodecs.VAR_INT, Target::ticks, ByteBufCodecs.VAR_INT, Target::anchor,
                ByteBufCodecs.VAR_INT, Target::limit, ByteBufCodecs.VAR_INT, Target::rate, Target::new);
    }

    /** 台词按组和页号索引，CG 按相对刻索引，组名留空。 */
    public record Cue(String group, int index, Target time) {
        static final StreamCodec<ByteBuf, Cue> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Cue::group, ByteBufCodecs.VAR_INT, Cue::index,
                Target.CODEC, Cue::time, Cue::new);
    }

    public static final Type<StoryTimePayload> TYPE = new Type<>(ResourceLocation.parse("beloong:story_time"));
    public static final StreamCodec<ByteBuf, StoryTimePayload> CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, StoryTimePayload::dimension, ByteBufCodecs.STRING_UTF8, StoryTimePayload::source,
            Target.CODEC, StoryTimePayload::base, Target.CODEC, StoryTimePayload::preview,
            ByteBufCodecs.STRING_UTF8, StoryTimePayload::session, Cue.CODEC.apply(ByteBufCodecs.list()),
            StoryTimePayload::cues, StoryTimePayload::new);

    private static Consumer<StoryTimePayload> receiver = ignored -> {};
    public static void bind(Consumer<StoryTimePayload> handler) { receiver = handler; }
    public static void receive(StoryTimePayload payload, IPayloadContext context) { receiver.accept(payload); }
    public Type<StoryTimePayload> type() { return TYPE; }
}
