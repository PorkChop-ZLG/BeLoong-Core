package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.cg.CgCompletionHandler;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import static com.zonlong.beloong.npcstory.NpcScripts.*;
import static com.zonlong.beloong.npcstory.StoryTimePayload.*;

/** 服务端按书签选择当前环境，客户端独立推进演出时间。仅完结留驻需要随书签保存。 */
public final class StoryTime {
    private static final String HOLD = "timeHold";
    private static final Map<UUID, State> states = new HashMap<>();

    private static final class State {
        ResourceLocation dimension;
        Map<String, Line> definitions;
        Target preview = NONE;
        StoryTimePayload sent;
        String owner;
        int restoreTicks;
        boolean warned;
        Stage cgStage;
        UUID cgId;
        List<Cue> cgCues = List.of();
    }

    private record Selection(String name, Line line, Stage stage, CompoundTag book, int priority) {}

    static Target target(StoryTimeData.Time t) {
        return new Target(t.value == null ? INHERIT : t.value, t.moon_phase == null ? INHERIT : t.moon_phase, t.transition);
    }

    private static boolean holds(Line line) {
        return line != null && line.environment != null && "on_dimension_exit".equals(line.environment.time.restore);
    }

    static void completed(ServerPlayer p, String name, Line line, CompoundTag book) {
        if (!StoryProgress.inWorld(p,line)) return;
        if (holds(line)) book.putString(HOLD,p.level().dimension().location().toString());
        else if (line.environment != null && "smooth".equals(line.environment.time.restore)) {
            var state = states.get(p.getUUID());
            if (state != null && name.equals(state.owner)) state.restoreTicks = line.environment.time.restore_ticks;
        }
    }

    private static void prune(ServerPlayer p, ResourceLocation dimension) {
        var data = StoryProgress.saved(p);
        if (data == null) return;
        for (String key : data.getAllKeys()) {
            var book = data.getCompound(key);
            if (!book.contains(HOLD)) continue;
            var line = lines().get(key);
            if (!holds(line) || !StoryProgress.inWorld(p,line) || !dimension.toString().equals(book.getString(HOLD))
                    || !StoryProgress.DONE.equals(book.getString("stage"))) book.remove(HOLD);
        }
    }

    private static Selection select(ServerPlayer p, State state, String cg) {
        if (!Config.NpcStory.enabled.get() || !NpcScripts.available()) return null;
        Selection best = null;
        var saved = StoryProgress.saved(p);
        for (var entry : lines().entrySet()) {
            String name = entry.getKey();
            Line line = entry.getValue();
            if (!StoryProgress.inWorld(p,line)) continue;
            var book = saved == null || !saved.contains(name) ? null : saved.getCompound(name);
            Stage stage;
            int priority;
            if (book != null && StoryProgress.DONE.equals(book.getString("stage"))) {
                if (!holds(line) || !book.contains(HOLD)) continue;
                stage = null;
                priority = 0;
            } else {
                if (book == null || book.isEmpty()) {
                    if (!line.prologue || !NpcPrologueHandler.preparingTime(p,line)) continue;
                    stage = line.stages.getFirst();
                    book = null;
                } else {
                    stage = line.at(book.getString("stage"));
                    if (stage == null) continue;
                    if (line.prologue) {
                        var actor = type(line.actor);
                        var round = PendingStoryRevoke.current(p.server,p.getUUID(),actor);
                        if (round == null || !book.hasUUID("round") || !round.id().equals(book.getUUID("round"))
                                || PendingStoryRevoke.isWaiting(p,actor) || !StoryProgress.earned(p,line.start)) continue;
                    }
                }
                boolean scene = name.equals(ScenePlayback.owner(p));
                boolean camera = cg != null && stage.cg_time_cues.stream().anyMatch(c -> cg.equals(c.cg));
                if (line.environment == null && stage.environment == null && !camera
                        && !(scene && !ScenePlayback.cues(p).isEmpty())) continue;
                priority = scene || camera ? 3 : line.prologue ? 2 : 1;
            }
            if (best != null && !state.warned) {
                BeLoongCore.LOGGER.warn("[BeLoong] StoryTime: multiple environments for {} ({} and {})",
                        p.getUUID(),best.name,name);
                state.warned = true;
            }
            if (best == null || priority > best.priority || priority == best.priority && name.compareTo(best.name) < 0)
                best = new Selection(name,line,stage,book,priority);
        }
        return best;
    }

