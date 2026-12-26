package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.dialogue.NpcDialogueStage;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriterionProgress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * <b>私有分身的管家</b> —— 让世界与 {@link NpcStory} 的声明保持一致。
 * <p>
 * 两条路径分工明确（设计 D10）：
 * <ul>
 *   <li><b>事件路径</b>：玩家获得 {@code start_advancement} 时，幂等确保他的分身存在。
 *       开场演出由 {@link NpcPrologueHandler} 发起。</li>
 *   <li><b>声明路径（对账器）</b>：登录 / 低频巡检 / 退出清理 ⇒ 按声明补齐或清除分身。
 *       声明式 ⇒ 幂等、可反复跑、自愈（掉线、重启、数据热重载都不会留下坏状态）。</li>
 * </ul>
 *
 * <h2>为什么生成时机是"获得起点进度那一刻"</h2>
 * 路线指派是靠 {@code LastDialogueNpc}（玩家**最近对话过的那个实体**）解析目标的
 * ⇒ 必须保证"玩家将来对话的那个实体就是他的分身" ⇒ 分身的生成必须**早于**第一次对话。
 * 序章会先准备分身，再授予起点进度。通过指令授予起点进度时，事件入口补齐分身。
 *
 * <h2>为什么在锚点的位置与朝向生成</h2>
 * 玩家视角里那只 mo **一直在原地没动** ⇒ 从"看到公共锚点"切到"看到自己的分身"毫无感知。
 * 这也是"不变量：任一玩家眼里恰好一个"能成立的关键。
 * <p>
 * ⚠️ <b>兜底：找不到锚点时生成在玩家身前 4 格，而不是玩家脚下</b> ——
 * {@code CgContext.of} 在"观察者与锚点水平重合"时判方向退化并返回 {@code null}
 * ⇒ 那样 CG 会直接中止（{@code CgContext} 的退化分支）。
 *
 * <h2>为什么删掉了旧的"±48 就近搜索 {@code MoEntity}"</h2>
 * 旧实现（{@code npcstory/NpcStoryHandler}）是"在世界里碰运气找一个演员"：找不到就只打 WARN 不播，
 * 而且分身出现后还可能挑到**别人的**分身。现在演员是**按需构造**的、引用就在手里
 * ⇒ 那两类问题一起消失（设计 D9）。
 *
 * <h2>对账器的判定表（2026-10-14 重写后：重写设计 D1–D3）</h2>
 * <pre>
 *   start 未获得 ∧ 有分身 ∧ 未在开场准备      ⇒ 孤儿 ⇒ 删除 + WARN
 *   start 已获得 ∧ 无分身                    ⇒ **什么都不做**（能撤进度的调用点**全部**位于
 *                                              {@code removeDouble} 之内，而它同时删分身 ⇒ 撤与删永远成对）
 *   start 已获得 ∧ 有 ∧ 已过期 ∧ 未完成      ⇒ 撤回、删除分身、记为等待重开
 *   离开有效维度                            ⇒ 沿用当前剧情状态
 *   clear_on_logout ∧ 玩家退出             ⇒ 清理 + 未完成则撤回
 *   在线玩家已完成 ∧ keep_after_finish=false ⇒ 只删分身，保留完成记录
 *   在线玩家已完成 ∧ keep_after_finish=true  ⇒ 保留分身和完成记录
 *   同一玩家有多个分身                        ⇒ 优先保留持久登记的当前演员，旧存档等待在线确认
 * </pre>
 * ⚠️ <b>绝不拿"扫不到"当"不存在"</b>：实体查询只覆盖**已加载区块**
 * （{@code getAllEntities()} 只看已追踪实体，被区块卸载的实体不在其中）。
 * 本对账器因此**不对"缺失"做任何推断**（设计 D2）—— 一切清理与撤回都只在**手里真有那只实体**时发生。
 * 超时撤回成功后，服务端记住该玩家正在等待重开，锚点才对该玩家可见。
 */
public class NpcStoryHandler {

    /** 供实体追踪使用。通关依据与开场和分身回收一致，保留分身与否由调用方决定。 */
    public static boolean isFinished(ServerPlayer player, NpcStory story) {
        return StoryProgress.finished(player, story);
    }

    /** 找不到锚点时，在玩家身前多少格生成（水平方向，保持 y 不变）。 */
    private static final double FALLBACK_FORWARD = 4.0D;

    /** 防呆：父链异常长时不无限走（正常链只有 3~4 跳）。 */
    private static final int MAX_CHAIN_STEPS = 64;

    /** 巡检计数器（事件处理器是单例，只注册一次）。 */
    private int tickCounter;
    private final List<WeakReference<NpcEntity>> loadedDoubles = new ArrayList<>();

    /** 已经做过"进度 id 自检"的那次加载代号；-1 = 还没做过（见 {@link #checkStoryIdsOnce}）。 */
    private int checkedReloadStamp = -1;

    /**
     * 引用了**不存在的进度 id** 的剧情（实体类型）。这些剧情是 dead on arrival ——
     * 永远不可能触发（起点 id 错了）或永远走不完撤回链（终点 id 错了）⇒
     * **不给它们生成分身**（计划 T9 要求的 fail-closed），只留那条 ERROR 让人去修数据。
     */
    private final Set<EntityType<?>> storiesWithMissingIds = new java.util.HashSet<>();
    private final Set<UUID> warnedUnknownActors = new java.util.HashSet<>();

    private record StoryOwner(UUID player, ResourceLocation story) {}

