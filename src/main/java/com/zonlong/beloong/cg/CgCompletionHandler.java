package com.zonlong.beloong.cg;

import com.finderfeed.fdlib.FDLibCalls;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.dialogue.NpcDialogueStage;
import com.zonlong.beloong.emote.NpcEmoteExpiryHandler;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.entity.ai.NpcLookControl;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.util.Mth;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 记录正在播放的 CG，统一处理完成进度、演出表情和自动注视的生命周期。 */
public final class CgCompletionHandler {
    private static final int COMPLETION_GRACE_TICKS = 200;

    /** 服务端已换算成绝对游戏时刻的表情串联任务项。 */
    record ScheduledEmote(long triggerAt, String animationName, int playbackMode) {}

    /**
     * 独立的表演对象绝不加入世界，客户端仍只有原来的锚点。只把表演对象的动作、朝向
     * 差量发给当前观众，其他玩家继续看到公共 NPC，或各自的演出。退出时恢复跟踪。
     */
    private record Projection(ServerPlayer viewer, NpcEntity anchor, BooleanSupplier valid, Runnable completed) {
        boolean available(@Nullable ProjectionWatchers<NpcEntity, ServerPlayer> watchers) {
            if (!anchor.isAlive() || anchor.level() != viewer.level() || !valid.getAsBoolean()) return false;
            return watchers == null ? viewer.serverLevel().getChunkSource().chunkMap.getPlayersWatching(anchor).contains(viewer)
                    : watchers.contains(anchor,viewer);
        }

        void sync(NpcEntity actor, boolean reset) {
            if (!anchor.isAlive() || anchor.level() != viewer.level() || !viewer.connection.isAcceptingMessages()) return;
            var dirty = actor.getEntityData().packDirty();
            if (dirty != null) viewer.connection.send(new ClientboundSetEntityDataPacket(anchor.getId(),dirty));
            if (reset) {
                viewer.connection.send(new ClientboundMoveEntityPacket.Rot(anchor.getId(),
                        (byte)Mth.floor(anchor.getYRot()*256/360), (byte)Mth.floor(anchor.getXRot()*256/360), anchor.onGround()));
                viewer.connection.send(new ClientboundRotateHeadPacket(anchor,(byte)Mth.floor(anchor.getYHeadRot()*256/360)));
            }
        }
    }

    /** A private actor is already tracked by its owner. No public projection or advancement. */
    public static void playOwned(ServerPlayer viewer, NpcEntity actor, CgAnimation cg,
                                 BooleanSupplier valid, Runnable completed) {
        if (!actor.isPrivate() || !valid.getAsBoolean() || cg.play(viewer,actor) <= 0) return;
        var playback = BY_VIEWER.get(viewer.getUUID());
        if (playback == null || playback.actor != actor) return;
        playback.valid = valid;
        playback.completed = completed;
    }

    public static void playProjected(ServerPlayer viewer, NpcEntity anchor, CgAnimation cg,
                                     BooleanSupplier valid, Runnable completed) {
        if (isPlaying(viewer) || !(anchor.getType().create(viewer.serverLevel()) instanceof NpcEntity actor)) return;
        actor.copyPosition(anchor);
        actor.getEntityData().packDirty(); // 不把构造期属性覆盖到真实锚点。
        if (cg.play(viewer,actor) <= 0) return;
        var playback = BY_VIEWER.get(viewer.getUUID());
        if (playback == null || playback.actor != actor) return;
        playback.projection = new Projection(viewer,anchor,valid,completed);
        playback.projection.sync(actor,false);
    }

    private static final class Playback {
        @Nullable private Projection projection;
        @Nullable private BooleanSupplier valid;
        @Nullable private Runnable completed;
        private final UUID id;
        private final UUID viewer;
        private final ServerLevel level;
        private final String name;
        private final int durationTicks;
        @Nullable private final ResourceLocation advancement;
        @Nullable private final NpcEntity actor;
        private boolean awaitingOpeningConfirmation;
        private long deadline;
        @Nullable private Integer emoteRevision;
        /** 尚未到点触发的表情动画；{@code null} = 没有排队的动画。 */
        @Nullable private String pendingAnimation;
        /** 表情动画应当被触发的游戏时刻（tick）。 */
        private final long animationTriggerAt;
        /** 本场演出当前是否仍持有演员的隐藏标记（取消隐藏后置 false）。 */
        private boolean hidActor;
        /** 演员解除隐藏的游戏时刻（tick）。 */
        private final long revealAt;
        /** 演员现身时是否先以第 0 帧静止定格等待解冻。 */
        private final boolean freezeFirstFrame;
        /** 动画播完后是否保持末帧直至服务端在黑场内清除。 */
        private final boolean holdLastFrame;
        /** 本场 CG 是否接管了表情的完整生命周期（任意退出口均须清除表情）。 */
        private final boolean managesEmoteLifecycle;
        /** 服务端在结尾纯黑内主动清除表情的游戏时刻（tick）；0 表示不定时清除。 */
        private final long emoteClearAt;
        /** 是否仍有待执行的定时清除表情任务。 */
        private boolean emoteClearPending;
        /** 按时间排序的多段表情串联队列。 */
        private final List<ScheduledEmote> pendingSequence;
        /** 下一条待触发的串联队列下标。 */
        private int nextCueIndex;
        /** 本场演出当前是否持有演员的朝向硬锁。 */
        private boolean lockedFacing;

