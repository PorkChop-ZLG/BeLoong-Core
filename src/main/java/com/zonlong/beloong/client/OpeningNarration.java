package com.zonlong.beloong.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.npcstory.FinalePayload;
import com.zonlong.beloong.npcstory.NpcClientReadyPayload;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.util.List;
import com.zonlong.beloong.teleport.TeleportTarget;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.UUID;

/** The narration owns the black background until the actual FDLib camera takes over. */
public final class OpeningNarration extends Screen {
    record Caption(String key, int start, int fadeIn, int end, int fadeOut, int row, float scale, Float centerY) {
        Caption(String key, int start, int fadeIn, int end, int fadeOut, int row, float scale) {
            this(key,start,fadeIn,end,fadeOut,row,scale,null);
        }

        double opacity(long millis) {
            double in = Math.clamp((millis - start)/(double)fadeIn,0,1);
            return end == 0 ? in : Math.clamp((end - millis)/(double)fadeOut,0,in);
        }
    }
    private record Timeline(String prompt, int promptAt, List<Caption> captions, JsonElement sounds) {
        private static final Timeline DEFAULT = new Timeline("beloong.opening.continue",10500,List.of(
                new Caption("beloong.opening.cry",600,200,2800,420,0,1.3f),
                new Caption("beloong.opening.dream",3200,800,0,0,-1,1),
                new Caption("beloong.opening.nightmare",3200,800,0,0,0,1),
                new Caption("beloong.opening.echo",7000,1050,0,0,2,1)), null);

        static Timeline load(ResourceLocation file) {
            var resource = Minecraft.getInstance().getResourceManager().getResource(file);
            if (resource.isEmpty()) return DEFAULT;
            try (var reader = resource.orElseThrow().openAsReader()) {
                var value = new Gson().fromJson(reader, Timeline.class);
                if (value.promptAt < 1 || value.promptAt > 120000 || !value.prompt.isEmpty() && !I18n.exists(value.prompt)
                        || value.captions.isEmpty() || value.captions.size() > 32)
                    throw new IllegalArgumentException("Invalid prompt or caption count");
                for (Caption c : value.captions) {
                    if (!I18n.exists(c.key) || c.start < 0 || c.fadeIn <= 0 || c.start + (long)c.fadeIn > value.promptAt
                            || c.end != 0 && (c.end > value.promptAt || c.fadeOut <= 0 || c.end - (long)c.fadeOut < c.start)
                            || c.centerY != null && (!Float.isFinite(c.centerY) || c.centerY < 0 || c.centerY > 1)
                            || c.row < -6 || c.row > 6 || !Float.isFinite(c.scale) || c.scale < .5f || c.scale > 2f)
                        throw new IllegalArgumentException("Invalid caption " + c.key);
                }
                return value;
            } catch (IOException | RuntimeException ex) {
                BeLoongCore.LOGGER.warn("[BeLoong] opening: invalid {}, using default narration", file, ex);
                return DEFAULT;
            }
        }
    }

    private static OpeningNarration active;
    private static final FinaleHandoff transfer = new FinaleHandoff();
    private final Timeline timeline;
    private final OpeningAudio audio;
    private static Object decidedWorld;
    private final UUID token;
    private final Object world;
    private long last, elapsed, confirmed;
    private long lastEpiloguePress = -300;
    private boolean released;

    private final String part;

    private OpeningNarration(UUID token) { this(token,"narration"); }

    private OpeningNarration(UUID token,String part) {
        super(Component.translatable("beloong.opening.continue"));
        this.token = token;
        this.part=part;
        timeline = token == null ? Timeline.DEFAULT : Timeline.load(ResourceLocation.parse("beloong:opening/"+part+".json"));
        audio = new OpeningAudio(OpeningAudio.parse(timeline.sounds, timeline.promptAt));
        this.world = Minecraft.getInstance().level;
        StoryNotifications.enter();
    }

    static boolean presenting() {
        return active != null || transfer.active();
    }

    static void clearTransfer() {
        transfer.reset();
    }

    public static void transfer(UUID id,boolean departing) {
        if (departing) {
            transfer.begin(id);
            StoryNotifications.enter();
        } else transfer.complete(id);
    }

    public static void finale(UUID id,boolean ending) {
        var mc=Minecraft.getInstance();
        if (ending && !transfer.complete(id)) return;
        if (active!=null && id.equals(active.token)) return;
        release();
        decidedWorld=mc.level;
        active=new OpeningNarration(id,ending?"epilogue":"alarm");
    }

    public static void prepare(UUID id) {
        var mc = Minecraft.getInstance();
        decidedWorld = mc.level;
        if (id == null) {
            if (active != null && active.token == null) release();
            return;
        }
        if (active != null && id.equals(active.token)) return;
        boolean replace = active != null && mc.screen == active;
        if (active != null) active.finish(mc,true);
        active = new OpeningNarration(id);
        if (replace) mc.setScreen(active);
    }

    static void release(UUID id) {
        if (active != null && id.equals(active.token)) release();
    }

