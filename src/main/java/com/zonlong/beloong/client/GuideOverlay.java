package com.zonlong.beloong.client;

import com.zhenshiz.chatbox.client.ChatBoxRender;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.npcstory.InteractionPayload.Acknowledge;
import com.zonlong.beloong.npcstory.InteractionPayload.Voice;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/** 只接管本系统打开的传音。离开当前世界、过幕、确认或收到撤回时结束。 */
final class GuideOverlay {
    private static Voice pending;
    private static Object world, viewer;
    private static ResourceLocation playing;
    private static boolean fallback;
    private static boolean drawn;

    static void receive(Voice msg) {
        if (msg.chatbox().isEmpty() && msg.text().isEmpty()) {
            if (pending != null && pending.token() == msg.token()) clear();
            return;
        }
        clear();
        pending = msg;
        world = Minecraft.getInstance().level;
        viewer = Minecraft.getInstance().player;
    }

    private static boolean ownsBox() {
        return playing != null && ChatBoxRender.isRenderChatBox()
                && playing.equals(ChatBoxUtil.dialoguesResourceLocation);
    }

    static void suspend() {
        if (ownsBox()) {
            var mc = Minecraft.getInstance();
            var listener = mc.getConnection();
            // ChatBox 关闭时会尝试回包，断线过渡帧只能先撤下自己的 HUD。
            if (mc.player == null || listener != null && listener.getConnection().isConnected()) {
                ChatBoxUtil.closeDialogBox();
            } else {
                ChatBoxRender.shouldRender = false;
            }
        }
        playing = null;
        drawn = false;
    }

    private static void clear() {
        suspend();
        pending = null;
        world = null;
        viewer = null;
        fallback = false;
    }

    private static boolean canShow(Minecraft mc) {
        return mc.screen == null && !mc.options.hideGui && mc.player != null
                && mc.player.isAlive() && mc.level == world && mc.getOverlay() == null;
    }

    static void tick() {
        if (pending == null) return;
        var mc = Minecraft.getInstance();
        if (mc.level != world || mc.player == null || mc.player != viewer) {
            clear();
            return;
        }
        if (!canShow(mc)) {
            suspend();
            return;
        }
        if (ownsBox() || ChatBoxRender.isRenderChatBox() || fallback) return;
        playing = null;
        try {
            var id = ResourceLocation.tryParse(pending.chatbox());
            var data = id == null ? null : ChatBoxUtil.dialoguesMap.get(id);
            if (data != null && Boolean.FALSE.equals(data.isScreen) && data.dialogues.containsKey("start")) {
                ChatBoxUtil.skipDialogues(id,"start",0);
                playing = id;
                if (ownsBox()) return;
            }
        } catch (RuntimeException ex) {
            BeLoongCore.LOGGER.warn("[BeLoong] NPC voice unavailable: {}",pending.chatbox(),ex);
        }
        // HUD 回退与 ChatBox 使用同一份确认机制，不能因为资源缺失就把引导吞掉。
        fallback = true;
    }

    static void render(GuiGraphics g) {
        drawn = false;
        var mc = Minecraft.getInstance();
        if (pending == null || !canShow(mc) || !ownsBox() && (!fallback || ChatBoxRender.isRenderChatBox())) return;
        Component use = mc.options.keyUse.getTranslatedKeyMessage();
        if (fallback) {
            Component text = pending.text().isEmpty() ? Component.translatable("beloong.npc.guide_unavailable")
                    : Component.translatable(pending.text(),use);
            var rows = mc.font.split(text,Math.max(80,g.guiWidth()-48));
            int y = g.guiHeight()-30-rows.size()*12;
            g.fill(12,y-6,g.guiWidth()-12,g.guiHeight()-6,0xc0151b21);
            for (var row : rows) {
                g.drawString(mc.font,row,(g.guiWidth()-mc.font.width(row))/2,y,0xffffffff);
                y += 12;
            }
        }
        var label = !fallback && pending.text().equals("beloong.npc.use")
                ? Component.translatable("beloong.npc.confirm_use",use)
                : Component.translatable("beloong.npc.confirm");
        g.drawString(mc.font,label,Math.max(5,g.guiWidth()-mc.font.width(label)-22),
                g.guiHeight()-19,0xffffdd86);
        drawn = true;
    }

    static boolean confirm() {
        if (pending == null || !drawn || !canShow(Minecraft.getInstance())) return false;
        int token = pending.token();
        clear();
        PacketDistributor.sendToServer(new Acknowledge(token));
        return true;
    }
}
