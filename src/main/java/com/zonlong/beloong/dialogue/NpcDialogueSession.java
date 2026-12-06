package com.zonlong.beloong.dialogue;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 服务端主线程上的临时对话会话。每位玩家只保留最近一次打开及实际可见的回复。 */
public final class NpcDialogueSession {

    /** 会话有效期（tick）。界面正常不会开这么久；超时视为陈旧包。 */
    private static final long TTL_TICKS = 1200L;

    /** 允许回包的最大距离（格²）：8 格，略宽于原版交互距离，避免边界抖动误杀。 */
    private static final double MAX_DISTANCE_SQR = 64.0D;

    /** 保留每个可见下标的完整不可变回复值，供数据重载后比较。 */
    record Open(UUID npc, ResourceKey<Level> dimension, int openId, long openedAt,
                Map<Integer, NpcDialogueEntry.Reply> replies) {}

    private static final Map<UUID, Open> CURRENT = new HashMap<>();
    private static int nextOpenId = 1;

    private NpcDialogueSession() {
    }

    /** 登记一次打开；返回下发给客户端的 {@code openId}。同一位玩家的旧会话被覆盖。 */
    static int open(ServerPlayer player, Entity npc, NpcDialogueEntry entry, List<Integer> visibleIndices) {
        Map<Integer, NpcDialogueEntry.Reply> replies = new HashMap<>();
        for (int index : visibleIndices) {
            replies.put(index, entry.replies().get(index));
        }
        int openId = nextOpenId++;
        CURRENT.put(player.getUUID(), new Open(npc.getUUID(), player.serverLevel().dimension(), openId,
                player.serverLevel().getGameTime(), Map.copyOf(replies)));
        return openId;
    }

    /** 匹配本次打开的实体、维度和距离，并清理已过期的会话。 */
    @Nullable
    static Open match(ServerPlayer player, Entity npc, int openId) {
        Open session = CURRENT.get(player.getUUID());
        if (session == null || session.openId() != openId) {
            return null;
        }
        long now = player.serverLevel().getGameTime();
        long age = now - session.openedAt();
        if (age < 0L || age > TTL_TICKS) {
            CURRENT.remove(player.getUUID());
            return null;
        }
        if (!session.dimension().equals(player.serverLevel().dimension()) || !session.npc().equals(npc.getUUID())
                || player.distanceToSqr(npc) > MAX_DISTANCE_SQR) {
            return null;
        }
        return session;
    }

    /** 所有回复验证通过后消费会话，确保副作用只执行一次。 */
    static boolean consume(ServerPlayer player, Open session) {
        return CURRENT.remove(player.getUUID(), session);
    }

    /** 界面关闭只清理对应的会话，防止延迟的取消请求关闭新对话。 */
    static void cancel(ServerPlayer player, int openId) {
        Open session = CURRENT.get(player.getUUID());
        if (session != null && session.openId() == openId) {
            consume(player, session);
        }
    }

    /** 玩家下线时清理会话。 */
    static void clear(ServerPlayer player) {
        CURRENT.remove(player.getUUID());
    }
}
