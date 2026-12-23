package com.zonlong.beloong.client;

import com.zhenshiz.chatbox.client.ChatBoxRender;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.compat.chatbox.SceneScript;
import com.zonlong.beloong.npcstory.InteractionPayload.Scene;
import com.zonlong.beloong.npcstory.InteractionPayload.SceneStep;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** 等待世界与界面就绪，只收回当前演出拥有的窗口。 */
final class ScenePlayer {
    private static Scene pending;
    private static Object world, viewer;
    private static StorySceneScreen screen;
    private static boolean originalHud;
    private static int syncing;

    static boolean showsActor(String themeId) {
        return screen != null && screen.owns(Minecraft.getInstance().screen) && screen.showsActor(themeId);
    }

    static void receive(Scene msg) {
        if (msg.chatbox().isEmpty()) {
            if (pending != null && pending.token() == msg.token()) clear();
            return;
        }
        clear();
        pending = msg;
        var mc = Minecraft.getInstance();
        world = mc.level;
        viewer = mc.player;
        syncing = 0;
        NpcInteraction.dialogueOpened();
    }

    static void onPage(SceneScript.Page page) {
        if (pending != null) StoryTimeClient.page(pending.token(), page);
    }

    private static void clear() {
        var mc = Minecraft.getInstance();
        var old = screen;
        if (pending != null) StoryTimeClient.endPage(pending.token());
        pending = null;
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
        if (mc.screen != null || mc.getOverlay() != null || ChatBoxRender.isRenderChatBox()) return;
        try {
            var id = ResourceLocation.parse(pending.chatbox());
            var data = ChatBoxUtil.dialoguesMap.get(id);
            if (data == null || data.theme == null || !ChatBoxUtil.themeMap.containsKey(ResourceLocation.parse(data.theme))) {
                if (++syncing <= 100) return;
                throw new IllegalStateException("Missing dialogue or theme " + id);
            }
            originalHud = mc.options.hideGui;
            screen = new StorySceneScreen(new SceneScript(id,data));
            maintainScene(mc);
            mc.setScreen(screen);
            screen.start();
        } catch (RuntimeException ex) {
            failed(ex);
        }
    }
}
