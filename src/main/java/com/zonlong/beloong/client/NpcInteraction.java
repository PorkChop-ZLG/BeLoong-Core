package com.zonlong.beloong.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.client.ChatBoxRender;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.npcstory.InteractionPayload.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static com.zonlong.beloong.npcstory.InteractionPayload.*;

/** 服务端筛选可交谈角色，客户端只做视线排序、切换和提示。 */
public final class NpcInteraction {
    private static final KeyMapping TALK = key("talk",GLFW.GLFW_KEY_F);
    private static final KeyMapping SWITCH = key("cycle",GLFW.GLFW_KEY_UNKNOWN);
    private static List<Target> nearby = List.of();
    private static Target selected;
    private static List<Target> fading = List.of();
    private static List<Target> visible = List.of();
    private static UUID manual;
    private static ResourceLocation voiceId;
    private static int voiceTime, fade;
    private static boolean showUseKey;
    private static boolean held;
    private static Object level;

    private static KeyMapping key(String key, int code) {
        return new KeyMapping("key.beloong.npc." + key,KeyConflictContext.IN_GAME,InputConstants.Type.KEYSYM,
                code,"key.categories.beloong.npc");
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(TALK);
        event.register(SWITCH);
    }

    public static void targets(List<Target> entries) {
        nearby = entries;
        level = Minecraft.getInstance().level;
        rank();
    }

    private static Entity entity(Target t) {
        var world = Minecraft.getInstance().level;
        Entity e = world == null ? null : world.getEntity(t.entity());
        return e != null && e.getUUID().equals(t.uuid()) && e.isAlive() ? e : null;
    }

    private static boolean canKey(Target t) {
        return (t.flags() & KEY) != 0 && !TALK.isUnbound();
    }

    private static void rank() {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (p == null || mc.screen != null || p.isSpectator() || !p.isAlive()) {
            selected = null;
            visible = List.of();
            return;
        }
        var eye = p.getEyePosition();
        var look = p.getViewVector(1);
        List<Target> choices = new ArrayList<>();
        Map<Target,Double> scores = new HashMap<>();
        for (var t : nearby) {
            if (!canKey(t) && ((t.flags() & RIGHT) == 0 || (t.flags() & EMPTY) != 0 && !p.getMainHandItem().isEmpty()))
                continue;
            Entity e = entity(t);
            if (e == null || e.getBoundingBox().distanceToSqr(eye) > t.range()*t.range() || !p.hasLineOfSight(e)) continue;
            var delta = e.getBoundingBox().getCenter().subtract(eye);
            double aim = look.dot(delta.normalize());
            if (mc.crosshairPickEntity == e) aim = 1.15;
            if (aim < 0.48 && !e.getBoundingBox().contains(eye)) continue;
            scores.put(t,aim - 0.025*delta.length() + (t.equals(selected) ? 0.05 : 0));
            choices.add(t);
        }
        choices.sort(Comparator.comparingDouble(scores::get).reversed());
        if (manual != null && choices.stream().noneMatch(t -> t.uuid().equals(manual))) manual = null;
        if (manual != null) choices.sort(Comparator.comparing(t -> !t.uuid().equals(manual)));
        visible = choices;
        selected = choices.isEmpty() ? null : choices.getFirst();
    }

    private static void press() {
        var mc = Minecraft.getInstance();
        if (mc.screen != null || selected == null || !canKey(selected) || entity(selected) == null) return;
        if (mc.options.keySwapOffhand.getKey().equals(TALK.getKey())) {
            while (mc.options.keySwapOffhand.consumeClick()) { }
        }
        if (held) return;
        held = true;
        PacketDistributor.sendToServer(new Talk(selected.entity(),selected.uuid()));
    }

