package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.cg.CgAnimation;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.cg.CgRegistry;
import com.zonlong.beloong.dialogue.NpcDialogueStage;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.registry.ModEntities;
import com.zonlong.beloong.teleport.DimensionTeleport;
import com.zonlong.beloong.teleport.TeleportTarget;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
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
import java.util.Set;
import java.util.UUID;

/** 末的首次开场与超时重开。准备中的分身随开场提交或清理。 */
public final class NpcPrologueHandler {
    private static final ResourceLocation ENTRANCE_DONE = ResourceLocation.parse("beloong:npc/1_0");
    private static final int PREPARATION_TIMEOUT_TICKS = 200;
    private static final float ENTRANCE_YAW = 180.0F;

    private static final Map<UUID, Long> CLIENT_READY_AT = new HashMap<>();
    private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
    private static final Set<UUID> FAILED_AUTOMATIC_OPENINGS = new HashSet<>();

    private static final class Opening {
        private final UUID id = UUID.randomUUID();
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

        private Opening(ServerPlayer player, NpcStory story, CgAnimation cutscene, Vec3 landing, boolean retry) {
            this.player = player;
            this.level = player.serverLevel();
            this.story = story;
            this.cutscene = cutscene;
            this.landing = landing;
            this.retry = retry;
            this.deadline = clock(player) + PREPARATION_TIMEOUT_TICKS;
        }
    }

    private static long clock(ServerPlayer player) {
        return player.server.overworld().getGameTime();
    }

    public static void markClientReady(ServerPlayer player) {
        CLIENT_READY_AT.putIfAbsent(player.getUUID(), clock(player));
    }

    /** 已在准备中，实体跟踪可先把分身发给本人，对账器等本轮提交后再判断进度。 */
    public static boolean isPreparing(NpcEntity npc) {
        Opening opening = OPENINGS.get(npc.owner());
        return opening != null && opening.actor == npc;
    }

    public static boolean isInputLocked(ServerPlayer player) {
        Opening opening = OPENINGS.get(player.getUUID());
        return opening != null && opening.player == player && opening.level == player.serverLevel();
    }

    public static boolean canSeeRetryAnchor(ServerPlayer player, NpcEntity anchor, NpcStory story) {
        return Config.NpcStory.enabled.get() && anchor.getType() == ModEntities.MO.get()
                && !anchor.isPrivate() && anchor.level() == player.level() && isInStoryDimension(player, story)
                && !OPENINGS.containsKey(player.getUUID())
                && PendingStoryRevoke.isWaiting(player, anchor.getType())
                && !NpcDialogueStage.isEarned(player, story.startAdvancement())
                && !NpcDialogueStage.isEarned(player, story.endAdvancement());
    }

