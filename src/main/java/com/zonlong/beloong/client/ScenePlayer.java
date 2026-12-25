package com.zonlong.beloong.client;

import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import com.zhenshiz.chatbox.client.ChatBoxRender;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.client.tutorial.TutorialOverlay;
import com.zonlong.beloong.compat.chatbox.SceneScript;
import com.zonlong.beloong.npcstory.InteractionPayload.Scene;
import com.zonlong.beloong.npcstory.InteractionPayload.SceneStep;
import com.zonlong.beloong.tutorial.ArenaMagic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** 等待世界与界面就绪，只收回当前演出拥有的窗口。 */
final class ScenePlayer {
    private static Scene pending;
    private static Object world, viewer;
    private static StorySceneScreen screen;
    private static boolean originalHud;
    private static int syncing;
    private static int castWait;

    // 保留过场的末尾黑场。断线、切换玩家、缺少后继场景等情况下必须自行释放。
    private static final class Handoff extends Screen {
        private final Object level, player;
        private int remaining = 60;

        Handoff(Minecraft mc) {
            super(Component.empty());
            level = mc.level;
            player = mc.player;
        }
        @Override public boolean isPauseScreen() { return false; }
        @Override public boolean shouldCloseOnEsc() { return false; }
        @Override public void tick() {
            if (--remaining <= 0 || minecraft.level != level || minecraft.player != player
                    || minecraft.player == null || !minecraft.player.isAlive()) {
                if (minecraft.screen == this) minecraft.setScreen(null);
            }
        }
        @Override public void render(GuiGraphics g, int x, int y, float partial) {
            g.fill(0,0,width,height,0xff000000);
        }
    }

    static void holdForScene(Minecraft mc) {
        if (mc.screen == null && mc.getOverlay() == null) mc.setScreen(new Handoff(mc));
    }

    static boolean presenting() {
        var current = Minecraft.getInstance().screen;
        return current instanceof Handoff || screen != null && screen.owns(current);
    }

    static boolean showsActor(String themeId) {
        return screen != null && screen.owns(Minecraft.getInstance().screen) && screen.showsActor(themeId);
    }

    static void receive(Scene msg) {
        if (msg.chatbox().isEmpty()) {
            if (pending != null && pending.token() == msg.token()) clear();
            return;
        }
        var mc = Minecraft.getInstance();
        var casting = mc.player == null ? null : MagicData.getData(mc.player).getCurrentlyCasting();
        boolean chain = casting == null && screen != null && screen.owns(mc.screen) && mc.player == viewer && mc.level == world;
        if (chain) {
            StoryTimeClient.endPage(pending.token());
            screen.release();
        } else clear();
        pending = msg;
        castWait = 0;
        world = mc.level;
        viewer = mc.player;
        syncing = 0;
        NpcInteraction.dialogueOpened();
        if (casting != null) waitForRelease(casting.key().location());
        else if (chain) open(mc, true);
    }

    private static void waitForRelease(ResourceLocation ability) {
        castWait = ArenaMagic.CAST_RELEASE_TICKS;
        TutorialOverlay.castPrompt(ability.getPath().endsWith("_breath") ? "breath_release" : "stop_casting");
    }

    static void onPage(SceneScript.Page page) {
        if (pending != null) StoryTimeClient.page(pending.token(), page);
    }

    private static void clear() {
        var mc = Minecraft.getInstance();
        var old = screen;
        if (pending != null) StoryTimeClient.endPage(pending.token());
        pending = null;
        castWait = 0;
        TutorialOverlay.castPrompt("");
        screen = null;
        world = viewer = null;
        if (old == null) return;
        old.release();
        mc.options.hideGui = originalHud;
        if (old.owns(mc.screen)) mc.setScreen(null);
    }

    static void interrupt() {
        if (pending == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == viewer && mc.getConnection() != null && mc.getConnection().getConnection().isConnected())
            send(SceneScript.INTERRUPTED);
        clear();
    }

    static void send(int choice) {
        PacketDistributor.sendToServer(new SceneStep(pending.token(),screen == null ? 0 : screen.sequence(),choice));
    }

    static void failed(RuntimeException ex) {
        if (pending == null) return;
        BeLoongCore.LOGGER.error("[BeLoong] Scene playback failed: {}",pending.chatbox(),ex);
        send(SceneScript.FAILED);
        clear();
    }

    private static void maintainScene(Minecraft mc) {
        mc.options.hideGui = true;
        // 个人剧情不启用 ChatBoxUtil.open。主画面和回顾页都要延后回收，退出后由 ChatBox 自行计时。
        ChatBoxRender.tickReleaseLargeTexture = 0;
    }

    static void tick() {
        if (pending == null) return;
        var mc = Minecraft.getInstance();
        if (mc.level != world || mc.player == null || mc.player != viewer || !mc.player.isAlive()) {
            interrupt();
            return;
        }
        if (screen != null) {
            if (!screen.owns(mc.screen)) interrupt();
            else maintainScene(mc);
            return;
        }
        // 所有待播剧情共用同一入口。只等本次实际遇到的施法，已由教学等待过的场景直接播放。
        var casting = MagicData.getData(mc.player).getCurrentlyCasting();
        if (casting != null) {
            if (mc.screen instanceof Handoff) mc.setScreen(null);
            waitForRelease(casting.key().location());
            return;
        }
        if (castWait > 0) {
            TutorialOverlay.castPrompt("");
            if (mc.isPaused() || --castWait > 0) return;
        }
        if (mc.screen != null && !(mc.screen instanceof Handoff) || mc.getOverlay() != null || ChatBoxRender.isRenderChatBox()) return;
        open(mc, false);
    }

    private static void open(Minecraft mc, boolean chain) {
        try {
            var id = ResourceLocation.parse(pending.chatbox());
            var data = ChatBoxUtil.dialoguesMap.get(id);
            if (data == null || data.theme == null || !ChatBoxUtil.themeMap.containsKey(ResourceLocation.parse(data.theme))) {
                if (!chain && ++syncing <= 100) return;
                throw new IllegalStateException("Missing dialogue or theme " + id);
            }
            if (!chain) originalHud = mc.options.hideGui;
            screen = new StorySceneScreen(new SceneScript(id,data),mc.screen instanceof Handoff);
            if (!chain) StoryNotifications.enter();
            maintainScene(mc);
            mc.setScreen(screen);
            screen.start();
        } catch (RuntimeException ex) {
            failed(ex);
        }
    }
}
