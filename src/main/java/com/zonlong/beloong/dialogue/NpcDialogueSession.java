package com.zonlong.beloong.dialogue;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 「这次打开的对话」的服务端会话（**内存态、不落盘**）。
 * <p>
 * 为什么需要它：回复包只带"实体 id + 回复下标"时，服务端无法区分
 * "界面还开着时点的" 与 "界面早已关闭、旧包/改包后来才到的"。于是加了
 * {@code openId}（每次打开对话自增）＋"打开时的可见项快照"：
 * <ul>
 *   <li>旧 {@code openId} ⇒ 直接丢弃（关闭界面/重开对话/重进世界都会让它失效）；</li>
 *   <li>只接受快照里出现过的下标 ⇒ 服务端下发之外的下标一律无效；</li>
 *   <li>快照存的是回复的**内容签名**⇒ {@code /reload} 改了同一下标的回复后，旧包不会误触发新回复；</li>
 *   <li>TTL + 距离（8 格）兜住"开着界面走出去"与"忘了关"。</li>
 * </ul>
 * 会话只保留"每位玩家最近一次"—— 与原界面"同时只有一个"的事实一致。
 */
public final class NpcDialogueSession {

    /** 会话有效期（tick）。界面正常不会开这么久；超时视为陈旧包。 */
    private static final long TTL_TICKS = 1200L;

    /** 允许回包的最大距离（格²）：8 格，略宽于原版交互距离，避免边界抖动误杀。 */
    private static final double MAX_DISTANCE_SQR = 64.0D;

    /**
     * 一次打开的快照。
     *
     * @param npc            被右键实体的 UUID（不是网络 id —— 网络 id 会随重加载变化）
     * @param openId         本次打开的编号，客户端回传后逐字比对
     * @param openedAt       打开时刻（游戏时间）
     * @param replySignature 可见回复：数据下标 → 内容签名
     */
    public record Open(UUID npc, int openId, long openedAt, Map<Integer, String> replySignature) {}

    private static final Map<UUID, Open> CURRENT = new HashMap<>();
    private static int nextOpenId = 1;

    private NpcDialogueSession() {
    }

    /** 登记一次打开；返回下发给客户端的 {@code openId}。同一位玩家的旧会话被覆盖。 */
    static int open(ServerPlayer player, Entity npc, NpcDialogueEntry entry, java.util.List<Integer> visibleIndices) {
        Map<Integer, String> signatures = new LinkedHashMap<>();
        for (int index : visibleIndices) {
            signatures.put(index, signature(entry.replies().get(index)));
        }
        int openId = nextOpenId++;
        CURRENT.put(player.getUUID(), new Open(npc.getUUID(), openId, player.serverLevel().getGameTime(),
                signatures));
        return openId;
    }

    /** 回复的内容签名：任一字段变了（含热重载换掉回复），旧下标就不该再触发。 */
    static String signature(NpcDialogueEntry.Reply reply) {
        return reply.text() + "|" + reply.chatbox() + "|" + reply.group() + "|"
                + reply.index().orElse(0) + "|"
                + reply.startAdvancement().map(ResourceLocation::toString).orElse("") + "|"
                + reply.endAdvancement().map(ResourceLocation::toString).orElse("") + "|"
                + reply.stopEmote();
    }

    /**
     * 校验一个回包是否属于当前会话；通过返回会话（并顺带确认实体就是会话里那只）。
     * <p>
     * 失败一律返回 {@code null}，调用方静默丢弃（载荷是客户端可控输入）。
     */
    @Nullable
    static Open match(ServerPlayer player, int entityId, int openId) {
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
        Entity npc = player.serverLevel().getEntity(entityId);
        if (npc == null || !npc.getUUID().equals(session.npc())) {
            return null;
        }
        if (player.distanceToSqr(npc) > MAX_DISTANCE_SQR) {
            return null;
        }
        return session;
    }

    /** 玩家下线/关闭时清掉（TTL 之外的确定性清理）。 */
    static void clear(ServerPlayer player) {
        CURRENT.remove(player.getUUID());
    }
}