    private static final Set<StoryOwner> WARNED_LEGACY_PENDING = new java.util.HashSet<>();
    private static final Set<StoryOwner> REVOKING = new java.util.HashSet<>();

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        NpcDialogueStage.clearCache();
        WARNED_LEGACY_PENDING.clear();
        REVOKING.clear();
        this.warnedUnknownActors.clear();
        loadedDoubles.clear();
    }

    @SubscribeEvent
    public void onAdvancementProgress(AdvancementEvent.AdvancementProgressEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // 普通对话也读取进度；即使剧情关闭，授予和撤回仍应使其缓存失效。
        NpcDialogueStage.invalidate(player);
        boolean enabled = Config.NpcStory.enabled.get();
        ResourceLocation changed = event.getAdvancement().id();
        if (event.getProgressType() == AdvancementEvent.AdvancementProgressEvent.ProgressType.REVOKE) {
            if (!event.getAdvancementProgress().isDone()) {
                NpcStoryLoader.INSTANCE.all().forEach((type, story) -> {
                    if (REVOKING.contains(storyOwner(player, type))) {
                        return;
                    }
                    if (story.startAdvancement().equals(changed)) {
                        PendingStoryRevoke.clearRound(player, type);
                        if (NpcPrologueHandler.requiresOpeningCg(type)) {
                            StoryProgress.resetPrologue(player);
                            discardOwnedDoublesInHost(player, type, story);
                            PendingStoryRevoke.clearWaiting(player, type);
                            NpcPrologueHandler.armAfterManualRootChange(player);
                        }
                    } else if (story.endAdvancement().equals(changed)) {
                        PendingStoryRevoke.setCompleted(player, type, StoryProgress.finished(player, story));
                    }
                });
            }
            return;
        }
        if (event.getProgressType() != AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                || !wasJustCompleted(event)) {
            return;
        }

        if (enabled) {
            checkStoryIdsOnce(player.server);
        }
        for (Map.Entry<EntityType<?>, NpcStory> entry : NpcStoryLoader.INSTANCE.all().entrySet()) {
            EntityType<?> type = entry.getKey();
            NpcStory story = entry.getValue();
            boolean finished = story.endAdvancement().equals(changed) && StoryProgress.finished(player, story);
            if (finished) {
                // 进度本身可以在宿主外完成；即使演员在冷区块，也先记录这一事实。
                PendingStoryRevoke.setCompleted(player, type, true);
            }
            // 关闭系统时照常记录既有轮次的进度变化，否则重新开启后的离线巡检可能使用过时状态。
            if (!enabled || this.storiesWithMissingIds.contains(type)) {
                continue;
            }
            if (finished) {
                PendingStoryRevoke.clearWaiting(player, type);
                PendingStoryRevoke.clearDeferred(player, type);
            }
            boolean start = story.startAdvancement().equals(changed);
            if (start && NpcPrologueHandler.requiresOpeningCg(type)) {
                if (!StoryProgress.finished(player, story)
                        && !NpcDialogueStage.isEarned(player, NpcPrologueHandler.ENTRANCE_DONE)
                        && PendingStoryRevoke.current(player.server, player.getUUID(), type) == null) {
                    PendingStoryRevoke.clearWaiting(player, type);
                    PendingStoryRevoke.clearDeferred(player, type);
                    NpcPrologueHandler.armAfterManualRootChange(player);
                }
                continue;
            }
            if (!isInHost(player, story)) {
                if (start && !PendingStoryRevoke.isWaiting(player, type)
                        && !StoryProgress.finished(player, story)) {
                    PendingStoryRevoke.deferCreation(player, type, story.startAdvancement());
                }
                continue;
            }
            if (start && !PendingStoryRevoke.isWaiting(player, type)
                    && !StoryProgress.finished(player, story)) {
                ensureStartedActor(player, type, story);
            }
            renewLeaseIfMilestone(player, type, story, changed);
        }
    }

    /** ProgressEvent 同时覆盖无 display 的进度，也会在已经完成后添加 OR 条件时触发。 */
    private static boolean wasJustCompleted(AdvancementEvent.AdvancementProgressEvent event) {
        AdvancementProgress progress = event.getAdvancementProgress();
        if (!progress.isDone()) {
            return false;
        }
        return !event.getAdvancement().value().requirements().test(criterion -> {
            CriterionProgress value = progress.getCriterion(criterion);
            return !criterion.equals(event.getCriterionName()) && value != null && value.isDone();
        });
    }

    private static boolean isInHost(ServerPlayer player, NpcStory story) {
        return story.requiredDimension().map(player.level().dimension().location()::equals).orElse(true);
    }

    private static void ensureStartedActor(ServerPlayer player, EntityType<?> type, NpcStory story) {
        if (PendingStoryRevoke.current(player.server, player.getUUID(), type) != null) {
            // 已登记的演员可能在冷区块，不能用已加载索引的缺席判定需要重建。
            PendingStoryRevoke.clearDeferred(player, type);
            return;
        }
        NpcEntity actor = spawnDouble(player, player.serverLevel(), type, story);
        if (actor != null) {
            PendingStoryRevoke.registerActor(player, type, actor.getUUID(), false);
        }
    }

    private void processDeferredCreation(ServerPlayer player) {
        if (!Config.NpcStory.enabled.get()) {
            return;
        }
        for (Map.Entry<ResourceLocation, ResourceLocation> entry : PendingStoryRevoke.deferredFor(player).entrySet()) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(entry.getKey()).orElse(null);
            NpcStory story = type == null ? null : NpcStoryLoader.INSTANCE.get(type);
            if (story == null || this.storiesWithMissingIds.contains(type)) {
                continue;
            }
            if (!entry.getValue().equals(story.startAdvancement()) || PendingStoryRevoke.isWaiting(player, type)
                    || !NpcDialogueStage.isEarned(player, story.startAdvancement())
                    || StoryProgress.finished(player, story)) {
                PendingStoryRevoke.clearDeferred(player, type);
            } else if (isInHost(player, story)) {
                ensureStartedActor(player, type, story);
            }
        }
    }

    /**
     * 加载后**一次性**自检：每条剧情的起点/终点进度是否真实存在。
     * <p>
     * ⚠️ 为什么不在加载期查：进度由 {@code ServerAdvancementManager} 在**同一次重载**里加载，
     * 而重载是并行的监听器图 ⇒ 我们的监听器不保证在它之后跑。所以退一步：
     * 在重载后的第一轮巡检做一次，ERROR 点名到"哪条剧情、缺哪个 id"。
     * <p>
     * 这两个 id 错了就是 dead on arrival：剧情永远不可能触发，撤回时也走不完父链 ⇒ 必须报出来。
     */
    private void checkStoryIdsOnce(MinecraftServer server) {
        int stamp = NpcStoryLoader.INSTANCE.reloadStamp();
        if (stamp == this.checkedReloadStamp) {
            return;
        }
        this.checkedReloadStamp = stamp;
        this.storiesWithMissingIds.clear();
        for (Map.Entry<EntityType<?>, NpcStory> entry : NpcStoryLoader.INSTANCE.all().entrySet()) {
            NpcStory story = entry.getValue();
            for (ResourceLocation id : List.of(story.startAdvancement(), story.endAdvancement())) {
                if (server.getAdvancements().get(id) == null) {
                    BeLoongCore.LOGGER.error(
                            "[BeLoong] npc story for '{}' references advancement '{}' which does not exist"
                                    + " — this story is disabled (no double will be spawned) until the data"
                                    + " pack is fixed",
                            entry.getKey(), id);
                    this.storiesWithMissingIds.add(entry.getKey());
                }
            }
        }
    }

    // ===================== 声明路径：对账 =====================

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (Config.NpcStory.enabled.get() && event.getEntity() instanceof ServerPlayer player) {
            checkStoryIdsOnce(player.server);
            NpcDialogueStage.invalidate(player);
            settleOfflineExpiry(player);
            clearOrphanedRounds(player);
            processDeferredCreation(player);
            reconcileAll(player.server);
        }
    }

    private void clearOrphanedRounds(ServerPlayer player) {
        for (Map.Entry<EntityType<?>, NpcStory> entry : NpcStoryLoader.INSTANCE.all().entrySet()) {
            EntityType<?> type = entry.getKey();
            NpcStory story = entry.getValue();
            PendingStoryRevoke.Round round = PendingStoryRevoke.current(player.server, player.getUUID(), type);
            if (round != null && !this.storiesWithMissingIds.contains(type)
                    && !PendingStoryRevoke.hasPending(player, type) && !PendingStoryRevoke.isWaiting(player, type)
                    && !NpcDialogueStage.isEarned(player, story.startAdvancement())
                    && !StoryProgress.finished(player, story)) {
                PendingStoryRevoke.clearRound(player, type);
                BeLoongCore.LOGGER.warn("[BeLoong] npc story '{}': cleared round '{}' for player '{}' without any"
                                + " matching story progress; the player's advancements were left untouched",
                        story.startAdvancement(), round.id(), player.getGameProfile().getName());
            }
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (Config.NpcStory.enabled.get() && event.getEntity() instanceof ServerPlayer player) {
            checkStoryIdsOnce(player.server);
            processDeferredCreation(player);
        }
    }

    // 加载事件早于 UUID 验证，此时不查世界、不删实体。等本刻结束再确认实际登记的实例。
    @SubscribeEvent
    public void onDoubleLoaded(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && !event.getLevel().isClientSide()
                && event.getEntity() instanceof NpcEntity npc && npc.owner() != null)
            loadedDoubles.add(new WeakReference<>(npc));
    }

    static void discardCompletedDouble(NpcEntity npc, String reason) {
        UUID owner = npc.owner();
        if (owner == null || npc.isRemoved() || !(npc.level() instanceof ServerLevel level)
                || level.getEntity(npc.getUUID()) != npc || NpcPrologueHandler.isPreparing(npc)) return;
        var story = NpcStoryLoader.INSTANCE.get(npc.getType());
        if (story == null || story.keepAfterFinish()
                || !story.requiredDimension().orElse(level.dimension().location()).equals(level.dimension().location())) return;
        var round = PendingStoryRevoke.current(level.getServer(), owner, npc.getType());
        if (round == null || !round.completed() || !round.actor().equals(npc.getUUID())) return;
        npc.discard();
        BeLoongCore.LOGGER.info("[BeLoong] npc story '{}': removed double '{}' of player '{}' (reason: {}, progress revoked: false)",
                story.startAdvancement(), npc.getUUID(), owner, reason);
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        if (!Config.NpcStory.enabled.get()) {
            loadedDoubles.clear();
            return;
        }
        // ⚠️ 自检放在**这里**（enabled 闸门之后、巡检间隔之前，每 tick 一次 O(1) 判 stamp）：
        //   ① 它是数据诊断。⚠️ 2026-10-14 修正措辞：它确实在 enabled 闸门**之后**，
    //      所以**总开关关着时不会诊断** —— 这是刻意的取舍（跑在闸门之前会与"enabled=false
    //      表示整套系统不工作"矛盾）。作者排查数据请先确认 `npc_story.enabled = true`。
        //   ② 重载后 **1 tick 内**就会重算 storiesWithMissingIds —— 否则在下一轮巡检（≤100 tick）之前，
        //      刚被修好的剧情仍被当成缺失 ⇒ 玩家拿到起点却不生成分身（过去还会被 D21 误撤，该机制已删）。
        checkStoryIdsOnce(event.getServer());
        while (!loadedDoubles.isEmpty()) {
            var npc = loadedDoubles.removeLast().get();
            if (npc != null && !storiesWithMissingIds.contains(npc.getType()))
                discardCompletedDouble(npc,"finished_on_load");
        }
        int interval = Math.max(1, Config.NpcStory.reconcileIntervalTicks.get());
        if (++this.tickCounter < interval) {
            return;
        }
        this.tickCounter = 0;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            processDeferredCreation(player);
        }
        reconcileAll(event.getServer());
    }

    /**
     * {@code clear_on_logout = true} 的剧情：玩家退出即清理（未通关则同时撤回，D16）。
     * <p>
     * ⚠️ 按**要求维度**找分身，而不是"玩家退出时所在维度" —— 分身可能留在龙宫里，
     * 而玩家是在主世界退出的。
     * <p>
     * 名字就是"退出即清"的意思 ⇒ 不做"离线宽限"（那需要额外记录退出时刻，等于为一个小开关引入新状态）。
     * 我们的数据用的是 {@code false}（意外断线可续），真正的兜底是租约的时长。
     */
    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer leaving) NpcDialogueStage.invalidate(leaving);
        if (!Config.NpcStory.enabled.get() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        for (Map.Entry<EntityType<?>, NpcStory> entry : NpcStoryLoader.INSTANCE.all().entrySet()) {
            NpcStory story = entry.getValue();
            if (!story.clearOnLogout()) {
                continue;
            }
            ServerLevel level = story.requiredDimension()
                    .map(id -> player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id)))
                    .orElse(player.serverLevel());
            if (level == null) {
                continue;
            }
            // 通关闭环：未通关才撤回（与"租约到期"同款，D16；维度规则已于 2026-10-14 删除）。
            boolean finished = StoryProgress.finished(player, story);
            EntityType<?> type = entry.getKey();
            PendingStoryRevoke.Round round = PendingStoryRevoke.current(player.server, player.getUUID(), type);
            for (NpcEntity npc : doublesOf(player, level, type)) {
                if (round == null && !finished) {
                    warnUnknownActor(npc, story);
                    continue;
                }
                boolean revoke = !finished && round.actor().equals(npc.getUUID());
                removeDouble(npc, story, player, "logout", revoke);
            }
        }
        // ⚠️ 退出时也要做一次"通关即回收"：对账器只遍历**在线**玩家，
        // 若玩家在通关后的那一轮巡检之前下线（clear_on_logout 又是 false），
        // 他的分身就会隐身滞留到下次登录 —— 那正是 keep_after_finish=false 要消除的东西。
        for (Map.Entry<EntityType<?>, NpcStory> entry : NpcStoryLoader.INSTANCE.all().entrySet()) {
            NpcStory story = entry.getValue();
            if (story.keepAfterFinish() || !StoryProgress.finished(player, story)) {
                continue;
            }
            ServerLevel level = story.requiredDimension()
                    .map(id -> player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id)))
                    .orElse(player.serverLevel());
            if (level == null) {
                continue;
            }
            for (NpcEntity npc : doublesOf(player, level, entry.getKey())) {
                removeDouble(npc, story, player, "finished_on_logout", false);   // 只删不撤
            }
        }
    }

    private void reconcileAll(MinecraftServer server) {
        if (!Config.NpcStory.enabled.get()) {
            return;
        }
        for (Map.Entry<EntityType<?>, NpcStory> entry : NpcStoryLoader.INSTANCE.all().entrySet()) {
            reconcileStory(server, entry.getKey(), entry.getValue());
        }
    }

    /**
     * 对一条剧情做一次全量对账。
     * <p>
     * 只遍历已加载 NPC 索引。没有指定宿主的剧情也要检查离线玩家留在常加载区块的分身。
     */
    private void reconcileStory(MinecraftServer server, EntityType<?> type, NpcStory story) {
        // 进度 id 缺失的剧情**整条跳过**：它已是 dead on arrival（见 storiesWithMissingIds 的注释）。
        // 若只挡生成，对账器会每轮都去走一条**走不完的撤回链**（终点进度根本不存在
        // ⇒ 必然再报 ERROR），玩家则停在"已开始 + 无分身"里看着空场景 —— 什么都不做反而更干净。
        if (this.storiesWithMissingIds.contains(type)) {
            return;
        }
        // ⚠️ 索引与 getAllEntities() 一样只含**已加载**实体 ⇒ "没扫到"依旧不等于"不存在"（设计 D2）。
        ResourceLocation host = story.requiredDimension().orElse(null);
        Map<UUID, List<NpcEntity>> byOwner = new LinkedHashMap<>();
        for (NpcEntity npc : LoadedNpcIndex.loaded()) {
            if (npc.getType() != type || npc.owner() == null
                    || (host != null && !host.equals(npc.level().dimension().location()))
                    || NpcPrologueHandler.isPreparing(npc)) {
                continue;
            }
            byOwner.computeIfAbsent(npc.owner(), key -> new ArrayList<>()).add(npc);
        }

        // ⚠️ 先**快照** owner 集合：下面会删实体，边遍历边改会踩 ConcurrentModificationException。
        for (UUID owner : List.copyOf(byOwner.keySet())) {
            ServerPlayer online = server.getPlayerList().getPlayer(owner);
            if (online != null) {
                reconcilePlayer(online, type, story, byOwner.get(owner));
            } else {
                reconcileOffline(server, owner, type, story, byOwner.get(owner));
            }
        }
        // ⚠️ 审查 I1：这里原来还有一段"在线玩家**没有**分身时也要巡检"——
        // 它对应的是已删除的 D21 分支，而 {@code mine.isEmpty()} 现在什么都不做，
        // 于是它每 100 tick × 每条剧情 × 每个无分身玩家白跑两次进度查询，
        // 还会因为 {@code getOrStartProgress} 的懒建行为在这些玩家存档里写下**空进度记录**（隐藏死状态）。
        // 整段已删除：本对账器只处理"此刻**有**分身的主人"。
    }

    private void reconcileOffline(MinecraftServer server, UUID owner, EntityType<?> type, NpcStory story,
                                  List<NpcEntity> loaded) {
        PendingStoryRevoke.Round round = PendingStoryRevoke.current(server, owner, type);
        for (NpcEntity npc : loaded) {
            boolean expired = npc.hasExpired(npc.level().getGameTime());
            if (round == null) {
                // 旧 NBT 的 false 也可能来自缺字段的旧数据。离线时先保留实体，等玩家上线确认。
                if (expired && !npc.keptAfterFinish()) {
                    warnUnknownActor(npc, story);
                }
            } else if (!round.actor().equals(npc.getUUID())) {
                discardStaleActor(npc, story);
            } else if (round.completed()) {
                if (!story.keepAfterFinish()) {
                    npc.discard();
                }
            } else if (expired && PendingStoryRevoke.markExpired(server, owner, type, npc.getUUID())) {
                npc.discard();
            }
        }
    }

    private void warnUnknownActor(NpcEntity npc, NpcStory story) {
        if (this.warnedUnknownActors.add(npc.getUUID())) {
            BeLoongCore.LOGGER.warn("[BeLoong] npc story '{}': preserving legacy double '{}' for player '{}'"
                            + " until its current round can be confirmed; check the save if it remains expired",
                    story.startAdvancement(), npc.getUUID(), npc.owner());
        }
    }

    private static void discardStaleActor(NpcEntity npc, NpcStory story) {
        BeLoongCore.LOGGER.warn("[BeLoong] npc story '{}': discarding a double from an inactive round for player '{}'",
                story.startAdvancement(), npc.owner());
        npc.discard();
    }

    private void reconcilePlayer(ServerPlayer player, EntityType<?> type, NpcStory story, List<NpcEntity> mine) {
        boolean started = NpcDialogueStage.isEarned(player, story.startAdvancement());
        boolean finished = StoryProgress.finished(player, story);
        if (!started && !finished) {
            PendingStoryRevoke.clearRound(player, type);
            for (NpcEntity npc : mine) {
                removeDouble(npc, story, player, "orphan", false);
            }
            return;
        }

        PendingStoryRevoke.Round round = PendingStoryRevoke.current(player.server, player.getUUID(), type);
        if (round == null) {
            // 已加载的旧分身不能证实轮次，即使查询结果只有一只。继续保留旧剧情的交互和续约。
            for (NpcEntity npc : mine) {
                if (finished && !story.keepAfterFinish()) {
                    removeDouble(npc, story, player, "finished", false);
                } else if (finished) {
                    npc.setKeptAfterFinish(true);
                } else if (npc.hasExpired(npc.level().getGameTime())) {
                    warnUnknownActor(npc, story);
                }
            }
            if (finished) {
                PendingStoryRevoke.clearWaiting(player, type);
            }
            return;
        }
        NpcEntity npc = null;
        for (NpcEntity candidate : mine) {
            if (round.actor().equals(candidate.getUUID())) {
                npc = candidate;
            } else {
                discardStaleActor(candidate, story);
            }
        }
        PendingStoryRevoke.setCompleted(player, type, finished);
        if (npc == null) {
            // 当前演员可能仍在未加载的区块，不能据此创建补位演员或撤回。
            return;
        }

        // 通关记录始终保留。仅 keep_after_finish=false 的在线玩家会回收完成剧情的分身。
        if (finished) {
            PendingStoryRevoke.clearWaiting(player, npc.getType());
            if (!story.keepAfterFinish()) {
                removeDouble(npc, story, player, "finished", false);
            } else {
                npc.setKeptAfterFinish(true);
            }
            return;
        }

        long now = npc.level() instanceof ServerLevel level
                ? level.getGameTime()
                : player.serverLevel().getGameTime();

        // 租约到期
        if (npc.hasExpired(now)) {
            if (removeDouble(npc, story, player, "timeout", true)) {
                PendingStoryRevoke.markWaiting(player, npc.getType());
                player.serverLevel().getChunkSource().move(player);
            }
            return;
        }

        warnBeforeExpiry(player, story, npc, now);
    }

    /** 到期前的提示（actionbar）。进入提醒窗口后每次巡检都发，充当倒计时。 */
    private void warnBeforeExpiry(ServerPlayer player, NpcStory story, NpcEntity npc, long now) {
        // ★ S7（2026-10-14 收尾审查）：判据只看**实体自己**记的 expireAt，不看数据里的 isPermanent()。
        // 原因：数据由"限时"改成"永久"后，存量分身的 expireAt 仍是旧值 ⇒ 它照旧会被删+撤，
        // 而用 isPermanent() 判会**掐掉提醒** ⇒ 静默清场。改读实体后，提醒与实际行为始终一致。
        if (npc.expireAt() <= 0L) {
            return;
        }
        long remaining = npc.expireAt() - now;
        if (remaining <= 0L) {
            return;
        }
        // 数据里没写（Optional 空）⇒ 用**全局配置**兜底（设计 D11）；显式写 0 = 不提醒。
        long warn = story.lease().warnBeforeTicks()
                .orElse((long) Config.NpcStory.expiryWarningTicks.get());
        if (warn <= 0L || remaining > warn) {
            return;
        }
        remind(player, story.lease().warnText(), story.lease().warnKey(),
                remaining, "beloong.npc.story.expiring");
    }

    /**
     * 发一条提醒。文案来源**按优先级**：数据里的 {@code warn_text}（字面，优先）⇒
     * {@code warn_key}（翻译键）⇒ 模组内置默认键。
     * <p>
     * ⚠️ 只有"键是否存在"是服务端**无法校验**的一类（{@code lang} 是客户端资源）——
     * 写错时玩家屏幕上会出现原始键名，这是刻意保留的暴露方式（设计 D10）。
     * ⚠️ {@code warn_text} 里写 {@code %s} 才填剩余秒数；不写就是固定文案。
     */
    private void remind(ServerPlayer player, Optional<String> text, Optional<String> key,
                        long remainingTicks, String builtinKey) {
        long seconds = Math.max(1L, remainingTicks / 20L);
        Component message = text
                .map(t -> Component.literal(t.contains("%s") ? t.replace("%s", Long.toString(seconds)) : t))
                .orElseGet(() -> Component.translatable(key.orElse(builtinKey), seconds));
        player.displayClientMessage(message, true);
    }

    // ===================== 清理与撤回 =====================

    /**
     * 删除分身（并按需撤回进度）—— <b>清理与撤回必须原子</b>：
     * 只做一半就会留下"有进度、没分身"（软锁）或"没进度、有分身"（同时看到两个）。
     *
     * @param revoke 是否同时撤回整条剧情链
     */
    private boolean removeDouble(NpcEntity npc, NpcStory story, ServerPlayer player, String reason, boolean revoke) {
        if (revoke && !revokeStory(player, npc.getType(), story)) {
            BeLoongCore.LOGGER.error(
                    "[BeLoong] npc story '{}': could not revoke the story for player '{}' (reason: {})"
                            + " — the double was kept; check the advancement chain",
                    story.startAdvancement(), player.getGameProfile().getName(), reason);
            return false;
        }
        if (revoke) {
            PendingStoryRevoke.clearRound(player, npc.getType());
            CgCompletionHandler.cancelRevokedStory(player, npc);
        }
        npc.discard();
        BeLoongCore.LOGGER.info(
                "[BeLoong] npc story '{}': removed double of player '{}' (reason: {}, progress revoked: {})",
                story.startAdvancement(), player.getGameProfile().getName(), reason, revoke);
        return true;
    }

    /**
     * 一次找最近锚点的扫描结果（候选可由已加载 NPC 索引或全量实体提供）。
     *
     * @param anchor   最近的无主锚点（新分身生成在它处）
     * @param anchors  锚点个数（&gt;1 说明世界被摆错，调用方会 WARN）
     */
    private record AnchorScan(NpcEntity anchor, int anchors) {
    }

    private static AnchorScan scanForAnchor(ServerPlayer player, EntityType<?> type,
                                            Iterable<? extends Entity> candidates) {
        NpcEntity anchor = null;
        double anchorDistance = Double.MAX_VALUE;
        int anchors = 0;
        for (Entity entity : candidates) {
            if (entity.getType() != type || !(entity instanceof NpcEntity npc)) {
                continue;
            }
            if (npc.owner() == null) {
                anchors++;
                double distance = player.distanceToSqr(npc);
                if (distance < anchorDistance) {
                    anchorDistance = distance;
                    anchor = npc;
                }
            }
        }
        return new AnchorScan(anchor, anchors);
    }

    // ===================== 租约续约（设计 D10 / D11，2026-10-14）=====================

    /** 里程碑集合的惰性缓存（键 = 剧情 start id）；随 loader 的 reload stamp 失效。 */
    private static int milestonesStamp = Integer.MIN_VALUE;
    // ★ S17（2026-10-14）：键是 start + "/" + end 的组合**字符串** —— 只用 start 时，
    // 两条剧情同起点（都从 beloong:npc/root 开始）会互相串用里程碑集合。
    private static final Map<String, Set<ResourceLocation>> MILESTONES = new HashMap<>();

    /**
     * 该进度若算"里程碑"⇒ 把**该剧情那只分身**的租约重置为完整一段。
     * <p>
     * 时长取自该剧情自己的 {@code lease.ticks}（{@code story.expiryAt(now)}）—— **绝不硬编码**。
     * 只续"该剧情那只分身"（不得给该玩家的所有分身续约：那会掩盖其它剧情的超期）。
     */
    private static void renewLeaseIfMilestone(ServerPlayer player, EntityType<?> type, NpcStory story,
                                               ResourceLocation earned) {
        if (!story.lease().renewal()) {
            return;
        }
        if (!milestonesOf(player.server, story).contains(earned)) {
            return;
        }
        // 里程碑只可能通过与分身交互拿到 ⇒ 它就在玩家当前维度里。先查索引（S1），再回退一次全量扫描。
        PendingStoryRevoke.Round round = PendingStoryRevoke.current(player.server, player.getUUID(), type);
        Entity entity = round == null ? findLegacyRenewalTarget(player, type) : player.serverLevel().getEntity(round.actor());
        NpcEntity target = entity instanceof NpcEntity npc && npc.getType() == type
                && player.getUUID().equals(npc.owner()) ? npc : null;
        if (target == null) {
            BeLoongCore.LOGGER.warn(
                    "[BeLoong] npc story '{}': milestone '{}' earned by '{}' but their double was not found"
                            + " — the lease was NOT renewed (it may expire while the story is still going)",
                    story.startAdvancement(), earned, player.getGameProfile().getName());
            return;
        }
        long now = player.serverLevel().getGameTime();
        // 到期后仅允许巡检结算，不能被迟到的进度事件续期。
        if (target.hasExpired(now)) return;
        long before = target.expireAt();
        target.setLease(now, story.expiryAt(now));
        BeLoongCore.LOGGER.info(
                "[BeLoong] npc story '{}': lease renewed for player '{}' after milestone '{}' ({} -> {})",
                story.startAdvancement(), player.getGameProfile().getName(), earned, before,
                target.expireAt());
    }

    /** 续约只延长租约。即使旧分身可继续用，也不能借此给它授予撤回进度的权限。 */
    @Nullable
    private static NpcEntity findLegacyRenewalTarget(ServerPlayer player, EntityType<?> type) {
        NpcEntity candidate = null;
        for (NpcEntity npc : LoadedNpcIndex.loadedIn(player.serverLevel())) {
            if (npc.getType() == type && player.getUUID().equals(npc.owner()) && !NpcPrologueHandler.isPreparing(npc)) {
                if (candidate != null) {
                    return null;
                }
                candidate = npc;
            }
        }
        return candidate;
    }


    /**
     * 这条剧情的"里程碑"集合：显式列表优先；否则推导为**剧情链上 start 与 end 之间**的全部进度。
     * <p>
     * ⚠️ 端点（{@code start} / {@code end}）**都不算**里程碑（用户裁定）：只有"推进"才续约。
     * 推导要走 {@code parent()} 链，故惰性做一次并按 reload stamp 缓存。
     * ⚠️ 链走不通（缺环/父关系被改）⇒ **返回空集**（fail-closed，宁可漏续约也不误续）。
     */
    private static Set<ResourceLocation> milestonesOf(MinecraftServer server, NpcStory story) {
        if (story.lease().renewAdvancements().isPresent()) {
            Set<ResourceLocation> chain = chainBetween(server, story);
            Set<ResourceLocation> kept = new LinkedHashSet<>();
            for (ResourceLocation id : story.lease().renewAdvancements().get()) {
                if (chain.contains(id)) {
                    kept.add(id);
                } else {
                    BeLoongCore.LOGGER.warn(
                            "[BeLoong] npc story '{}': renew_advancements lists '{}' which is not on the chain"
                                    + " between start and end — ignored", story.startAdvancement(), id);
                }
            }
            return kept;
        }
        int stamp = NpcStoryLoader.INSTANCE.reloadStamp();
        if (stamp != milestonesStamp) {
            MILESTONES.clear();
            milestonesStamp = stamp;
        }
        // ★ S17（2026-10-14 收尾审查）：键用 start + end 组合 —— 只用 start 时，
        //   两条剧情**同起点**（例如都从 beloong:npc/root 开始）会互相串用里程碑集合。
        String milestoneKey = story.startAdvancement() + "/" + story.endAdvancement();
        Set<ResourceLocation> cached = MILESTONES.get(milestoneKey);
        if (cached != null) {
            return cached;
        }
        Set<ResourceLocation> computed = chainBetween(server, story);
        MILESTONES.put(milestoneKey, computed);
        return computed;
    }

    /**
     * 剧情链上 {@code start} 与 {@code end} **之间**的全部进度 id（两端点**不含**）。
     * <p>
     * 从 {@code end} 的父进度开始沿 {@code parent()} 上溯，直到遇到 {@code start}；走不到 ⇒ 返回空集。
     * 这正是 {@link #revokeStory} 走的那条链，只是方向相反（撤回是 end→start，这里是 end.parent→start）。
     */
    private static Set<ResourceLocation> chainBetween(MinecraftServer server, NpcStory story) {
        Set<ResourceLocation> between = new LinkedHashSet<>();
        AdvancementHolder holder = server.getAdvancements().get(story.endAdvancement());
        if (holder == null) {
            return between;
        }
        holder = holder.value().parent().map(server.getAdvancements()::get).orElse(null);
        while (holder != null && between.size() < MAX_CHAIN_STEPS) {
            if (holder.id().equals(story.startAdvancement())) {
                return between;         // 正常走通：端点被排除在外
            }
            between.add(holder.id());
            holder = holder.value().parent().map(server.getAdvancements()::get).orElse(null);
        }
        BeLoongCore.LOGGER.warn(
                "[BeLoong] npc story '{}': could not walk the parent chain from '{}' back to '{}'"
                        + " — offering NO lease-renewal milestones (fail-closed)",
                story.startAdvancement(), story.endAdvancement(), story.startAdvancement());
        return new LinkedHashSet<>();
    }

    /** 某玩家在某维度里、某类型的私有分身（退出清理用）。 */
    private List<NpcEntity> doublesOf(ServerPlayer player, ServerLevel level, EntityType<?> type) {
        List<NpcEntity> found = new ArrayList<>();
        // 性能 S1：走索引（原来遍历该维度全部已加载实体）。
        for (NpcEntity npc : LoadedNpcIndex.loadedIn(level)) {
            if (npc.getType() == type && player.getUUID().equals(npc.owner())) {
                found.add(npc);
            }
        }
        return found;
    }

    /** 手动撤回带开场 CG 剧情的起点进度时，立即清理宿主维度中残留的旧分身。 */
    private void discardOwnedDoublesInHost(ServerPlayer player, EntityType<?> type, NpcStory story) {
        ServerLevel level = story.requiredDimension()
                .map(id -> player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id)))
                .orElse(player.serverLevel());
        if (level == null) {
            return;
        }
        for (NpcEntity npc : doublesOf(player, level, type)) {
            if (!NpcPrologueHandler.isPreparing(npc)) {
                removeDouble(npc, story, player, "manual_root_revoke", false);
            }
        }
    }

    /** 分身已于离线时移除。序章先结算这条记录，再判断玩家能否自动开场。 */
    static void settleOfflineExpiry(ServerPlayer player) {
        for (ResourceLocation storyId : PendingStoryRevoke.legacyPendingFor(player)) {
            if (WARNED_LEGACY_PENDING.add(new StoryOwner(player.getUUID(), storyId))) {
                BeLoongCore.LOGGER.warn("[BeLoong] npc story '{}': retained a legacy expiry record for player '{}'"
                                + " without an actor or round ID; verify the save before resetting their story",
                        storyId, player.getGameProfile().getName());
            }
        }
        for (var entry : PendingStoryRevoke.pendingFor(player).entrySet()) {
            ResourceLocation storyId = entry.getKey();
            PendingStoryRevoke.Removal removal = entry.getValue();
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(storyId).orElse(null);
            NpcStory story = type == null ? null : NpcStoryLoader.INSTANCE.get(type);
            if (story == null || player.server.getAdvancements().get(story.startAdvancement()) == null
                    || player.server.getAdvancements().get(story.endAdvancement()) == null) {
                continue;
            }
            PendingStoryRevoke.Round round = PendingStoryRevoke.current(player.server, player.getUUID(), type);
            if (round == null || !round.matches(removal)) {
                PendingStoryRevoke.settlePending(player, type, removal, false);
                BeLoongCore.LOGGER.warn("[BeLoong] npc story '{}': ignored an expiry for player '{}' from round '{}'"
                                + " because it did not match the saved current round",
                        storyId, player.getGameProfile().getName(), removal.round());
                continue;
            }
            if (StoryProgress.finished(player, story)) {
                PendingStoryRevoke.setCompleted(player, type, true);
                PendingStoryRevoke.settlePending(player, type, removal, false);
                PendingStoryRevoke.clearWaiting(player, type);
                continue;
            }
            if (!NpcDialogueStage.isEarned(player, story.startAdvancement()) || revokeStory(player, type, story)) {
                PendingStoryRevoke.settlePending(player, type, removal, true);
                player.serverLevel().getChunkSource().move(player);
                BeLoongCore.LOGGER.info("[BeLoong] npc story '{}': settled offline expiry for player '{}'"
                        + " (waiting to restart)", storyId, player.getGameProfile().getName());
            }
        }
    }

    /** 先确认从终点能沿父链走到起点，再逐条撤回。 */
    private static boolean revokeStory(ServerPlayer player, EntityType<?> type, NpcStory story) {
        AdvancementHolder holder = player.server.getAdvancements().get(story.endAdvancement());
        List<AdvancementHolder> chain = new ArrayList<>();
        for (int step = 0; holder != null && step < MAX_CHAIN_STEPS; step++) {
            chain.add(holder);
            if (holder.id().equals(story.startAdvancement())) {
                StoryOwner key = storyOwner(player, type);
                REVOKING.add(key);
                try {
                    CgCompletionHandler.cancelRevokedAdvancements(player, chain);
                    chain.forEach(advancement -> revokeWholeAdvancement(player, advancement));
                    if (NpcPrologueHandler.requiresOpeningCg(type)) StoryProgress.resetPrologue(player);
                } finally {
                    REVOKING.remove(key);
                }
                return true;
            }
            holder = holder.value().parent().map(player.server.getAdvancements()::get).orElse(null);
        }

        BeLoongCore.LOGGER.warn(
                "[BeLoong] npc story '{}': could not walk the parent chain from '{}' back to '{}'"
                        + " — nothing was revoked",
                story.startAdvancement(), story.endAdvancement(), story.startAdvancement());
        return false;
    }

    private static StoryOwner storyOwner(ServerPlayer player, EntityType<?> type) {
        return new StoryOwner(player.getUUID(), BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    /** 撤回一个进度的全部已完成 criterion（原版 {@code /advancement revoke} 同款）。 */
    private static void revokeWholeAdvancement(ServerPlayer player, AdvancementHolder holder) {
        // 性能 S2：撤回后必须让进度状态缓存立刻失效（同 reason 见 NpcDialogueStage#invalidate）。
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
        if (!progress.hasProgress()) {
            return;
        }
        for (String criterion : progress.getCompletedCriteria()) {
            player.getAdvancements().revoke(holder, criterion);
        }
        NpcDialogueStage.invalidate(player);
    }


    /** 序章生成的是临时分身。现有正式轮次无论是否加载，都不能被准备阶段替换。 */
    @Nullable
    static NpcEntity prepareOpeningActor(ServerPlayer player, EntityType<?> type, NpcStory story) {
        if (PendingStoryRevoke.current(player.server, player.getUUID(), type) != null) {
            return null;
        }
        return spawnDouble(player, player.serverLevel(), type, story);
    }

    /**
     * 为明确的新剧情轮次或开场准备生成分身。旧实体由轮次对账回收。
     */
    @Nullable
    private static NpcEntity spawnDouble(ServerPlayer player, ServerLevel level, EntityType<?> type, NpcStory story) {
        // 性能 S1（2026-10-14）：先用"已加载 NPC 索引"（通常个位数）——
        // 这里原来一次遍历该维度**全部**已加载实体，而只为找两只 NPC。
        AnchorScan scan = scanForAnchor(player, type, LoadedNpcIndex.loadedIn(level));
        if (scan.anchor() == null) {
            // ⚠️ 回退：索引只含**已加载**实体，而"锚点"决定新分身生成在哪里 ⇒ 宁可慢一次，也不许漏锚点。
            // 只在"索引里一个锚点都没找到"时执行（正常世界锚点就在入口，索引里一定有）。
            BeLoongCore.LOGGER.info(
                    "[BeLoong] npc story: no anchor for '{}' in the loaded-npc index — falling back to a full"
                            + " entity scan of {} (expected only right after a world/chunk reload)",
                    type, level.dimension().location());
            scan = scanForAnchor(player, type, level.getAllEntities());
        }
        NpcEntity anchor = scan.anchor();
        int anchors = scan.anchors();

        Entity created = type.create(level);
        if (!(created instanceof NpcEntity npc)) {
            BeLoongCore.LOGGER.warn(
                    "[BeLoong] npc story: entity type '{}' could not be created as an NpcEntity"
                            + " — no double was spawned", type);
            return null;
        }

        if (anchor != null) {
            if (anchors > 1) {
                // 设计 §2.4：锚点应当唯一。多于一个说明世界被摆错了（或旧分身丢了归属）
                // ⇒ 取离玩家最近的那个，并把这件事留在日志里。
                BeLoongCore.LOGGER.warn(
                        "[BeLoong] npc story: {} ownerless '{}' found in {} — using the nearest to player '{}'",
                        anchors, type, level.dimension().location(), player.getGameProfile().getName());
            }
            npc.moveTo(anchor.getX(), anchor.getY(), anchor.getZ(), anchor.getYRot(), anchor.getXRot());
            npc.setYHeadRot(anchor.getYRot());
        } else {
            // 兜底：身前 4 格（水平方向）。刻意不用"玩家脚下" —— 见类注释。
            Vec3 look = player.getLookAngle();
            Vec3 forward = new Vec3(look.x, 0.0D, look.z).normalize().scale(FALLBACK_FORWARD);
            Vec3 spot = player.position().add(forward);
            npc.moveTo(spot.x, player.getY(), spot.z, player.getYRot(), 0.0F);
            npc.setYHeadRot(player.getYRot());
            BeLoongCore.LOGGER.warn(
                    "[BeLoong] npc story: no anchor (ownerless '{}') was found in {}"
                            + " — spawned the double {} blocks in front of player '{}' instead",
                    type, level.dimension().location(), (int) FALLBACK_FORWARD,
                    player.getGameProfile().getName());
        }

        long now = level.getGameTime();
        npc.setOwner(player.getUUID());
        // 租约在**生成那一刻**折算成绝对时刻（D14：改数据里的时长不影响已存在的分身）。
        npc.setLease(now, story.expiryAt(now));
        if (!level.addFreshEntity(npc)) {
            BeLoongCore.LOGGER.warn("[BeLoong] npc story: could not add the private double of '{}' for player '{}'",
                    type, player.getGameProfile().getName());
            return null;
        }
        BeLoongCore.LOGGER.info(
                "[BeLoong] npc story: spawned private double of '{}' for player '{}' at {}"
                        + " (lifetime: {}, expires at {})",
                type, player.getGameProfile().getName(), npc.blockPosition(),
                story.describeLifetime(), story.isPermanent() ? "never" : npc.expireAt());
        return npc;
    }
}
