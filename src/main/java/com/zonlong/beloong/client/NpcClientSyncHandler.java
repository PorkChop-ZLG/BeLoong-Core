package com.zonlong.beloong.client;

import com.finderfeed.fdlib.systems.cutscenes.CutsceneCameraHandler;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneExecutor;
import com.zonlong.beloong.cg.CgFinishedPayload;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.npcstory.NpcClientReadyPayload;
import com.zonlong.beloong.npcstory.NpcOpeningPreparePayload;
import com.zonlong.beloong.npcstory.NpcOpeningSignalPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/** 就绪、序章输入交接与实际演出结算，均在客户端主线程执行。 */
public final class NpcClientSyncHandler {
    private static final int READY_STREAK_TICKS = 20;
    private static final int OPENING_TIMEOUT_TICKS = 240;
    private static final int CG_START_TIMEOUT_TICKS = 200;
    private static final double LANDING_TOLERANCE_SQUARED = 0.01;
    private static final float VIEW_TOLERANCE = 0.5F;

    private static int readyStreak;
    private static boolean readyReported;
    private static long clientTick;
    private static Opening opening;
    private static CgNotice waitingCg;
    private static PlayingCg playingCg;

    public static void onOpeningPrepare(NpcOpeningPreparePayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || !minecraft.player.isAlive()) {
            return;
        }

