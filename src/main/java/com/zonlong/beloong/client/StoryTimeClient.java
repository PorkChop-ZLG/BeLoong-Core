package com.zonlong.beloong.client;

import com.zonlong.beloong.client.storytime.StoryTimeController;
import com.zonlong.beloong.compat.chatbox.SceneScript;
import com.zonlong.beloong.npcstory.StoryTimePayload;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import static com.zonlong.beloong.npcstory.StoryTimePayload.*;

/** 仅消费本世界、本场演出已经展示的节点。预览期间仍推进底层状态。 */
public final class StoryTimeClient {
    private StoryTimeClient() {}
    private static ClientLevel world;
    private static StoryTimePayload state;
    private static Target local = NONE, applied = LIVE;
    private static UUID playing;
    private static int elapsed, nextCue;

    static void clear() {
        if (world == null) return;
        StoryTimeController.reset();
        world = null;
        state = null;
        local = NONE;
        applied = LIVE;
        playing = null;
        elapsed = nextCue = 0;
    }

    public static void receive(StoryTimePayload msg) {
        var level = Minecraft.getInstance().level;
        if (level == null || !msg.dimension().equals(level.dimension().location())) return;
        if (world != level) clear();
        world = level;
        if (state == null || !msg.session().equals(state.session()) || !msg.cues().equals(state.cues())
                || !msg.source().equals(state.source()) && !state.source().endsWith("#preparing")) {
            local = NONE;
            nextCue = 0;
        }
        state = msg;
        if (playing != null && msg.session().equals("cg/" + playing)) advanceCg();
        apply();
    }

    private static void apply() {
        Target target = local.equals(NONE) ? state.base() : local.over(state.base());
        if (!state.preview().equals(NONE)) target = state.preview().over(target);
        if (target.anchor() >= 0) {
            StoryTimeController.clock(world,target.anchor(),target.limit(),target.moon(),target.rate());
        } else if (applied.anchor() >= 0 || target.value() != applied.value() || target.moon() != applied.moon()) {
            StoryTimeController.apply(world,target.value(),target.moon(),target.ticks());
        }
        applied = target;
    }

    static void page(int token, SceneScript.Page page) {
        if (state == null || world != Minecraft.getInstance().level || !state.session().equals("page/" + token)) return;
        for (var cue : state.cues()) {
            if (cue.index() == page.index() && cue.group().equals(page.group())) {
                local = cue.time().over(local);
                apply();
                return;
            }
        }
    }

    static void endPage(int token) {
        if (state != null && state.session().equals("page/" + token)) {
            local = NONE;
            apply();
        }
    }

    private static void advanceCg() {
        while (nextCue < state.cues().size() && state.cues().get(nextCue).index() <= elapsed) {
            local = state.cues().get(nextCue++).time().over(local);
        }
    }

    static void tick(Minecraft mc, UUID cg) {
        if (world != mc.level) clear();
        if (state == null) return;
        if (!mc.isPaused()) StoryTimeController.tick(world);
        if (cg == null && playing == null) return;
        if (!java.util.Objects.equals(playing,cg)) {
            // Keep the final cue until the server settles the visit. Reapplying the old
            // stage here flashes the preceding night before the wake packet arrives.
            playing = cg;
            elapsed = nextCue = 0;
        } else if (!mc.isPaused()) elapsed++;
        if (cg != null && nextCue < state.cues().size() && state.session().equals("cg/" + cg)) {
            int before = nextCue;
            advanceCg();
            if (before != nextCue) apply();
        }
    }
}
