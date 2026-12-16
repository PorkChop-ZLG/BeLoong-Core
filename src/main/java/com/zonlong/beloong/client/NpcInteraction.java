package com.zonlong.beloong.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import com.zonlong.beloong.npcstory.InteractionPayload.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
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
    private static int fade;
    private static Target rendered;
    private static boolean held;
    private static Object level, viewer;

    private static KeyMapping key(String key, int code) {
        return new KeyMapping("key.beloong.npc." + key,KeyConflictContext.IN_GAME,InputConstants.Type.KEYSYM,
                code,"key.categories.beloong.npc");
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(TALK);
        event.register(SWITCH);
    }

    public static void targets(List<Target> entries) {
        checkWorld(Minecraft.getInstance());
        nearby = entries;
        rank();
    }

    static void dialogueOpened() {
        nearby = List.of();
        visible = List.of();
        fading = List.of();
        selected = null;
        rendered = null;
        manual = null;
        fade = 0;
    }

    private static Entity entity(Target t) {
        var world = Minecraft.getInstance().level;
        Entity e = world == null ? null : world.getEntity(t.entity());
        return e != null && e.getUUID().equals(t.uuid()) && e.isAlive() ? e : null;
    }

    private static boolean canKey(Target t) {
        return (t.flags() & KEY) != 0 && !TALK.isUnbound();
    }

    private static boolean sharesSwap() {
        return Minecraft.getInstance().options.keySwapOffhand.getKey().equals(TALK.getKey());
    }

    private static boolean canRight(Target t, Entity e) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        return p != null && !p.isSpectator() && p.isAlive() && mc.screen == null
                && (t.flags() & RIGHT) != 0 && ((t.flags() & EMPTY) == 0 || p.getMainHandItem().isEmpty())
                && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == e
                && p.level().getWorldBorder().isWithinBounds(e.blockPosition())
                && p.canInteractWithEntity(e,0) && p.hasLineOfSight(e)
                && e.getBoundingBox().distanceToSqr(p.getEyePosition()) <= t.range()*t.range();
    }

    // 在原版依次尝试实体、主手、副手之前决定本次点击的唯一去向。
    @SubscribeEvent
    public void rightClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND) return;
        for (var t : nearby) {
            Entity e = entity(t);
            if (e != null && canRight(t,e)) {
                event.setSwingHand(false);
                event.setCanceled(true);
                PacketDistributor.sendToServer(new Talk(t.entity(),t.uuid(),true));
                return;
            }
        }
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
            boolean hidden = (t.flags() & PROMPT) == 0 || mc.options.hideGui;
            if (hidden && (sharesSwap() || !canKey(t))) continue;
            Entity e = entity(t);
            if (e == null || e.getBoundingBox().distanceToSqr(eye) > t.range()*t.range() || !p.hasLineOfSight(e)) continue;
            if (!canKey(t) && !canRight(t,e)) continue;
            var delta = e.getBoundingBox().getCenter().subtract(eye);
            double aim = look.dot(delta.normalize());
            if (mc.crosshairPickEntity == e) aim = 1.15;
            if (canKey(t) && aim < 0.48 && !e.getBoundingBox().contains(eye)) continue;
            scores.put(t,aim - 0.025*delta.length() + (t.equals(selected) ? 0.05 : 0));
            choices.add(t);
        }
        if (choices.stream().anyMatch(t -> (t.flags() & PROMPT) != 0))
            choices.removeIf(t -> (t.flags() & PROMPT) == 0);
        choices.sort(Comparator.comparingDouble(scores::get).reversed());
        if (manual != null && choices.stream().noneMatch(t -> t.uuid().equals(manual))) manual = null;
        if (manual != null) choices.sort(Comparator.comparing(t -> !t.uuid().equals(manual)));
        visible = choices;
        selected = choices.isEmpty() ? null : choices.getFirst();
    }

    private static void press() {
        var mc = Minecraft.getInstance();
        rank();
        if (mc.screen != null || selected == null || !canKey(selected) || entity(selected) == null) return;
        if (sharesSwap()) {
            if (mc.options.hideGui || !selected.equals(rendered)) return;
            while (mc.options.keySwapOffhand.consumeClick()) { }
        }
        if (held) return;
        held = true;
        PacketDistributor.sendToServer(new Talk(selected.entity(),selected.uuid(),false));
    }

    @SubscribeEvent
    public void key(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_RELEASE && TALK.matches(event.getKey(),event.getScanCode())) held = false;
        if (event.getAction() != GLFW.GLFW_RELEASE && TALK.consumeClick()) press();
    }

    private static void checkWorld(Minecraft mc) {
        if (mc.level != level || mc.player != viewer) {
            dialogueOpened();
            held = false;
            level = mc.level;
            viewer = mc.player;
        }
    }

    @SubscribeEvent
    public void tick(ClientTickEvent.Pre event) {
        checkWorld(Minecraft.getInstance());
        GuideOverlay.tick();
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
        if (selected == null) rendered = null;
        if (selected != null) fading = List.copyOf(visible);
        fade = Math.clamp(fade + (selected == null ? -1 : 1),0,5);
    }

    @SubscribeEvent
    public void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        rendered = null;
        if (mc.screen != null || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        GuideOverlay.render(g);
        if (fade == 0) return;
        int slot = 0;
        for (var t : fading) {
            if ((t.flags() & PROMPT) == 0 || slot == 3) continue;
            Entity e = entity(t);
            if (e == null || !canKey(t) && !canRight(t,e)) continue;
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
                rendered = t;
                int kw = mc.font.width(key)+8;
                g.fill(x-kw-5,y+3,x-5,y+17,white);
                g.drawString(mc.font,key,x-kw-1,y+6,0xff312c28,false);
            }
        }
    }

    public static void voice(Voice msg) {
        GuideOverlay.receive(msg);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void confirm(InputEvent.MouseButton.Pre event) {
        if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_LEFT && event.getAction() == GLFW.GLFW_PRESS
                && GuideOverlay.confirm()) event.setCanceled(true);
    }
}
