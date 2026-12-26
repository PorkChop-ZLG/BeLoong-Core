package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.cg.CgAnimation;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.cg.CgRegistry;
import com.zonlong.beloong.dialogue.NpcDialogueStage;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.entity.PlayerProtection;
import com.zonlong.beloong.registry.ModEntities;
import com.zonlong.beloong.teleport.DimensionTeleport;
import com.zonlong.beloong.teleport.TeleportTarget;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** 末的首次开场与超时重开。准备中的分身随开场提交或清理。 */
public final class NpcPrologueHandler {
    static final ResourceLocation ENTRANCE_DONE = ResourceLocation.parse("beloong:npc/1_0");
    private static final int PREPARATION_TIMEOUT_TICKS = 200;
    private static final float ENTRANCE_YAW = 180.0F;

    private static final Map<UUID, Narration> NARRATIONS = new HashMap<>();
    private static final Set<UUID> NEEDS_DECISION = new HashSet<>();
    private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
    private static final Set<UUID> FAILED_AUTOMATIC_OPENINGS = new HashSet<>();

    /** 阅读阶段无限等待。点击后沿用同一个令牌，准备失败也能精确释放对应的黑幕。 */
    private static final class Narration {
        private final UUID id = UUID.randomUUID();
        private final boolean retry;
        private boolean confirmed;

        private Narration(boolean retry) {
            this.retry = retry;
        }
    }

    private static final class Opening {
        private final UUID id;
        private final ServerPlayer player;
        private final ServerLevel level;
        private final NpcStory story;
        private final CgAnimation cutscene;
        private final Vec3 landing;
        private final boolean retry;
        private final long deadline;
        private NpcEntity actor;
        private boolean cutsceneSent;
        private boolean refreshActorTracking;

        private Opening(ServerPlayer player, NpcStory story, CgAnimation cutscene, Vec3 landing, Narration narration) {
            this.id = narration.id;
            this.player = player;
            this.level = player.serverLevel();
            this.story = story;
            this.cutscene = cutscene;
            this.landing = landing;
            this.retry = narration.retry;
            this.deadline = clock(player) + PREPARATION_TIMEOUT_TICKS;
        }
    }