    static void disconnect() {
        decidedWorld = null;
        release(false);
    }

    static void release() {
        release(true);
    }

    private static void release(boolean connected) {
        var mc = Minecraft.getInstance();
        var old = active;
        active = null;
        if (old == null) return;
        if (mc.screen == old) mc.setScreen(null);
        old.finish(mc,connected);
    }

    private void finish(Minecraft mc, boolean connected) {
        stopAudio();
        // Wait for the fade to finish. A disconnect or dimension change is handled on the server.
        if (connected && part.equals("epilogue") && mc.level == world && mc.player != null
                && mc.player.isAlive() && mc.player.connection.getConnection().isConnected()) {
            PacketDistributor.sendToServer(new FinalePayload.EpilogueClosed(token));
        }
    }

    private void stopAudio() {
        audio.skip();
        audio.interrupt(Minecraft.getInstance().getSoundManager());
    }

    private void suspendClock() {
        released = false;
        last = 0;
        audio.interrupt(Minecraft.getInstance().getSoundManager());
    }

    @Override public void removed() {
        suspendClock();
        super.removed();
    }

    static void tickClient(Minecraft mc) {
        transfer.tick();
        if (active != null && mc.level != active.world) release();
        if (decidedWorld != mc.level && mc.level != null) {
            decidedWorld = mc.level;
            // 加载画面消失时如果资格包还没到，最多用三秒黑场等待。占位期不能确认。
            if (TeleportTarget.LOONG_PALACE_LEVEL.equals(mc.level.dimension())) active = new OpeningNarration(null);
        }
        if (active == null) return;
        if (mc.player == null || !mc.player.isAlive() || active.token == null && active.elapsed >= 3000
                || active.confirmed != 0 && Util.getMillis() - active.confirmed > (active.part.equals("epilogue") ? 260 : 14500)) {
            release();
        } else if (!mc.isWindowActive() || mc.getOverlay() != null) {
            active.suspendClock();
        } else if (mc.screen == null) mc.setScreen(active);
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean keyPressed(int key,int scan,int modifiers) { return true; }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if (button == 0) released = true;
        return true;
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button != 0 || token == null || confirmed != 0 || !released || !minecraft.isWindowActive()) return true;
        released = false;
        // Repeated clicks begun on earlier captions must not dismiss the final page.
        if (part.equals("epilogue")) {
            long previous = lastEpiloguePress;
            lastEpiloguePress = elapsed;
            if (elapsed - previous < 300) return true;
        }
        if (elapsed < timeline.promptAt) {
            if (part.equals("narration")) {
                stopAudio();
                elapsed = timeline.promptAt;
            }
        }
        else {
            stopAudio();
            confirmed = Util.getMillis();
            if (part.equals("alarm")) {
                PacketDistributor.sendToServer(new FinalePayload.AlarmRead(token));
                release();
                ScenePlayer.holdForScene(minecraft);
            } else if (part.equals("narration")) PacketDistributor.sendToServer(new NpcClientReadyPayload.Click(token));
        }
        return true;
    }

    private void line(GuiGraphics g, String id, int y, double opacity, float scale) {
        int a = (int)(255*Math.clamp(opacity,0,1));
        if (a < 5) return;
        g.pose().pushPose();
        g.pose().translate(width / 2f,y,0);
        g.pose().scale(scale,scale,1);
        var rows = font.split(Component.translatable(id), (int)(width*.88/scale));
        for (int i=0;i<rows.size();i++) {
            var row = rows.get(i);
            int offset = Math.round((i-(rows.size()-1)*.5f)*(font.lineHeight+2));
            g.drawString(font,row,-font.width(row)/2,offset,a<<24|0xf2efe6,false);
        }
        g.pose().popPose();
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        long now = Util.getMillis();
        double alpha = confirmed == 0 ? 1 : Math.clamp(1-(now-confirmed)/260.0,0,1);
        int black = part.equals("epilogue") ? (int)(255*alpha) : 255;
        g.fill(0,0,width,height,black << 24);
        if (!minecraft.isWindowActive() || minecraft.getOverlay() != null || minecraft.screen != this) {
            suspendClock();
        } else {
            if (last != 0) elapsed += Math.clamp(now-last,0L,150L);
            last = now;
            if (token != null && confirmed == 0) audio.update(minecraft, elapsed);
            if (GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(),0) == GLFW.GLFW_RELEASE) released = true;
        }
        if (token == null) return;
        int gap = Math.max(14,font.lineHeight+5);
        for (Caption c : timeline.captions) {
            int center = c.centerY == null ? height/2 + gap*c.row : Math.round(c.centerY * height);
            line(g,c.key,center - (int)(font.lineHeight*c.scale/2),c.opacity(elapsed)*alpha,c.scale);
        }
        if (!timeline.prompt.isEmpty() && elapsed >= timeline.promptAt && confirmed == 0)
            line(g,timeline.prompt,(int)(height*.84),.74+.19*Math.sin(now/550.0),.9f);
    }
}