    static Target base(StoryTimeData.Environment root, StoryTimeData.Environment stage) {
        Target base = root == null ? LIVE : target(root.time).over(LIVE);
        return stage == null ? base : target(stage.time).over(base);
    }

    public static void sync(ServerPlayer p) {
        var state = states.computeIfAbsent(p.getUUID(), k -> new State());
        var dimension = p.level().dimension().location();
        if (!dimension.equals(state.dimension) || state.definitions != lines()) {
            if (!dimension.equals(state.dimension)) {
                state.preview = NONE;
                state.restoreTicks = 0;
            }
            state.dimension = dimension;
            state.definitions = lines();
            state.sent = null;
            state.warned = false;
            prune(p,dimension);
        }
        String cg = CgCompletionHandler.sessionName(p);
        var selected = select(p,state,cg);
        String source = "real", session = "";
        List<Cue> cues = List.of();
        Target base = LIVE;
        state.owner = selected == null ? null : selected.name;
        if (selected != null) {
            var stage = selected.stage;
            base = selected.book!=null && selected.book.getBoolean("naturalTime")
                    ? LIVE : base(selected.line.environment,stage == null ? null : stage.environment);
            String visit = selected.book != null && selected.book.hasUUID("visit")
                    ? selected.book.getUUID("visit").toString() : "preparing";
            source = selected.name + "/" + (stage == null ? StoryProgress.DONE : stage.id) + "#" + visit;
            if (stage != null && selected.book != null && selected.book.getBoolean("cgDone")
                    && stage == state.cgStage && !state.cgCues.isEmpty()) {
                for (var cue : state.cgCues) base = cue.time().over(base);
            }
            if (stage != null && selected.name.equals(ScenePlayback.owner(p))) {
                cues = ScenePlayback.cues(p);
                if (!cues.isEmpty()) session = "page/" + ScenePlayback.token(p);
            } else if (stage != null && cg != null) {
                UUID id = CgCompletionHandler.sessionId(p);
                if (stage != state.cgStage || !id.equals(state.cgId)) {
                    state.cgStage = stage;
                    state.cgId = id;
                    state.cgCues = stage.cg_time_cues.stream().filter(c -> cg.equals(c.cg))
                            .map(c -> new Cue("",c.tick,target(c.time))).sorted(Comparator.comparingInt(Cue::index)).toList();
                }
                cues = state.cgCues;
                if (!cues.isEmpty()) session = "cg/" + id;
            }
        } else if (state.restoreTicks > 0) {
            base = new Target(REAL,REAL,state.restoreTicks);
        } else if (state.sent != null && state.sent.source().equals("real")) {
            base = state.sent.base();
        }
        state.restoreTicks = 0;
        var packet = new StoryTimePayload(dimension,source,base,state.preview,session,cues);
        if (!packet.equals(state.sent)) {
            PacketDistributor.sendToPlayer(p,packet);
            state.sent = packet;
        }
    }

    static StoryTimePayload inspect(ServerPlayer p, Target preview) {
        sync(p);
        var state = states.get(p.getUUID());
        if (preview != null) {
            state.preview = preview;
            sync(p);
        }
        return state.sent;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void tick(ServerTickEvent.Post event) {
        for (var p : event.getServer().getPlayerList().getPlayers()) sync(p);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            states.remove(p.getUUID());
            sync(p);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void changed(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sync(p);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            var state = states.get(p.getUUID());
            if (state != null) state.sent = null;
            sync(p);
        }
    }

    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent e) { states.remove(e.getEntity().getUUID()); }

    @SubscribeEvent
    public void stopped(ServerStoppedEvent e) { states.clear(); }
}