    @SubscribeEvent
    public void key(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_RELEASE && TALK.matches(event.getKey(),event.getScanCode())) held = false;
        if (event.getAction() != GLFW.GLFW_RELEASE && TALK.consumeClick()) press();
    }

    @SubscribeEvent
    public void tick(ClientTickEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (mc.level != level || mc.player == null) {
            nearby = List.of();
            selected = null;
            fading = List.of();
            manual = null;
            level = mc.level;
            closeVoice();
        }
        if (voiceTime > 0 && --voiceTime == 0) closeVoice();
        if (nearby.isEmpty()) {
            visible = List.of();
            selected = null;
        } else rank();
        if (!TALK.isDown()) held = false;
        while (TALK.consumeClick()) press();
        while (SWITCH.consumeClick() && visible.size() > 1) {
            int index = nearby.indexOf(selected);
            for (int i=1; i<=nearby.size(); i++) {
                Target t = nearby.get((index+i)%nearby.size());
                if (visible.contains(t)) {
                    manual = t.uuid();
                    rank();
                    break;
                }
            }
        }
        if (selected != null) fading = List.copyOf(visible);
        fade = Math.clamp(fade + (selected == null ? -1 : 1),0,5);
    }

    @SubscribeEvent
    public void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        if (showUseKey && voiceTime > 0 && ChatBoxRender.isRenderChatBox()) {
            var use = Component.translatable("beloong.npc.use",mc.options.keyUse.getTranslatedKeyMessage());
            g.drawCenteredString(mc.font,use,g.guiWidth()/2,g.guiHeight()/2+22,0xffffdd86);
        }
        if (fade == 0) return;
        int slot = 0;
        for (var t : fading) {
            if ((t.flags() & PROMPT) == 0 || slot == 3) continue;
            Entity e = entity(t);
            if (e == null) continue;
            String name = t.name().isEmpty() ? e.getName().getString() : Component.translatable(t.name()).getString();
            String key = (canKey(t) ? TALK : mc.options.keyUse).getTranslatedKeyMessage().getString();
            int w = Math.clamp(mc.font.width(name)+48,86,Math.max(86,g.guiWidth()/3));
            int x = Math.min(g.guiWidth()-w-5,g.guiWidth()*2/3);
            int y = g.guiHeight()/2 - 10 + 23*slot++;
            float alpha = (t.equals(selected) ? 1 : .55f)*fade/5;
            NpcDialogueOptionButton.band(g,x,y,w,20,0,alpha);
            int white = ((int)(255*alpha)<<24) | 0xffffff;
            NpcDialogueOptionButton.icon(g,x+12,y+10,t.icon(),white);
            g.drawString(mc.font,mc.font.plainSubstrByWidth(name,w-30),x+23,y+6,white);
            if (t.equals(selected)) {
                int kw = mc.font.width(key)+8;
                g.fill(x-kw-5,y+3,x-5,y+17,white);
                g.drawString(mc.font,key,x-kw-1,y+6,0xff312c28,false);
            }
        }
    }

    public static void closeVoice() {
        if (voiceId != null && voiceId.equals(ChatBoxUtil.dialoguesResourceLocation)
                && ChatBoxRender.isRenderChatBox() && !ChatBoxUtil.isScreen) ChatBoxUtil.closeDialogBox();
        voiceId = null;
        voiceTime = 0;
        showUseKey = false;
    }

    public static void voice(Voice msg) {
        var mc = Minecraft.getInstance();
        closeVoice();
        if (mc.player == null || msg.chatbox().isEmpty() && msg.text().isEmpty()) return;
        try {
            var id = ResourceLocation.tryParse(msg.chatbox());
            var data = id == null ? null : ChatBoxUtil.dialoguesMap.get(id);
            if (data != null && !ChatBoxRender.isRenderChatBox() && Boolean.FALSE.equals(data.isScreen)
                    && data.dialogues.containsKey("start") && mc.screen == null) {
                ChatBoxUtil.skipDialogues(id,"start",0);
                if (ChatBoxRender.isRenderChatBox() && id.equals(ChatBoxUtil.dialoguesResourceLocation)) {
                    voiceId = id;
                    voiceTime = 110;
                    showUseKey = msg.text().equals("beloong.npc.use");
                    return;
                }
            }
        } catch (RuntimeException ex) {
            BeLoongCore.LOGGER.warn("[BeLoong] NPC voice unavailable: {}",msg.chatbox(),ex);
        }
        if (!msg.text().isEmpty()) mc.player.displayClientMessage(Component.translatable(msg.text(),
                mc.options.keyUse.getTranslatedKeyMessage()),true);
    }
}
