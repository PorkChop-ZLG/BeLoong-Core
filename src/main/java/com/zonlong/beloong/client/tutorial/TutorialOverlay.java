package com.zonlong.beloong.client.tutorial;

import by.dragonsurvivalteam.dragonsurvival.server.handlers.ServerFlightHandler;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.FlightData;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.TreasureRestData;
import com.mojang.logging.LogUtils;
import com.zonlong.beloong.client.TutorialBridge;
import com.zonlong.beloong.tutorial.TutorialFlight;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

/** Client-only projection of a server-owned objective. A missing locator never locks input. */
public final class TutorialOverlay {
    private static final Set<String> WARNED = new HashSet<>();
    private static String id = "", fading = "";
    private static String castPrompt = "";
    private static long castStarted;

    public static void castPrompt(String next) {
        if (castPrompt.equals(next)) return;
        castPrompt = next;
        castStarted = Util.getMillis();
    }
    private static long started, finished, flashed;
    private static int wood, iron;
    private static boolean inShop;
    private static String ability = "";
    private static int slot;
    private static Boolean skillWindow;

    public static void ability(String name, int index) {
        ability = name;
        slot = index;
        skillWindow = null; // An initial closed window must be reported even if no UI ever opens.
    }

    private static boolean slotLesson() {
        return id.equals("sword_slot") || id.equals("sword_close") || id.startsWith("curse_");
    }

    private static boolean castLesson() {
        return id.equals("breath_cast") || id.equals("pig_drill") || id.equals("creeper_drill");
    }

    private static Screen broken;
    private static int rejected = -1;

    public static void install() {
        NeoForge.EVENT_BUS.register(new DragonMenuExit());
        NeoForge.EVENT_BUS.register(new TutorialOverlay());
    }

    public static void configure(java.util.List<com.zonlong.beloong.tutorial.TutorialDefinition.Step> steps) {
        GuideRenderer.configure(steps);
    }

    public static void update(String next, int first, int second) {
        if (!next.equals(id)) {
            long now = Util.getMillis();
            if (next.isEmpty() && Minecraft.getInstance().screen == null && !id.endsWith("_done")
                    && !castLesson() && !id.equals("breath_release") && !slotLesson()
                    && !id.equals("wake") && !id.startsWith("growth")) {
                fading = id;
                finished = now;
            } else fading = "";
            if (next.equals("curse_lesson") && !id.startsWith("curse_")) AbilityScreenGuide.resetCurse();
            id = next;
            started = now;
            broken = null;
            rejected = -1;
        }
        wood = Math.clamp(first,0,6);
        iron = Math.clamp(second,0,1);
    }

