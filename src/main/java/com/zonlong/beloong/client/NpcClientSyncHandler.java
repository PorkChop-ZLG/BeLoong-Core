package com.zonlong.beloong.client;

import com.finderfeed.fdlib.systems.cutscenes.CutsceneCameraHandler;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneData;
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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/** 上报初次就绪、确认序章分身已加载并跟踪 FDLib 的演出。 */
public final class NpcClientSyncHandler {
    private static final int READY_STREAK_TICKS = 20;
    private static final int OPENING_TIMEOUT_TICKS = 240;
    private static final int CG_START_TIMEOUT_TICKS = 200;

    private static int readyStreak;
    private static boolean readyReported;
    private static ClientLevel lastReportedLevel;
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

    public static void onCgStarted(UUID sessionId, String cgName, int durationTicks) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || durationTicks <= 0) {
            return;
        }
        waitingCg = new CgNotice(sessionId, minecraft.level, minecraft.player, durationTicks,
                CutsceneCameraHandler.getCutsceneExecutor(),
                clientTick + CG_START_TIMEOUT_TICKS);
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            this.clearConnection();
            return;
        }
        if (minecraft.level != lastReportedLevel) {
            lastReportedLevel = minecraft.level;
            readyStreak = 0;
            readyReported = false;
        }
        ++clientTick;
        this.reportClientReady(minecraft);

        if (opening != null && (!isCurrentPlayer(minecraft, opening.level, opening.player)
                || clientTick >= opening.expiresAt)) {
            onOpeningRelease(opening.payload.openingId());
        }
        updateCg(minecraft);
        StoryTimeClient.tick(minecraft, playingCg == null ? null : playingCg.id());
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
        if (!isReadyForPrologue(minecraft)) {
            readyStreak = 0;
            return;
        }
        if (++readyStreak >= READY_STREAK_TICKS) {
            readyReported = true;
            PacketDistributor.sendToServer(NpcClientReadyPayload.INSTANCE);
        }
    }

    private static void updateCg(Minecraft minecraft) {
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
            if (CutsceneCameraHandler.isCutsceneActive()
                    && executor != null
                    && isChainedCutscene(playingCg.executor().getData(), executor.getData())) {
                playingCg = new PlayingCg(playingCg.id(), playingCg.level(), playingCg.player(), executor);
            } else {
                PacketDistributor.sendToServer(new CgFinishedPayload(playingCg.id()));
                playingCg = null;
            }
        }

        if (waitingCg == null) {
            return;
        }
        if (!isCurrentPlayer(minecraft, waitingCg.level(), waitingCg.player()) || clientTick >= waitingCg.expiresAt()) {
            onOpeningRelease(waitingCg.id());
            return;
        }
        // 开播通知先于 FDLib 的播放包到达。只确认通知之后出现的新执行器。
        if (executor == null || executor == waitingCg.previousExecutor() || !CutsceneCameraHandler.isCutsceneActive()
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
        StoryTimeClient.clear();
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
        lastReportedLevel = null;
        clientTick = 0;
    }

    private static boolean isChainedCutscene(CutsceneData current, CutsceneData candidate) {
        CutsceneData cursor = current.getNextCutscene();
        for (int hops = 0; cursor != null && hops < 16; hops++, cursor = cursor.getNextCutscene()) {
            if (cursor == candidate) {
                return true;
            }
        }
        return false;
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

    /** 首次/切维就绪判据：不在加载态、无任何界面、窗口聚焦且玩家存活。 */
    private static boolean isReadyForPrologue(Minecraft minecraft) {
        return !isLoadingLevel(minecraft)
                && minecraft.screen == null
                && minecraft.isWindowActive()
                && minecraft.player != null
                && minecraft.player.isAlive();
    }

    private static final class Opening {
        private final NpcOpeningPreparePayload payload;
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
            if (this.readySent || isLoadingLevel(minecraft)) {
                return;
            }
            if (!(this.level.getEntity(this.payload.npcId()) instanceof NpcEntity npc)
                    || !npc.getUUID().equals(this.payload.npcUuid())) {
                return;
            }
            this.readySent = true;
            PacketDistributor.sendToServer(new NpcOpeningSignalPayload(this.payload.openingId(), false));
        }
    }

    private record CgNotice(UUID id, ClientLevel level, LocalPlayer player, int durationTicks,
                            CutsceneExecutor previousExecutor, long expiresAt) {}

    private record PlayingCg(UUID id, ClientLevel level, LocalPlayer player, CutsceneExecutor executor) {}
}
