package com.zonlong.beloong.dialogue;

import com.zonlong.beloong.BeLoongCore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 「原版进度 NPC 阶段系统」的**唯一判定处** —— 一条回复选项当前是否该显示。
 * <p>
 * 阶段状态存在**原版进度**里（落盘、跨维度、跨死亡、跨重登都由原版负责），本类**只查询完成状态**
 * —— **不发放、也不撤销**进度（查询用原版标准的 {@code getOrStartProgress}，它对尚未被追踪的进度会顺手
 * 登记一条空记录，那是原版查询的固有行为，不是我们在写阶段）：
 * <pre>
 *   可见 ⇔ (start 省略 或 已完成 start) 且 (end 省略 或 未完成 end)
 * </pre>
 * 按**字段**枚举就是四种情况：两个都省略 ⇒ 无约束（恒显示 —— **老数据行为一字不变**）；
 * 只写 start ⇒ 需已完成 start；只写 end ⇒ 需未完成 end；两个都写 ⇒ 需**已完成 start 且未完成 end**。
 * <p>
 * 换成**玩家视角**即三档：未开始（无 start）／进行中（start 已完成、end 未完成，可选可点）／
 * 已完成（end 已完成，选项消失）。"**结束优先于开始**"是这条式子的自然结果，不需要额外分支。
 * <p>
 * <b>判定只在服务端做</b>（{@link NpcDialogueHandler} 生成载荷时、{@link NpcDialogueReplyPayload}
 * 受理点击时各一次）⇒ 客户端既不持有进度 id，也无法伪造或依赖过期的推断。
 * <p>
 * <b>为什么"未知的进度 id"必须与"存在但未完成"分开表达</b>：数据里写错一个 id 时，
 * 若把"查不到"当成"未完成"，那么 {@code end} 那一侧就会 {@code !未完成 == true} ⇒ **提前显示**
 * 本该隐藏的选项。故本类用三态、并让"未知"一律判为**不可见**（fail-closed），同时留一条英文 WARN
 * 让作者能定位（**每个 id 只报一次** —— "只报一次"的做法同 {@code EmoteAnimationLookup}，区别是那边用
 * {@code ConcurrentHashMap.newKeySet()} 而这里是普通 {@code HashSet}：本类只在**服务端主线程**被调用，
 * 单线程访问，普通集合够用）。
 * <p>
 * 设计文档：{@code docs/plans/2026-09-29-npc-advancement-stage-system-design.md}。
 * <p>
 * 2026-10-01 起本类**同时是「NPC 按玩家可见性」的判定入口**（{@code NpcEntity#visibleTo} 用它判断
 * "这个玩家是否已经开始了剧情"）—— 两处共用同一套 fail-closed 语义与"每个 id 只报一次"的 WARN。
 */
public final class NpcDialogueStage {

    private NpcDialogueStage() {
    }

    /** 进度状态三态：{@code UNKNOWN} 表示这个 id 在服务端根本不存在（数据写错）。 */
    private enum StageState {
        UNKNOWN,
        DONE,
        NOT_DONE
    }

    /** 已经报过"进度不存在"的 id —— 每个 id 只报一次，避免右键连点刷屏。 */
    private static final Set<ResourceLocation> WARNED = new HashSet<>();

    /**
     * <b>进度状态的短 TTL 缓存</b>（性能 S2，2026-10-14）。
     * <p>
     * 为什么需要：{@link #stateOf} 会被 {@link #isEarned}（NPC 可见性 —— **每个追踪周期、对范围内每个玩家**
     * 都会调）与 {@link #visible}（打开对话）反复调用，每次都是"一次 id 查 + 一次进度状态查"，
     * 而底层 {@code getOrStartProgress} 还会为未追踪的进度顺手登记空记录。
     * 剧情进度在**一秒之内不会变**，缓存它可以把这条热路径压成一次 Map 查。
     * <p>
     * ⚠️ <b>写侧必须显式失效</b>：我们自己发放/撤回进度后必须调 {@link #invalidate}，
     * 否则序章"授予 root 后下一轮再判"会读到过期值，从而重复清场与重复传送。
     * TTL 只是对**第三方**改动（例如管理员用 {@code /advancement} 命令）的兜底。
     * <p>
     * ⚠️ 只缓存 DONE / NOT_DONE，**不缓存 UNKNOWN**：未知 id 意味着数据写错，
     * 每次都应重新查（也就是每次都会走 {@link #warnUnknown} 的"只报一次"逻辑）。
     */
    private record Cached(StageState state, long checkedAt) {}

    private static final int STATE_CACHE_TTL_TICKS = 20;      // 1 秒
    private static final int STATE_CACHE_MAX_ENTRIES = 4096;  // 超过就顺手清一遍过期项

    private static final Map<String, Cached> STATE_CACHE = new HashMap<>();

    /**
     * 查一个进度的状态（照 {@code StructureEffectHandler} 的既有先例：先取 holder 再判 isDone）。
     * <p>
     * 性能 S2：结果进 {@link #STATE_CACHE}（短 TTL）；UNKNOWN 不入缓存（见缓存字段的注释）。
     */
    private static StageState stateOf(ServerPlayer player, ResourceLocation id) {
        long now = player.serverLevel().getGameTime();
        String key = cacheScope(player) + player.getUUID() + "@" + id;
        Cached cached = STATE_CACHE.get(key);
        if (cached != null) {
            long age = now - cached.checkedAt();
            // age < 0 = 换存档/回档后世界时间回退：旧缓存不可信，必须重算。
            if (age >= 0L && age < STATE_CACHE_TTL_TICKS) {
                return cached.state();
            }
        }

        var holder = player.server.getAdvancements().get(id);
        if (holder == null) {
            STATE_CACHE.remove(key);
            return StageState.UNKNOWN;
        }
        StageState state = player.getAdvancements().getOrStartProgress(holder).isDone()
                ? StageState.DONE
                : StageState.NOT_DONE;
        if (STATE_CACHE.size() >= STATE_CACHE_MAX_ENTRIES) {
            pruneStateCache(now);
        }
        STATE_CACHE.put(key, new Cached(state, now));
        return state;
    }

    /** 丢掉过期项（只在缓存膨胀时调用，避免它无限增长）。 */
    private static void pruneStateCache(long now) {
        for (Iterator<Map.Entry<String, Cached>> it = STATE_CACHE.entrySet().iterator(); it.hasNext(); ) {
            if (now - it.next().getValue().checkedAt() >= STATE_CACHE_TTL_TICKS) {
                it.remove();
            }
        }
    }

    /**
     * 让该玩家的进度状态缓存<b>立刻</b>失效。
     * <p>
     * ⚠️ 我们自己发放或撤回进度之后**必须**调它（见 {@link #STATE_CACHE} 的注释）：
     * 序章"授予 {@code root} ⇒ 下一轮再判"、对账器"撤回后再判"都依赖读到的值是最新的。
     */
    public static void invalidate(ServerPlayer player) {
        String prefix = cacheScope(player) + player.getUUID() + "@";
        STATE_CACHE.keySet().removeIf(key -> key.startsWith(prefix));
    }

    /**
     * 缓存键的"存档作用域"。单机同一个 JVM 里换存档/新世界时 {@code ServerPlayer} 的 UUID 可能相同、
     * 而世界时间会回退 ⇒ 只按 {@code UUID + 进度 id} 做键会命中上一份存档的 DONE。
     */
    private static String cacheScope(ServerPlayer player) {
        return System.identityHashCode(player.server) + "|";
    }

    /**
     * 某个进度该玩家是否**已完成**（公用入口：对话回复可见性与 NPC 按玩家可见性都用它）。
     * <p>
     * fail-closed：id 查不到（数据写错）⇒ 返回 {@code false}，并**每个 id 只报一次**英文 WARN
     * （与 {@link #visible} 同款）。对"锚点可见性"而言这个方向是正确的：查不到 ⇒ 判"未开始"
     * ⇒ 锚点保持可见 ⇒ 事情仍然可做，而不是把玩家关在门外。
     * <p>
     * ⚠️ 调用方注意：NPC 可见性判定会在**每个追踪周期、对范围内每个玩家**调到这里
     * ⇒ 本方法必须**廉价**：自 2026-10-14（性能 S2）起结果走 {@link #STATE_CACHE} 短 TTL 缓存，
     * 热路径退化成一次 Map 查；我们自己发放/撤回进度后要调 {@link #invalidate}（见该缓存注释）。
     * <p>
     * ⚠️ 它**并不是"不写任何东西"**：底层走原版 {@code getOrStartProgress}，对尚未被追踪的进度
     * 会**顺手登记一条空记录**（{@code PlayerAdvancements.java:293-299}）。这是原版查询的固有行为、
     * 也是本类自 {@code visible} 起就一直依赖的写法（见类注释第二段）；它**不改阶段、不发包、
     * 不动实体字段**，只是为该玩家在该进度上建一条幂等的空进度。
     */
    public static boolean isEarned(ServerPlayer player, ResourceLocation id) {
        StageState state = stateOf(player, id);
        if (state == StageState.UNKNOWN) {
            warnUnknown(id);
            return false;
        }
        return state == StageState.DONE;
    }

    /**
     * 这条回复当前是否可见。规则见类注释；任一侧的进度 id 查不到 ⇒ 直接判不可见（fail-closed）。
     */
    public static boolean visible(ServerPlayer player, NpcDialogueEntry.Reply reply) {
        if (reply.startAdvancement().isPresent()) {
            StageState state = stateOf(player, reply.startAdvancement().get());
            if (state == StageState.UNKNOWN) {
                warnUnknown(reply.startAdvancement().get());
                return false;
            }
            if (state != StageState.DONE) {
                return false;
            }
        }

        if (reply.endAdvancement().isPresent()) {
            StageState state = stateOf(player, reply.endAdvancement().get());
            if (state == StageState.UNKNOWN) {
                warnUnknown(reply.endAdvancement().get());
                return false;
            }
            if (state == StageState.DONE) {
                return false;
            }
        }

        return true;
    }

    /**
     * 可见回复在 {@code entry.replies()} 里的**原始下标**（保持数据顺序）。
     * <p>
     * 刻意回传"数据下标"而不是"可见列表下标"：玩家在对话界面打开期间若阶段状态发生变化
     * （例如别处发放了结束进度），可见列表会缩水，用可见下标就会**点错回复**；
     * 带上数据下标后，服务端受理点击时按原表复检即可。
     */
    public static List<Integer> visibleIndices(ServerPlayer player, NpcDialogueEntry entry) {
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < entry.replies().size(); i++) {
            if (visible(player, entry.replies().get(i))) {
                indices.add(i);
            }
        }
        return indices;
    }

    /** 英文 WARN，每个 id 只报一次（项目要求：日志一律纯英文）。 */
    private static void warnUnknown(ResourceLocation id) {
        if (WARNED.add(id)) {
            BeLoongCore.LOGGER.warn(
                    "[BeLoong] npc dialogue reply points at an unknown advancement: {} "
                            + "(the reply stays hidden until the id is fixed)",
                    id);
        }
    }
}