        private Playback(ServerPlayer viewer, UUID id, String name, int durationTicks,
                         @Nullable ResourceLocation advancement, @Nullable NpcEntity actor, boolean opening,
                         @Nullable String pendingAnimation, long animationTriggerAt,
                         boolean hidActor, long revealAt, boolean freezeFirstFrame, long emoteClearAt,
                         List<ScheduledEmote> pendingSequence, boolean lockedFacing) {
            this.id = id;
            this.viewer = viewer.getUUID();
            this.level = viewer.serverLevel();
            this.name = name;
            this.durationTicks = durationTicks;
            this.advancement = advancement;
            this.actor = actor;
            this.awaitingOpeningConfirmation = opening;
            this.pendingAnimation = pendingAnimation;
            this.animationTriggerAt = animationTriggerAt;
            this.hidActor = hidActor;
            this.revealAt = revealAt;
            this.freezeFirstFrame = freezeFirstFrame;
            this.holdLastFrame = emoteClearAt > 0L;
            this.pendingSequence = List.copyOf(pendingSequence);
            this.managesEmoteLifecycle = freezeFirstFrame || emoteClearAt > 0L || !this.pendingSequence.isEmpty();
            this.emoteClearAt = emoteClearAt;
            this.emoteClearPending = emoteClearAt > 0L;
            this.lockedFacing = lockedFacing;
            this.refreshDeadline();
        }

        private void refreshDeadline() {
            this.deadline = this.level.getGameTime() + this.durationTicks + COMPLETION_GRACE_TICKS;
        }
    }

    // FDLib 每位观众只有一个活动镜头，NPC 的表情和朝向也只能由一场演出驱动。
    private static final Map<UUID, Playback> BY_VIEWER = new HashMap<>();
    private static final Map<UUID, Playback> BY_ACTOR = new HashMap<>();

    static boolean canPlay(ServerPlayer viewer, boolean opening) {
        Playback active = BY_VIEWER.get(viewer.getUUID());
        return active == null || (!opening && !active.awaitingOpeningConfirmation);
    }

    static boolean actorIsBusy(NpcEntity actor, ServerPlayer viewer) {
        Playback active = BY_ACTOR.get(actor.getUUID());
        return active != null && !active.viewer.equals(viewer.getUUID());
    }

    static boolean begin(ServerPlayer viewer, UUID id, String name, int durationTicks,
                         @Nullable ResourceLocation advancement, @Nullable NpcEntity actor, boolean opening,
                         @Nullable String pendingAnimation, long animationTriggerAt,
                         boolean hideActor, long revealAt, boolean freezeFirstFrame, long emoteClearAt,
                         List<ScheduledEmote> pendingSequence, float lockedYaw) {
        if (!canPlay(viewer, opening) || (actor != null && actorIsBusy(actor, viewer))) {
            return false;
        }
        Playback active = BY_VIEWER.get(viewer.getUUID());
        if (active != null) {
            finish(active, viewer, "replaced by another cutscene", false);
            // 旧演出的进度奖励可能触发新的命令。保留奖励处理期间已经开始的演出。
            if (BY_VIEWER.containsKey(viewer.getUUID()) || (actor != null && actorIsBusy(actor, viewer))) {
                return false;
            }
        }

        boolean trackHidden = actor != null && hideActor;
        boolean trackFacing = actor != null && Float.isFinite(lockedYaw);
        Playback playback = new Playback(viewer, id, name, durationTicks, advancement, actor, opening,
                pendingAnimation, animationTriggerAt, trackHidden, revealAt, freezeFirstFrame, emoteClearAt,
                pendingSequence, trackFacing);
        BY_VIEWER.put(playback.viewer, playback);
        if (actor != null) {
            BY_ACTOR.put(actor.getUUID(), playback);
            if (actor.getLookControl() instanceof NpcLookControl control) {
                control.clearAutomaticLook();
            }
            if (trackFacing) {
                actor.setCutsceneLockedYaw(lockedYaw);
            }
            // 开场需要隐藏演员的演出必须先藏起来，避免渐黑阶段露出站立姿势。
            if (trackHidden) {
                actor.setCutsceneHidden(true);
            }
        }
        return true;
    }

