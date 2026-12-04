package com.zonlong.beloong.emote;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.entity.NpcEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 「这条一次性表情我起表了，它的长度是 N tick」（客户端 → 服务端）。
 * <p>
 * <b>为什么必须由客户端申报长度</b>：动画长度和循环类型由客户端读取动画资源，
 * 服务端<b>无从知道</b>一条表情要播多久。所以这里由客户端把"结论"送过来 ——
 * 服务端仍然不解析资产，只是照着这个数字记一条到期计划。
 *
 * <h2>服务端拿它做什么</h2>
 * 记一条待清计划（{@link NpcEmoteExpiryHandler#schedule}），到期把 {@code DATA_EMOTE} 清回 {@code ""}。
 * 于是"这条一次性表情已经播完了"变成**服务端知道的事实**，
 * 此后任何客户端重建实体实例（走远回来 / 换维度 / 断线重连 / 别人中途加入）看到的都是空名字 ⇒ 不再重播。
 *
 * <h2>⚠️ 到期时刻算的是 {@code emoteSetAt + duration}，不是 {@code now + duration}</h2>
 * 客户端在**每次重新追踪**时都会再申报一次（新客户端实体会重新读取播放序号）。
 * 用 {@code now} 的话，玩家在末旁边来回走就会把清除时刻**无限推后 ⇒ 永远清不掉**，
 * 且实机表现是"时好时坏"、极难察觉。见 {@link NpcEntity#emoteSetAt()}。
 *
 * <h2>受理范围</h2>
 * 服务端校验同维度实体、当前表情名、播放序号、实际追踪关系及上报资格。每轮只采纳第一份有效申报。
 * 时长仍来自授权客户端的动画资产，允许正整数时长并钳制到上限。旧播放、重复或无资格的申报静默忽略。
 *
 * @param entityId      那只 NPC 的**网络 id**（服务端据此拿回实体）
 * @param emoteName     申报的那条表情名（服务端会与 {@code npc.emote()} 比对）
 * @param revision      申报对应的播放序号（同名重播也会变化）
 * @param durationTicks 客户端申报的播放时长（tick）
 */
public record NpcEmoteDurationPayload(int entityId, String emoteName, int revision, int durationTicks)
        implements CustomPacketPayload {

    /** 客户端申报的动画时长上限（tick）：10 分钟。载荷是客户端可控输入，不能无限信。 */
    private static final int MAX_DURATION_TICKS = 12_000;

    public static final Type<NpcEmoteDurationPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "npc_emote_duration"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcEmoteDurationPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, NpcEmoteDurationPayload::entityId,
                    ByteBufCodecs.STRING_UTF8, NpcEmoteDurationPayload::emoteName,
                    ByteBufCodecs.VAR_INT, NpcEmoteDurationPayload::revision,
                    ByteBufCodecs.VAR_INT, NpcEmoteDurationPayload::durationTicks,
                    NpcEmoteDurationPayload::new
            ).mapStream(buf -> (ByteBuf) buf);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** 在服务端主线程验证并登记此次播放的首份到期计划。 */
    public static void handleServer(NpcEmoteDurationPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }

        Entity entity = player.serverLevel().getEntity(payload.entityId());
        if (!(entity instanceof NpcEntity npc)) {
            return;
        }
        if (payload.emoteName().isEmpty() || payload.durationTicks() <= 0
                || npc.emoteRevision() != payload.revision() || !npc.emote().equals(payload.emoteName())) {
            return;
        }
        if (!CgCompletionHandler.canReportEmoteDuration(npc, player)
                || !player.serverLevel().getChunkSource().chunkMap.getPlayersWatching(npc).contains(player)) {
            return;
        }

        // ★ 用 emoteSetAt（服务端自己记的"最后要求播它的时刻"），**不是 now** ——
        //   重新追踪会引发重复申报，用 now 会把清除无限推后。见类注释。
        // 时长上限 12000 tick（10 分钟）：客户端可伪造任意 int，而这条计划是"唯一一条"。
        int duration = Math.min(payload.durationTicks(), MAX_DURATION_TICKS);
        long deadline = npc.emoteSetAt() + (long) duration;
        if (deadline < npc.emoteSetAt()) {
            deadline = Long.MAX_VALUE;   // 饱和，避免溢出成负数后"永不到期"
        }
        NpcEmoteExpiryHandler.schedule(npc, payload.emoteName(), payload.revision(), deadline);
    }
}