    /** 已识别为重开交互时消费右键，包括开场条件暂时不满足的情形。 */
    public static boolean tryRestart(ServerPlayer player, NpcEntity anchor) {
        NpcStory story = NpcStoryLoader.INSTANCE.get(anchor.getType());
        if (story == null || !canSeeRetryAnchor(player, anchor, story)) {
            return false;
        }
        if (canOpen(player)) {
            beginOpening(player, story, true);
        }
        return true;
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        resetPlayer(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player && Config.NpcStory.enabled.get()) {
            NpcStoryHandler.settleOfflineExpiry(player);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        resetPlayer(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Opening opening = OPENINGS.get(player.getUUID());
            if (opening != null && opening.level != player.serverLevel()) {
                abort(opening, "player left the story dimension", true);
            }
            FAILED_AUTOMATIC_OPENINGS.remove(player.getUUID());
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
        CLIENT_READY_AT.clear();
        FAILED_AUTOMATIC_OPENINGS.clear();
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        boolean enabled = Config.NpcStory.enabled.get();
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            Opening opening = OPENINGS.get(player.getUUID());
            try {
                if (opening != null) {
                    tickOpening(opening, enabled);
                } else if (enabled) {
                    if (clock(player) % 20 == 0) {
                        NpcStoryHandler.settleOfflineExpiry(player);
                    }
                    checkAutomaticOpening(player);
                }
            } catch (RuntimeException e) {
                if (opening != null) {
                    abort(opening, "opening tick failed", true);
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
        CLIENT_READY_AT.remove(playerId);
        FAILED_AUTOMATIC_OPENINGS.remove(playerId);
    }

    private static void checkAutomaticOpening(ServerPlayer player) {
        NpcStory story = NpcStoryLoader.INSTANCE.get(ModEntities.MO.get());
        if (story == null || !isInStoryDimension(player, story) || !canOpen(player)) {
            return;
        }

        int delay = Config.NpcStory.prologueDelaySeconds.get() * 20;
        Long readyAt = CLIENT_READY_AT.get(player.getUUID());
        if (readyAt == null ? player.tickCount < delay + Config.NpcStory.readyFallbackGraceSeconds.get() * 20
                : clock(player) - readyAt < delay) {
            return;
        }
        if (!hasAdvancements(player, story) || NpcDialogueStage.isEarned(player, story.endAdvancement())) {
            return;
        }
        if (NpcDialogueStage.isEarned(player, story.startAdvancement())) {
            if (!NpcDialogueStage.isEarned(player, ENTRANCE_DONE)
                    && !CgCompletionHandler.hasPending(player, ENTRANCE_DONE)) {
                awardStart(player, ENTRANCE_DONE);
            }
            return;
        }
        if (FAILED_AUTOMATIC_OPENINGS.contains(player.getUUID())
                || PendingStoryRevoke.isWaiting(player, ModEntities.MO.get()) || CgCompletionHandler.isPlaying(player)) {
            return;
        }

        if (readyAt == null) {
            BeLoongCore.LOGGER.warn("[BeLoong] npc prologue: player '{}' did not report ready before preparation",
                    player.getGameProfile().getName());
        }
        if (!beginOpening(player, story, false)) {
            FAILED_AUTOMATIC_OPENINGS.add(player.getUUID());
        }
    }

    private static boolean beginOpening(ServerPlayer player, NpcStory story, boolean retry) {
        if (CgCompletionHandler.isPlaying(player)) {
            // 仍在看指令触发的 CG 时，等播放结束后再开始序章。
            return false;
        }
        CgAnimation cutscene = story.cg().flatMap(CgRegistry::byName).orElse(null);
        DimensionTransition target = DimensionTeleport.toTarget(player,
                TeleportTarget.toLoongPalace(player.serverLevel()), entity -> entity.fallDistance = 0);
        if (cutscene == null || target == null || !hasAdvancements(player, story)) {
            BeLoongCore.LOGGER.warn("[BeLoong] npc prologue: could not prepare opening for player '{}'",
                    player.getGameProfile().getName());
            return false;
        }
        Opening opening = new Opening(player, story, cutscene, target.pos(), retry);
        if (OPENINGS.putIfAbsent(player.getUUID(), opening) != null) {
            return false;
        }

        try {
            // 先下发锁，在收到原版位置包之前就屏蔽输入。分身准备好后再补发其实体标识。
            sendPreparation(opening);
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

        holdAtLanding(opening);

        if (opening.actor == null) {
            // 等原版加载入口区块的实体，避免把暂时未载入的锚点误判成缺失。
            if (!opening.level.areEntitiesLoaded(new ChunkPos(BlockPos.containing(opening.landing)).toLong())) {
                return;
            }
            for (NpcEntity npc : LoadedNpcIndex.loadedIn(opening.level)) {
                if (npc.getType() == ModEntities.MO.get() && player.getUUID().equals(npc.owner())) {
                    npc.discard();
                }
            }
            opening.actor = NpcStoryHandler.ensureDoubleFor(player, ModEntities.MO.get(), opening.story);
            if (opening.actor == null) {
                abort(opening, "could not create the opening double", true);
                return;
            }
            // 原版只在移动等事件触发时重算追踪资格，玩家此时正被锁定。
            player.serverLevel().getChunkSource().move(player);
            sendPreparation(opening);
        }
        if (opening.refreshActorTracking) {
            opening.refreshActorTracking = false;
            player.serverLevel().getChunkSource().move(player);
        }
    }

    private static void sendPreparation(Opening opening) {
        NpcEntity actor = opening.actor;
        Vec3 pos = opening.landing;
        opening.player.connection.send(new NpcOpeningPreparePayload(opening.id,
                actor == null ? -1 : actor.getId(), actor == null ? opening.id : actor.getUUID(),
                pos.x, pos.y, pos.z, ENTRANCE_YAW, 0));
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
        holdAtLanding(opening);

        if (!playing) {
            opening.cutsceneSent = opening.cutscene.playOpening(player, opening.actor, id) > 0;
            if (!opening.cutsceneSent) {
                abort(opening, "opening cutscene could not start", true);
            }
            return;
        }

        if (!hasAdvancements(player, opening.story) || !CgCompletionHandler.confirmOpeningStarted(player, id)) {
            abort(opening, "opening could not be committed", true);
            return;
        }
        // 先提交 root，再退出准备态，分身在追踪和对账中就不会失去归属。
        awardStart(player, opening.story.startAdvancement());
        PendingStoryRevoke.clearWaiting(player, opening.actor.getType());
        OPENINGS.remove(player.getUUID());
        BeLoongCore.LOGGER.info("[BeLoong] npc prologue: committed opening for player '{}'",
                player.getGameProfile().getName());
    }

    private static void holdAtLanding(Opening opening) {
        ServerPlayer player = opening.player;
        player.setDeltaMovement(Vec3.ZERO);
        if (player.position().distanceToSqr(opening.landing) >= 1.0E-6
                || Math.abs(Mth.wrapDegrees(player.getYRot() - ENTRANCE_YAW)) >= 0.01F
                || Math.abs(player.getXRot()) >= 0.01F) {
            Vec3 pos = opening.landing;
            player.connection.teleport(pos.x, pos.y, pos.z, ENTRANCE_YAW, 0);
        }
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