    @SubscribeEvent
    public void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        castPrompt("");
        TutorialBridge.clear();
        ability("", -1);
        fading = "";
        inShop = false;
        broken = null;
        rejected = -1;
    }

    // A JEI sub-screen may temporarily replace the shop. Only return control once we get back to the world.
    @SubscribeEvent
    public void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (slotLesson()) {
            boolean open = mc.screen != null;
            // An unrelated menu must neither satisfy the visit nor report an early close.
            boolean report = !id.startsWith("curse_") || !open || AbilityScreenGuide.cursePanel(mc.screen);
            if (report && (skillWindow == null || skillWindow != open)) {
                skillWindow = open;
                TutorialBridge.skillWindow(open);
            }
        }
        if (broken != mc.screen) broken = null;
        if (mc.screen == null) {
            rejected = -1;
            if (inShop) {
                inShop = false;
                TutorialBridge.shopClosed();
            }
        } else {
            fading = "";
            if (!inShop && mc.screen != broken) {
                try {
                    if (ShopScreenGuide.shop(mc.screen) != null) {
                        inShop = true;
                        TutorialBridge.shopOpened();
                    }
                } catch (RuntimeException | LinkageError ex) {
                    incompatible(mc.screen,ex);
                }
            }
        }
    }

    @SubscribeEvent
    public void renderHud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.screen != null || mc.getOverlay()!=null || mc.player == null || mc.options.hideGui
                || !mc.player.isAlive() || mc.player.isSpectator()) return;
        long now = Util.getMillis();
        if (!castPrompt.isEmpty()) {
            GuideRenderer.hud(event.getGuiGraphics(),castPrompt,now-castStarted,-1);
            return;
        }
        if (id.isEmpty()) {
            if (!fading.isEmpty() && now-finished < 250)
                GuideRenderer.hud(event.getGuiGraphics(),fading,now-started,now-finished);
            return;
        }
        if (id.endsWith("_done") || id.equals("sword_close")) return;
        if (castLesson()) {
            String action = AbilityScreenGuide.prompt(mc.player, ability, id.equals("creeper_drill"));
            String heading = id.endsWith("_drill") ? id : "";
            GuideRenderer.hud(event.getGuiGraphics(), action, now-started, -1, heading);
            return;
        }
        String prompt = id;
        if (id.equals("wake") && !TreasureRestData.getData(mc.player).isResting()) return;
        if (id.equals("glide") || id.equals("flight") || id.equals("takeoff")) {
            if (!TutorialFlight.airborne(mc.player))
                prompt = FlightData.getData(mc.player).isWingsSpread() ? "takeoff" : "flight";
            else if (!id.equals("glide") || ServerFlightHandler.isGliding(mc.player)) return;
        }
        GuideRenderer.hud(event.getGuiGraphics(),prompt,now-started,-1);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void renderScreen(ScreenEvent.Render.Post event) {
        Screen screen = event.getScreen();
        if (id.isEmpty() || screen != Minecraft.getInstance().screen) return;
        GuideFrame frame;
        if (id.startsWith("curse_")) {
            try {
                frame=AbilityScreenGuide.curse(screen,ability,id.equals("curse_close"));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                incompatible(screen,ex);
                frame=new GuideFrame("curse_return");
            }
        } else if (id.equals("sword_close")) {
            frame = new GuideFrame("sword_close");
        } else if (id.equals("sword_slot")) {
            if (screen == broken) frame = new GuideFrame("sword_drag");
            else {
                try {
                    frame = AbilityScreenGuide.locate(screen, ability, slot);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    incompatible(screen, ex);
                    frame = new GuideFrame("sword_drag");
                }
            }
        } else if (id.equals("craft_shield")) {
            if (screen == broken) frame = fallback(screen);
            else {
                try {
                    frame = JeiScreenGuide.locate(screen);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    incompatible(screen,ex);
                    frame = fallback(screen);
                }
            }
        } else if (id.equals("transform")) {
            frame = JeiScreenGuide.transformation(screen);
        } else frame = shopFrame(screen);
        if (frame == null) return;
        var g = event.getGuiGraphics();
        g.pose().pushPose();
        try {
            g.pose().translate(0,0,410);
            long now = Util.getMillis();
            GuideRenderer.screen(g,frame,event.getMouseX(),event.getMouseY(),now,now-flashed < 260,id.equals("shop_buy"),wood,iron);
        } finally {
            g.pose().popPose();
        }
    }

    private static GuideFrame fallback(Screen screen) {
        if (id.equals("craft_shield")) return screen instanceof AbstractContainerScreen<?>
                || screen.getClass().getName().equals("mezz.jei.gui.recipes.RecipesGui") ? new GuideFrame("craft_manual") : null;
        if (id.equals("shop_buy") || id.equals("shop_sell")) return new GuideFrame(id.equals("shop_buy") ? "select_buy" : "select_sell");
        return null;
    }

    private static GuideFrame shopFrame(Screen screen) {
        if (!id.startsWith("shop_") && !id.equals("sell_done")) return null;
        if (broken == screen) return fallback(screen);
        try {
            var shop = ShopScreenGuide.shop(screen);
            return shop == null ? null : ShopScreenGuide.locate(shop,screen,id,wood,iron);
        } catch (RuntimeException | LinkageError ex) {
            incompatible(screen,ex);
            return fallback(screen);
        }
    }

    private static void incompatible(Screen screen, Throwable ex) {
        broken = screen;
        if (WARNED.add(screen.getClass().getName())) {
            LogUtils.getLogger().warn("[BeLoong] tutorial: UI locator unavailable for {}",screen.getClass().getName(),ex);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouseDown(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!id.equals("shop_buy")) return;
        GuideFrame frame = shopFrame(event.getScreen());
        if (frame != null && !frame.accepts(event.getMouseX(),event.getMouseY())) {
            flashed = Util.getMillis();
            rejected = event.getButton();
            event.setCanceled(true);
        } else rejected = -1;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void mouseUp(ScreenEvent.MouseButtonReleased.Pre event) {
        if (rejected == event.getButton()) {
            rejected = -1;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void drag(ScreenEvent.MouseDragged.Pre event) {
        if (rejected == event.getMouseButton()) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void keyDown(ScreenEvent.KeyPressed.Pre event) {
        if (!id.equals("shop_buy")) return;
        // Keep Escape, inventory close, quantity inputs and their editing shortcuts usable.
        if (event.getKeyCode() != GLFW.GLFW_KEY_TAB) return;
        var frame = shopFrame(event.getScreen());
        if (frame != null && frame.strict) event.setCanceled(true);
    }

    private TutorialOverlay() {}
}
