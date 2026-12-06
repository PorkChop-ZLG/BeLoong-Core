package com.zonlong.beloong.cg;

import com.finderfeed.fdlib.FDLibCalls;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.dialogue.NpcDialogueStage;
import com.zonlong.beloong.emote.NpcEmoteExpiryHandler;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.entity.ai.NpcLookControl;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceLocation;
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

    private static final class Playback {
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
        /** 本场演出是否负责在动画开始前隐藏演员。 */
        private final boolean hidActor;

        private Playback(ServerPlayer viewer, UUID id, String name, int durationTicks,
                         @Nullable ResourceLocation advancement, @Nullable NpcEntity actor, boolean opening,
                         @Nullable String pendingAnimation, long animationTriggerAt, boolean hidActor) {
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
                         @Nullable String pendingAnimation, long animationTriggerAt, boolean hideActor) {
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

        Playback playback = new Playback(viewer, id, name, durationTicks, advancement, actor, opening,
                pendingAnimation, animationTriggerAt, hideActor);
        BY_VIEWER.put(playback.viewer, playback);
        if (actor != null) {
            BY_ACTOR.put(actor.getUUID(), playback);
            if (actor.getLookControl() instanceof NpcLookControl control) {
                control.clearAutomaticLook();
            }
            // 动画延迟的演出必须先藏起来，否则淡入黑场期间会看到站立姿势的 NPC。
            if (hideActor) {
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

    /**
     * 到点触发被推迟的表情动画：先在**同一 tick** 取消隐藏，再起表，随后记下新序号。
     * <p>
     * 顺序不能反：先起表会在一帧里露出"站立姿势 + 动画第一帧"的混合；先取消隐藏再起表，
     * 客户端仍走"同步数据先到、下一帧再渲染"的节奏，最多一帧的同刻状态，肉眼不可见。
     */
    private static void triggerPendingAnimation(Playback playback) {
        NpcEntity actor = playback.actor;
        String animation = playback.pendingAnimation;
        playback.pendingAnimation = null;
        if (actor == null || animation == null || actor.isRemoved()) {
            return;
        }
        actor.setCutsceneHidden(false);
        actor.setEmote(animation);
        playback.emoteRevision = actor.emoteRevision();
        BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': deferred animation '{}' started on {}",
                playback.name, animation, actor.getUUID());
    }

    public static boolean hasPending(ServerPlayer player, ResourceLocation advancement) {
        Playback playback = BY_VIEWER.get(player.getUUID());
        return playback != null && advancement.equals(playback.advancement);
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
            finish(playback, viewer, "client reported the cutscene finished", false);
        }
    }

    @Nullable
    private static Playback find(ServerPlayer viewer, UUID sessionId) {
        Playback playback = BY_VIEWER.get(viewer.getUUID());
        return playback != null && playback.id.equals(sessionId) ? playback : null;
    }

    private static boolean hasValidActors(Playback playback, ServerPlayer viewer) {
        return viewer.isAlive() && viewer.serverLevel() == playback.level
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
        NpcEntity actor = playback.actor;
        if (actor == null) {
            return;
        }
        if (!actor.isRemoved()) {
            actor.setCutsceneHidden(false);
        }
        boolean releasedActor = BY_ACTOR.remove(actor.getUUID(), playback);
        if (releasedActor && playback.emoteRevision != null && !actor.isRemoved()
                && actor.emoteRevision() == playback.emoteRevision
                && (clearEmote || !NpcEmoteExpiryHandler.hasSchedule(actor, playback.emoteRevision))) {
            actor.clearEmote();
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
        for (Playback playback : List.copyOf(BY_VIEWER.values())) {
            if (BY_VIEWER.get(playback.viewer) != playback) {
                continue;
            }
            ServerPlayer viewer = event.getServer().getPlayerList().getPlayer(playback.viewer);
            if (viewer == null) {
                release(playback, true);
            } else if (!hasValidActors(playback, viewer)) {
                finish(playback, viewer, "the cutscene was interrupted", true);
            } else if (playback.pendingAnimation != null
                    && playback.level.getGameTime() >= playback.animationTriggerAt) {
                triggerPendingAnimation(playback);
            } else if (playback.level.getGameTime() >= playback.deadline) {
                finish(playback, viewer, "cutscene completion timed out", true);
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