        if (opening != null && opening.payload.openingId().equals(payload.openingId())) {
            if (payload.npcId() >= 0) {
                opening.payload = payload;
            }
            return;
        }
        // 后续实体报文只补全本轮锁。它不能在本轮超时或撤销后重新锁住玩家。
        if (payload.npcId() >= 0) {
            return;
        }
        if (opening != null) {
            onOpeningRelease(opening.payload.openingId());
        }
        opening = new Opening(payload, minecraft.level, minecraft.player);
    }

    public static void onOpeningRelease(UUID openingId) {
        if (opening != null && opening.payload.openingId().equals(openingId)) {
            opening = null;
        }
        if (waitingCg != null && waitingCg.id().equals(openingId)) {
            waitingCg = null;
        }
        if (playingCg != null && playingCg.id().equals(openingId)) {
            stopIfStillPlaying(playingCg);
            playingCg = null;
        }
    }

    public static boolean isOpeningInputLocked() {
        return opening != null && isCurrentPlayer(Minecraft.getInstance(), opening.level, opening.player);
    }

    public static void onCgStarted(UUID sessionId, String cgName, int durationTicks) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || durationTicks <= 0) {
            return;
        }
        waitingCg = new CgNotice(sessionId, minecraft.level, minecraft.player, durationTicks,
                clientTick + CG_START_TIMEOUT_TICKS);
    }

    @SubscribeEvent
    public void onMovementInput(MovementInputUpdateEvent event) {
        if (isOpeningInputLocked() && event.getEntity() == opening.player) {
            CutsceneCameraHandler.nullifyInput(opening.player);
        }
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            this.clearConnection();
            return;
        }
        ++clientTick;
        this.reportClientReady(minecraft);

        if (opening != null && (!isOpeningInputLocked() || clientTick >= opening.expiresAt)) {
            onOpeningRelease(opening.payload.openingId());
        }
        updateCg(minecraft, false);
        if (opening != null) {
            opening.reportIfReady(minecraft);
        }
    }

    @SubscribeEvent
    public void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        this.clearConnection();
    }

    private void reportClientReady(Minecraft minecraft) {
        if (readyReported) {
            return;
        }
        if (isLoadingLevel(minecraft)) {
            readyStreak = 0;
            return;
        }
        if (++readyStreak >= READY_STREAK_TICKS) {
            readyReported = true;
            PacketDistributor.sendToServer(NpcClientReadyPayload.INSTANCE);
        }
    }

    /** 由 FDLib 应用开播包后调用，在另一段演出可能接管前记录本轮执行器。 */
    public static void onFdLibStarted() {
        updateCg(Minecraft.getInstance(), true);
    }

    private static void updateCg(Minecraft minecraft, boolean startApplied) {
        if (waitingCg == null && playingCg == null) {
            return;
        }
        CutsceneExecutor executor = CutsceneCameraHandler.getCutsceneExecutor();
        if (playingCg != null && !isCurrentPlayer(minecraft, playingCg.level(), playingCg.player())) {
            stopIfStillPlaying(playingCg);
            playingCg = null;
            executor = CutsceneCameraHandler.getCutsceneExecutor();
        }
        if (playingCg != null && (executor != playingCg.executor() || !CutsceneCameraHandler.isCutsceneActive())) {
            PacketDistributor.sendToServer(new CgFinishedPayload(playingCg.id()));
            playingCg = null;
        }

        if (waitingCg == null) {
            return;
        }
        if (!isCurrentPlayer(minecraft, waitingCg.level(), waitingCg.player()) || clientTick >= waitingCg.expiresAt()) {
            onOpeningRelease(waitingCg.id());
            return;
        }
        if (!startApplied || executor == null || !CutsceneCameraHandler.isCutsceneActive()
                || executor.getData().getCutsceneTime() != waitingCg.durationTicks()) {
            return;
        }

        UUID sessionId = waitingCg.id();
        playingCg = new PlayingCg(sessionId, waitingCg.level(), waitingCg.player(), executor);
        waitingCg = null;
        if (opening != null && opening.payload.openingId().equals(sessionId)) {
            // FDLib 已开始接管输入和镜头。服务器若中止，仍能按 sessionId 停止这段演出。
            opening = null;
            PacketDistributor.sendToServer(new NpcOpeningSignalPayload(sessionId, true));
        }
    }

    private void clearConnection() {
        if (opening != null) {
            onOpeningRelease(opening.payload.openingId());
        }
        if (playingCg != null) {
            stopIfStillPlaying(playingCg);
        }
        waitingCg = null;
        playingCg = null;
        readyStreak = 0;
        readyReported = false;
        clientTick = 0;
    }

    private static void stopIfStillPlaying(PlayingCg cg) {
        if (CutsceneCameraHandler.getCutsceneExecutor() == cg.executor()) {
            CutsceneCameraHandler.stopCutscene();
        }
    }

    private static boolean isCurrentPlayer(Minecraft minecraft, ClientLevel level, LocalPlayer player) {
        return minecraft.level == level && minecraft.player == player && player.isAlive();
    }

    private static boolean isLoadingLevel(Minecraft minecraft) {
        return minecraft.getOverlay() != null || minecraft.screen instanceof ReceivingLevelScreen;
    }

    private static final class Opening {
        private NpcOpeningPreparePayload payload;
        private final ClientLevel level;
        private final LocalPlayer player;
        private final long expiresAt = clientTick + OPENING_TIMEOUT_TICKS;
        private boolean readySent;

        private Opening(NpcOpeningPreparePayload payload, ClientLevel level, LocalPlayer player) {
            this.payload = payload;
            this.level = level;
            this.player = player;
        }

        private void reportIfReady(Minecraft minecraft) {
            if (this.readySent || this.payload.npcId() < 0 || isLoadingLevel(minecraft)) {
                return;
            }
            if (!(this.level.getEntity(this.payload.npcId()) instanceof NpcEntity npc)
                    || !npc.getUUID().equals(this.payload.npcUuid())) {
                return;
            }
            if (this.player.distanceToSqr(this.payload.x(), this.payload.y(), this.payload.z()) > LANDING_TOLERANCE_SQUARED
                    || Math.abs(Mth.wrapDegrees(this.player.getYRot() - this.payload.yaw())) > VIEW_TOLERANCE
                    || Math.abs(this.player.getXRot() - this.payload.pitch()) > VIEW_TOLERANCE) {
                return;
            }
            this.readySent = true;
            PacketDistributor.sendToServer(new NpcOpeningSignalPayload(this.payload.openingId(), false));
        }
    }

    private record CgNotice(UUID id, ClientLevel level, LocalPlayer player, int durationTicks, long expiresAt) {}

    private record PlayingCg(UUID id, ClientLevel level, LocalPlayer player, CutsceneExecutor executor) {}
}
