package com.zonlong.beloong.dialogue;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 记录玩家最近一次成功提交对话回复时选择的 NPC（服务端内存态）。
 * <p>
 * 存在的原因：ChatBox 的选项 {@code click} 是以**玩家**身份执行命令的，命令里**无法**表达
 * "玩家正在对话的那个 NPC"（{@code @e[...]} 选不出来）⇒ 只能由我们这边把这件事记下来，
 * 让 {@code /beloong route <名>} 用"哪个玩家、最近跟谁对话"来定位目标。
 * <p>
 * {@link NpcDialogueReplyPayload} 验证并消费当前会话后，在交给 ChatBox 前更新目标。
 * 仅打开、关闭或阅读没有回复选项的对话均不更新路线目标。
 * <p>
 * 存 <b>UUID</b> 而不是实体 id：实体 id 只在加载期间有效，UUID 才是稳定的身份。
 * 内存态、不落盘：它与"当前这次对话"绑定，重启后本就该忘掉（用户没有对话过，命令也就无从触发）。
 */
public final class LastDialogueNpc {

    private static final Map<UUID, UUID> LAST = new HashMap<>();

    /**
     * 公开构造器：本类同时是**事件处理器**（{@code PlayerLoggedOutEvent} 清理映射），
     * 需要被 {@code BeLoongCore} 实例化后注册到事件总线 —— 与项目里其它
     * {@code new XxxHandler()} 的用法一致（例如 {@code NpcDialogueHandler}）。
     * 映射与查询方法本身仍是静态的。
     */
    public LastDialogueNpc() {}

    /**
     * 玩家退出时把他的映射删掉。
     * <p>
     * ⚠️ 不删的话：玩家重登后若直接执行 {@code /beloong route}（没再右键任何 NPC），
     * 会命中**上一次会话**记下的那只 NPC。映射本身以 UUID 为键 ⇒ 规模天然被玩家数限住，
     * 但仍要随退出清理，否则"上次会话的 NPC"这种跨会话残留会让人很难理解。
     */
    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player) {
            NpcDialogueSession.clear(player);
        }
    }

    /** 在交给 ChatBox 之前记录完成回复的 NPC。 */
    public static void remember(ServerPlayer player, Entity npc) {
        LAST.put(player.getUUID(), npc.getUUID());
    }

    /**
     * 解析出"该玩家最近对话过的 NPC"的实体；找不到返回 {@code null}（调用方必须报错，不能静默）。
     * <p>
     * 先查玩家**当前维度**（刚提交回复时玩家与 NPC 在同一维度），再兜底遍历其它维度
     * （玩家在两 tick 之间换了维度这种极小概率）。实体已卸载 ⇒ 返回 null。
     */
    @Nullable
    public static Entity resolve(ServerPlayer player) {
        UUID id = LAST.get(player.getUUID());
        if (id == null) {
            return null;
        }
        Entity found = player.serverLevel().getEntity(id);
        if (found != null) {
            return found;
        }
        for (ServerLevel level : player.server.getAllLevels()) {
            if (level == player.serverLevel()) {
                continue;
            }
            found = level.getEntity(id);
            if (found != null) {
                return found;
            }
        }
        return null;
    }
}