    static void holdEmote(ServerPlayer viewer, UUID sessionId, int revision) {
        Playback playback = find(viewer, sessionId);
        if (playback != null) {
            playback.emoteRevision = revision;
        }
    }

    /** 到点解除演员的过场隐藏标记；若启用首帧定格则同 tick 写入第 0 帧定格。 */
    private static void revealActor(Playback playback) {
        playback.hidActor = false;
        NpcEntity actor = playback.actor;
        if (actor == null || actor.isRemoved() || !actor.isAlive()) {
            return;
        }
        if (playback.freezeFirstFrame && playback.pendingAnimation != null) {
            actor.setEmote(playback.pendingAnimation, NpcEntity.EMOTE_MODE_FROZEN_FIRST_FRAME);
            playback.emoteRevision = actor.emoteRevision();
        }
        actor.setCutsceneHidden(false);
        BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': revealed actor {} (freezeFirstFrame={})",
                playback.name, actor.getUUID(), playback.freezeFirstFrame);
    }

    /** 到点触发被推迟的表情动画；若已首帧定格则仅切播放模式无缝解冻。 */
    private static void triggerPendingAnimation(Playback playback) {
        NpcEntity actor = playback.actor;
        String animation = playback.pendingAnimation;
        playback.pendingAnimation = null;
        if (actor == null || animation == null || actor.isRemoved() || !actor.isAlive()) {
            playback.hidActor = false;
            return;
        }
        int playMode = playback.holdLastFrame
                ? NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD
                : NpcEntity.EMOTE_MODE_NORMAL;
        if (playback.hidActor) {
            actor.setCutsceneHidden(false);
            playback.hidActor = false;
        }
        if (playback.freezeFirstFrame
                && playback.emoteRevision != null
                && actor.emoteRevision() == playback.emoteRevision
                && animation.equals(actor.emote())) {
            actor.setEmotePlaybackMode(playMode);
        } else {
            actor.setEmote(animation, playMode);
            playback.emoteRevision = actor.emoteRevision();
        }
        BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': deferred animation '{}' started on {} (mode={})",
                playback.name, animation, actor.getUUID(), playMode);
    }

    /** 到点触发多段串联中的下一条表情动画。 */
    private static void triggerScheduledEmote(Playback playback, ScheduledEmote cue) {
        NpcEntity actor = playback.actor;
        if (actor == null || actor.isRemoved() || !actor.isAlive()) {
            return;
        }
        if (playback.hidActor) {
            actor.setCutsceneHidden(false);
            playback.hidActor = false;
        }
        actor.setEmote(cue.animationName(), cue.playbackMode());
        playback.emoteRevision = actor.emoteRevision();
        BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': sequence emote '{}' started on {} (mode={})",
                playback.name, cue.animationName(), actor.getUUID(), cue.playbackMode());
    }

    /** 在结尾纯黑遮罩内主动清除 CG 托管表情，让演员在黑场中切回基础姿态。 */
    private static void clearManagedEmote(Playback playback) {
        playback.emoteClearPending = false;
        NpcEntity actor = playback.actor;
        if (actor == null || actor.isRemoved() || !actor.isAlive()) {
            return;
        }
        if (playback.emoteRevision != null && actor.emoteRevision() == playback.emoteRevision) {
            actor.clearEmote();
            BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': cleared managed emote on {}",
                    playback.name, actor.getUUID());
        }
    }

    public static boolean hasPending(ServerPlayer player, ResourceLocation advancement) {
        Playback playback = BY_VIEWER.get(player.getUUID());
        return playback != null && advancement.equals(playback.advancement);
    }

    public static UUID sessionId(ServerPlayer player) {
        var playback = BY_VIEWER.get(player.getUUID());
        return playback == null ? null : playback.id;
    }

    public static String sessionName(ServerPlayer player) {
        var playback = BY_VIEWER.get(player.getUUID());
        return playback == null ? null : playback.name;
    }

    public static boolean isPlaying(ServerPlayer player) {
        return BY_VIEWER.containsKey(player.getUUID());
    }

    public static boolean suppressesPlayerLook(NpcEntity npc) {
        return BY_ACTOR.containsKey(npc.getUUID());
    }

    public static boolean ownsEmote(NpcEntity npc) {
        Playback playback = BY_ACTOR.get(npc.getUUID());
        return playback != null && playback.emoteRevision != null && playback.emoteRevision == npc.emoteRevision();
    }

    /** 演出中只接收本场观众的时长，普通私有分身只接收主人的时长。追踪关系由载荷入口验证。 */
    public static boolean canReportEmoteDuration(NpcEntity npc, ServerPlayer player) {
        Playback playback = BY_ACTOR.get(npc.getUUID());
        UUID sender = player.getUUID();
        if (playback != null) {
            return sender.equals(playback.viewer);
        }
        UUID owner = npc.owner();
        return owner == null || sender.equals(owner);
    }

    public static boolean confirmOpeningStarted(ServerPlayer viewer, UUID sessionId) {
        Playback playback = find(viewer, sessionId);
        if (playback == null || !playback.awaitingOpeningConfirmation || !hasValidActors(playback, viewer)) {
            return false;
        }
        playback.awaitingOpeningConfirmation = false;
        playback.refreshDeadline();
        return true;
    }

    public static void cancelOpening(ServerPlayer viewer, UUID sessionId) {
        Playback playback = find(viewer, sessionId);
        if (playback != null && playback.awaitingOpeningConfirmation) {
            abort(playback, viewer);
        }
    }

    /** 剧情已撤回，尚未结束的演出不能再补授该轮进度。 */
    public static void cancelRevokedStory(ServerPlayer viewer, NpcEntity actor) {
        Playback playback = BY_VIEWER.get(viewer.getUUID());
        if (playback != null && playback.actor == actor) {
            abort(playback, viewer);
        }
    }

    public static void cancelRevokedAdvancements(ServerPlayer viewer, List<AdvancementHolder> chain) {
        Playback playback = BY_VIEWER.get(viewer.getUUID());
        if (playback != null && playback.advancement != null
                && chain.stream().anyMatch(advancement -> advancement.id().equals(playback.advancement))) {
            abort(playback, viewer);
        }
    }

    static void cancelFailedSend(ServerPlayer viewer, UUID sessionId) {
        Playback playback = find(viewer, sessionId);
        if (playback != null) {
            abort(playback, viewer);
        }
    }

    public static void settleFromClient(ServerPlayer viewer, UUID sessionId) {
        Playback playback = find(viewer, sessionId);
        if (playback != null && !playback.awaitingOpeningConfirmation) {
            var projection = playback.projection;
            Runnable callback = projection == null ? playback.completed : projection.completed;
            boolean complete = callback != null && hasValidActors(playback,viewer);
            finish(playback, viewer, "client reported the cutscene finished", false);
            if (complete) callback.run();
        }
    }

    @Nullable
    private static Playback find(ServerPlayer viewer, UUID sessionId) {
        Playback playback = BY_VIEWER.get(viewer.getUUID());
        return playback != null && playback.id.equals(sessionId) ? playback : null;
    }

    private static boolean hasValidActors(Playback playback, ServerPlayer viewer) {
        return hasValidActors(playback,viewer,null);
    }

    private static boolean hasValidActors(Playback playback, ServerPlayer viewer,
                                          @Nullable ProjectionWatchers<NpcEntity, ServerPlayer> watchers) {
        return viewer.isAlive() && viewer.serverLevel() == playback.level
                && (playback.valid == null || playback.valid.getAsBoolean())
                && (playback.projection == null || playback.projection.available(watchers))
                && (playback.actor == null || (playback.actor.isAlive() && playback.actor.level() == playback.level));
    }

    private static void abort(Playback playback, ServerPlayer viewer) {
        release(playback, true);
        stopCamera(playback, viewer);
    }

    private static void release(Playback playback, boolean clearEmote) {
        BY_VIEWER.remove(playback.viewer, playback);
        // 无论本场演出是否已经触发动画，退出时都要清掉待触发项与隐藏标记：
        // pendingAnimation 只是"还没轮到"，不能留到下一场演出里被误触发。
        playback.pendingAnimation = null;
        playback.nextCueIndex = playback.pendingSequence.size();
        playback.emoteClearPending = false;
        NpcEntity actor = playback.actor;
        if (actor == null) {
            playback.hidActor = false;
            playback.lockedFacing = false;
            return;
        }
        boolean releasedActor = BY_ACTOR.remove(actor.getUUID(), playback);
        if (releasedActor && !actor.isRemoved()) {
            if (playback.hidActor) {
                actor.setCutsceneHidden(false);
                playback.hidActor = false;
            }
            if (playback.lockedFacing) {
                actor.clearCutsceneLockedYaw();
                playback.lockedFacing = false;
            }
            if (playback.emoteRevision != null
                    && actor.emoteRevision() == playback.emoteRevision
                    && (clearEmote || playback.managesEmoteLifecycle
                            || !NpcEmoteExpiryHandler.hasSchedule(actor, playback.emoteRevision))) {
                actor.clearEmote();
            }
            if (playback.projection != null) playback.projection.sync(actor,true);
        } else {
            playback.hidActor = false;
            playback.lockedFacing = false;
        }
    }

    private static void finish(Playback playback, ServerPlayer viewer, String why, boolean stopCamera) {
        release(playback, stopCamera);
        if (stopCamera) {
            stopCamera(playback, viewer);
        }
        if (!playback.awaitingOpeningConfirmation && playback.advancement != null) {
            grantNow(viewer, playback.advancement, playback.name, why);
        }
    }

    private static void stopCamera(Playback playback, ServerPlayer viewer) {
        try {
            FDLibCalls.stopCutsceneForPlayer(viewer);
        } catch (RuntimeException e) {
            BeLoongCore.LOGGER.warn("[BeLoong] cg '{}': could not stop the cutscene for {}: {}",
                    playback.name, viewer.getGameProfile().getName(), e.toString());
        }
    }

    static void grantNow(ServerPlayer player, ResourceLocation advancement, String cg, String why) {
        try {
            AdvancementHolder holder = player.server.getAdvancements().get(advancement);
            if (holder == null) {
                BeLoongCore.LOGGER.error("[BeLoong] cg completion: advancement '{}' does not exist", advancement);
                return;
            }
            for (String criterion : holder.value().criteria().keySet()) {
                player.getAdvancements().award(holder, criterion);
            }
            NpcDialogueStage.invalidate(player);
            BeLoongCore.LOGGER.info("[BeLoong] cg '{}': granted advancement '{}' to {} ({})",
                    cg, advancement, player.getGameProfile().getName(), why);
        } catch (RuntimeException e) {
            BeLoongCore.LOGGER.warn("[BeLoong] cg '{}': could not grant advancement '{}' to {}: {}",
                    cg, advancement, player.getGameProfile().getName(), e.toString());
        }
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        if (BY_VIEWER.isEmpty()) {
            return;
        }
        // 单会话、私有演员及会话完成校验不缓存。快照仅在当前遍历中共享，绝不跨刻持有实体。
        ProjectionWatchers<NpcEntity,ServerPlayer> watchers = null;
        for (Playback playback : List.copyOf(BY_VIEWER.values())) {
            if (BY_VIEWER.get(playback.viewer) != playback) {
                continue;
            }
            ServerPlayer viewer = event.getServer().getPlayerList().getPlayer(playback.viewer);
            if (watchers == null && playback.projection != null && BY_VIEWER.size() > 1)
                watchers = new ProjectionWatchers<>(anchor ->
                        ((ServerLevel)anchor.level()).getChunkSource().chunkMap.getPlayersWatching(anchor));
            if (viewer == null) {
                release(playback, true);
            } else if (!hasValidActors(playback, viewer,watchers)) {
                finish(playback, viewer, "the cutscene was interrupted", true);
            } else if (playback.level.getGameTime() >= playback.deadline) {
                finish(playback, viewer, "cutscene completion timed out", true);
            } else {
                long now = playback.level.getGameTime();
                if (playback.hidActor && now >= playback.revealAt) {
                    revealActor(playback);
                }
                if (playback.pendingAnimation != null && now >= playback.animationTriggerAt) {
                    triggerPendingAnimation(playback);
                }
                while (playback.nextCueIndex < playback.pendingSequence.size()
                        && now >= playback.pendingSequence.get(playback.nextCueIndex).triggerAt()) {
                    ScheduledEmote cue = playback.pendingSequence.get(playback.nextCueIndex++);
                    triggerScheduledEmote(playback, cue);
                }
                if (playback.emoteClearPending && now >= playback.emoteClearAt) {
                    clearManagedEmote(playback);
                }
                if (playback.projection != null && playback.actor.getEntityData().isDirty())
                    playback.projection.sync(playback.actor,false);
            }
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer viewer) {
            Playback playback = BY_VIEWER.get(viewer.getUUID());
            if (playback != null) {
                release(playback, true);
                if (!playback.awaitingOpeningConfirmation && playback.advancement != null) {
                    grantNow(viewer, playback.advancement, playback.name, "the player logged out during the cutscene");
                }
            }
        }
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        BY_VIEWER.clear();
        BY_ACTOR.clear();
    }
}