    private static long clock(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    public static void confirmNarration(ServerPlayer player, UUID token) {
        Narration narration = NARRATIONS.get(player.getUUID());
        if (narration != null && narration.id.equals(token)) {
            narration.confirmed = true;
        }
    }

    private static void invite(ServerPlayer player, boolean retry) {
        Narration narration = new Narration(retry);
        player.connection.send(new NpcClientReadyPayload(Optional.of(narration.id)));
        NARRATIONS.put(player.getUUID(), narration);
    }

    private static void cancelNarration(ServerPlayer player) {
        Narration old = NARRATIONS.remove(player.getUUID());
        if (old != null) {
            player.connection.send(new NpcOpeningReleasePayload(old.id));
        }
    }

    /** 已在准备中，实体跟踪可先把分身发给本人，对账器等本轮提交后再判断进度。 */
    public static boolean isPreparing(NpcEntity npc) {
        Opening opening = OPENINGS.get(npc.owner());
        return opening != null && opening.actor == npc;
    }

    static boolean requiresOpeningCg(EntityType<?> type) {
        return type == ModEntities.MO.get();
    }

    static void armAfterManualRootChange(ServerPlayer player) {
        cancelNarration(player);
        FAILED_AUTOMATIC_OPENINGS.remove(player.getUUID());
    }

    public static boolean canSeeRetryAnchor(ServerPlayer player, NpcEntity anchor, NpcStory story) {
        return NpcScripts.available() && Config.NpcStory.enabled.get() && requiresOpeningCg(anchor.getType())
                && !anchor.isPrivate() && anchor.level() == player.level() && isInStoryDimension(player, story)
                && !OPENINGS.containsKey(player.getUUID())
                && PendingStoryRevoke.isWaiting(player, anchor.getType())
                && !NpcDialogueStage.isEarned(player, story.startAdvancement())
                && !StoryProgress.finished(player, story);
    }

    /** 已识别为重开交互时消费右键，包括开场条件暂时不满足的情形。 */
    public static boolean tryRestart(ServerPlayer player, NpcEntity anchor) {
        NpcStory story = NpcStoryLoader.INSTANCE.get(anchor.getType());
        if (story == null || !canSeeRetryAnchor(player, anchor, story)) {
            return false;
        }
        if (canOpen(player) && !NARRATIONS.containsKey(player.getUUID()) && !CgCompletionHandler.isPlaying(player)) {
            invite(player, true);
        }
        return true;
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        resetPlayer(event.getEntity().getUUID());
        NEEDS_DECISION.add(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        resetPlayer(event.getEntity().getUUID());
        NEEDS_DECISION.add(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        resetPlayer(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            UUID uuid = player.getUUID();
            Opening opening = OPENINGS.get(uuid);
            if (opening != null && opening.level != player.serverLevel()) {
                abort(opening, "player left the story dimension", true);
            }
            cancelNarration(player);
            FAILED_AUTOMATIC_OPENINGS.remove(uuid);
            NEEDS_DECISION.add(uuid);
        }
    }

    @SubscribeEvent
    public void onChunkSent(ChunkWatchEvent.Sent event) {
        Opening opening = OPENINGS.get(event.getPlayer().getUUID());
        if (opening != null && opening.actor != null && opening.level == event.getLevel()
                && opening.actor.chunkPosition().equals(event.getPos())) {
            // 下一个服务端 tick 再补跟踪，避免在原版发区块过程中改动区块发送队列。
            opening.refreshActorTracking = true;
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        OPENINGS.clear();
        NARRATIONS.clear();
        NEEDS_DECISION.clear();
        FAILED_AUTOMATIC_OPENINGS.clear();
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        boolean enabled = Config.NpcStory.enabled.get();
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            Opening opening = OPENINGS.get(player.getUUID());
            try {
                PlayerProtection.tick(player);
                if (opening != null) {
                    tickOpening(opening, enabled);
                } else {
                    if (enabled && clock(player) % 20 == 0) {
                        NpcStoryHandler.settleOfflineExpiry(player);
                    }
                    tickNarration(player, enabled);
                }
                // 首次进入、换维度和重生都明确放行无资格玩家，不让他们等待客户端超时。
                UUID id = player.getUUID();
                if (NEEDS_DECISION.remove(id) && !NARRATIONS.containsKey(id) && !OPENINGS.containsKey(id)) {
                    player.connection.send(new NpcClientReadyPayload(Optional.empty()));
                }
            } catch (RuntimeException e) {
                if (opening != null) {
                    abort(opening, "opening tick failed", true);
                } else {
                    cancelNarration(player);
                }
                BeLoongCore.LOGGER.error("[BeLoong] npc prologue: failed to process player '{}'",
                        player.getGameProfile().getName(), e);
            }
        }
    }

    private static void resetPlayer(UUID playerId) {
        Opening opening = OPENINGS.get(playerId);
        if (opening != null) {
            abort(opening, "player disconnected", false);
        }
        NARRATIONS.remove(playerId);
        NEEDS_DECISION.remove(playerId);
        FAILED_AUTOMATIC_OPENINGS.remove(playerId);
    }

    // 时间预备不等待首个输入，也不触发授予进度、生成或 CG。
    static boolean preparingTime(ServerPlayer p, NpcScripts.Line line) {
        var id = p.getUUID();
        var story = NpcStoryLoader.INSTANCE.get(ModEntities.MO.get());
        if (story == null || !story.startAdvancement().toString().equals(line.start)
                || !isInStoryDimension(p,story) || !hasAdvancements(p,story) || StoryProgress.finished(p,story)) return false;
        if (OPENINGS.containsKey(id) || NARRATIONS.containsKey(id)) return true;
        return canOpen(p) && !FAILED_AUTOMATIC_OPENINGS.contains(id)
                && !PendingStoryRevoke.isWaiting(p, ModEntities.MO.get())
                && (!NpcDialogueStage.isEarned(p,story.startAdvancement())
                    || !NpcDialogueStage.isEarned(p,ENTRANCE_DONE)
                    && PendingStoryRevoke.current(p.server,id,ModEntities.MO.get()) == null);
    }

    private static void tickNarration(ServerPlayer player, boolean enabled) {
        UUID uuid = player.getUUID();
        NpcStory story = NpcStoryLoader.INSTANCE.get(ModEntities.MO.get());
        Narration narration = NARRATIONS.get(uuid);
        if (!enabled || !NpcScripts.available() || story == null || !isInStoryDimension(player,story)
                || !canOpen(player) || !hasAdvancements(player,story) || StoryProgress.finished(player,story)) {
            cancelNarration(player);
            return;
        }
        if (NpcDialogueStage.isEarned(player,story.startAdvancement())) {
            if (NpcDialogueStage.isEarned(player,ENTRANCE_DONE)) {
                cancelNarration(player);
                return;
            }
            if (PendingStoryRevoke.current(player.server,uuid,ModEntities.MO.get()) != null) {
                cancelNarration(player);
                if (!CgCompletionHandler.hasPending(player,ENTRANCE_DONE)) awardStart(player,ENTRANCE_DONE);
                return;
            }
            // 外部授予 root 且未登记本轮分身时，仍经由旁白和开场 CG。
        }
        boolean waiting = PendingStoryRevoke.isWaiting(player,ModEntities.MO.get());
        if (CgCompletionHandler.isPlaying(player) || (narration == null || !narration.retry)
                && (waiting || FAILED_AUTOMATIC_OPENINGS.contains(uuid))
                || narration != null && narration.retry && !waiting) {
            cancelNarration(player);
            return;
        }
        if (narration == null) {
            invite(player,false);
        } else if (narration.confirmed) {
            if (beginOpening(player, story, narration)) NARRATIONS.remove(uuid);
            else {
                cancelNarration(player);
                if (!narration.retry) FAILED_AUTOMATIC_OPENINGS.add(uuid);
            }
        }
    }

    private static boolean beginOpening(ServerPlayer player, NpcStory story, Narration narration) {
        if (CgCompletionHandler.isPlaying(player)
                || PendingStoryRevoke.current(player.server, player.getUUID(), ModEntities.MO.get()) != null) {
            // 仍在看指令触发的 CG 时，等播放结束后再开始序章。
            return false;
        }
        CgAnimation cutscene = story.cg().flatMap(CgRegistry::byName).orElse(null);
        DimensionTransition target = DimensionTeleport.toTarget(player,
                TeleportTarget.toLoongPalace(player.serverLevel()), entity -> entity.fallDistance = 0);
        if (cutscene == null || target == null || !hasAdvancements(player, story)) {
            BeLoongCore.LOGGER.warn("[BeLoong] npc prologue: could not prepare opening for player '{}'"
                            + " (cg: {}, entrance found: {})",
                    player.getGameProfile().getName(), story.cg().orElse("<missing>"), target != null);
            return false;
        }
        Opening opening = new Opening(player, story, cutscene, target.pos(), narration);
        if (OPENINGS.putIfAbsent(player.getUUID(), opening) != null) {
            return false;
        }

        try {
            DimensionTransition facingNorth = new DimensionTransition(target.newLevel(), target.pos(), Vec3.ZERO,
                    ENTRANCE_YAW, 0, target.postDimensionTransition());
            if (player.changeDimension(facingNorth) == null) {
                abort(opening, "entrance teleport was rejected", true);
                return false;
            }
            player.setDeltaMovement(Vec3.ZERO);
            player.setYHeadRot(ENTRANCE_YAW);
            player.serverLevel().getChunkSource().move(player);
            return true;
        } catch (RuntimeException e) {
            abort(opening, "could not send opening preparation", true);
            BeLoongCore.LOGGER.warn("[BeLoong] npc prologue: failed to send opening to player '{}'",
                    player.getGameProfile().getName(), e);
            return false;
        }
    }

    private static void tickOpening(Opening opening, boolean enabled) {
        ServerPlayer player = opening.player;
        if (!enabled || !canOpen(player) || opening.level != player.serverLevel()
                || clock(player) >= opening.deadline || (opening.actor != null && !opening.actor.isAlive())) {
            abort(opening, "opening preparation expired or was interrupted", true);
            return;
        }

        if (opening.actor == null) {
            // 等原版加载入口区块的实体，避免把暂时未载入的锚点误判成缺失。
            if (!opening.level.areEntitiesLoaded(new ChunkPos(BlockPos.containing(opening.landing)).toLong())) {
                return;
            }
            opening.actor = NpcStoryHandler.prepareOpeningActor(player, ModEntities.MO.get(), opening.story);
            if (opening.actor == null) {
                abort(opening, "could not create the opening double", true);
                return;
            }
            // 表演者的动画被推迟时，先藏起来再让客户端准备 —— 否则淡入黑场里会看到站立姿势。
            // 之后由 CgCompletionHandler 在动画起播的同一 tick 取消隐藏（任何中断路径都会清掉）。
            if (opening.cutscene.hidesActorBeforeAnimation()) {
                opening.actor.setCutsceneHidden(true);
            }
            // 生成时开场记录尚未绑定实体，主动刷新一次跟踪资格。
            player.serverLevel().getChunkSource().move(player);
            player.connection.send(new NpcOpeningPreparePayload(opening.id, opening.actor.getId(),
                    opening.actor.getUUID()));
        }
        if (opening.refreshActorTracking) {
            opening.refreshActorTracking = false;
            player.serverLevel().getChunkSource().move(player);
        }
    }

    /** 两种确认都必须属于当前玩家、本轮开场与当前阶段。 */
    public static void onOpeningSignal(ServerPlayer player, UUID id, boolean playing) {
        Opening opening = OPENINGS.get(player.getUUID());
        if (opening == null || opening.player != player || !opening.id.equals(id) || opening.actor == null
                || !opening.actor.isAlive() || !canOpen(player) || opening.level != player.serverLevel()
                || !Config.NpcStory.enabled.get() || clock(player) >= opening.deadline
                || playing != opening.cutsceneSent) {
            return;
        }
        if (!playing) {
            opening.cutsceneSent = opening.cutscene.playOpening(player, opening.actor, id, opening.landing) > 0;
            if (!opening.cutsceneSent) {
                abort(opening, "opening cutscene could not start", true);
            }
            return;
        }

        EntityType<?> type = opening.actor.getType();
        if (!hasAdvancements(player, opening.story)
                || PendingStoryRevoke.current(player.server, player.getUUID(), type) != null
                || !CgCompletionHandler.confirmOpeningStarted(player, id)) {
            abort(opening, "opening could not be committed", true);
            return;
        }
        // 先登记本轮演员，授予 root 触发的进度事件才不会再生成一只分身。
        PendingStoryRevoke.registerActor(player, type, opening.actor.getUUID(), false);
        awardStart(player, opening.story.startAdvancement());
        StoryProgress.opening(player);
        PendingStoryRevoke.clearWaiting(player, type);
        OPENINGS.remove(player.getUUID());
        BeLoongCore.LOGGER.info("[BeLoong] npc prologue: committed opening for player '{}'",
                player.getGameProfile().getName());
    }

    private static void abort(Opening opening, String reason, boolean notifyClient) {
        ServerPlayer player = opening.player;
        if (!OPENINGS.remove(player.getUUID(), opening)) {
            return;
        }
        CgCompletionHandler.cancelOpening(player, opening.id);
        if (opening.actor != null) {
            opening.actor.discard();
        }
        if (!opening.retry) {
            FAILED_AUTOMATIC_OPENINGS.add(player.getUUID());
        }
        if (notifyClient) {
            try {
                player.connection.send(new NpcOpeningReleasePayload(opening.id));
                player.serverLevel().getChunkSource().move(player);
            } catch (RuntimeException e) {
                BeLoongCore.LOGGER.debug("[BeLoong] npc prologue: could not send opening release", e);
            }
        }
        BeLoongCore.LOGGER.info("[BeLoong] npc prologue: aborted opening for player '{}': {}",
                player.getGameProfile().getName(), reason);
    }

    private static boolean canOpen(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isPassenger();
    }

    private static boolean isInStoryDimension(ServerPlayer player, NpcStory story) {
        return story.requiredDimension().filter(player.level().dimension().location()::equals).isPresent();
    }

    private static boolean hasAdvancements(ServerPlayer player, NpcStory story) {
        return player.server.getAdvancements().get(story.startAdvancement()) != null
                && player.server.getAdvancements().get(story.endAdvancement()) != null
                && player.server.getAdvancements().get(ENTRANCE_DONE) != null;
    }

    private static void awardStart(ServerPlayer player, ResourceLocation id) {
        AdvancementHolder holder = player.server.getAdvancements().get(id);
        if (holder != null) {
            for (String criterion : holder.value().criteria().keySet()) {
                player.getAdvancements().award(holder, criterion);
            }
            NpcDialogueStage.invalidate(player);
        }
    }
}
