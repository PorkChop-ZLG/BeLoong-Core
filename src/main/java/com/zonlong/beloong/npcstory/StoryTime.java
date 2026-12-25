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

/** 服务端按书签选择当前环境，客户端独立推进演出时间。分组计时与完结留驻随书签保存。 */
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
        Selection selection;
        boolean natural, done;
        int pageToken;
        UUID sessionId;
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
                best = state.selection != null && line == state.selection.line && stage == state.selection.stage
                        && book == state.selection.book && priority == state.selection.priority
                        ? state.selection : new Selection(name,line,stage,book,priority);
        }
        return best;
    }

    static Target base(StoryTimeData.Environment root, StoryTimeData.Environment stage) {
        Target base = root == null ? LIVE : target(root.time).over(LIVE);
        return stage == null ? base : target(stage.time).over(base);
    }

    static void carry(CompoundTag old, CompoundTag next, Stage stage) {
        StoryTimeClock.carry(old,next,stage);
    }

    public static void sync(ServerPlayer p) {
        sync(p,false);
    }

    private static void sync(ServerPlayer p, boolean advance) {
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
            state.cgStage = null;
            state.cgCues = List.of();
            state.warned = false;
            prune(p,dimension);
        }
        String cg = CgCompletionHandler.sessionName(p);
        var selected = select(p,state,cg);
        Stage stage = selected == null ? null : selected.stage;
        CompoundTag book = selected == null ? null : selected.book;
        boolean natural = book != null && book.getBoolean("naturalTime");
        boolean moving = book != null && !natural && StoryTimeClock.moving(stage);
        if (moving) {
            StoryTimeClock.resume(book,stage.environment.time);
            if (advance && (stage.environment.time.start == null || state.selection != null
                    && state.selection.book == book)) StoryTimeClock.tick(book);
        }
        boolean done = book != null && book.getBoolean("cgDone");
        boolean page = stage != null && selected.name.equals(ScenePlayback.owner(p));
        int token = page && !ScenePlayback.cues(p).isEmpty() ? ScenePlayback.token(p) : 0;
        UUID sessionId = stage == null || cg == null || page ? null : CgCompletionHandler.sessionId(p);
        // 一个 visit 对应一个书签对象。封顶前每刻只更新书签，来源字符串及网络包仅在状态变化时构造。
        if (state.sent != null && selected == state.selection && state.natural == natural && state.done == done
                && state.pageToken == token && Objects.equals(state.sessionId,sessionId)
                && state.sent.preview().equals(state.preview) && state.restoreTicks == 0) return;
        state.selection = selected;
        state.natural = natural;
        state.done = done;
        state.pageToken = token;
        state.sessionId = sessionId;

        String source = "real", session = "";
        List<Cue> cues = List.of();
        Target base = LIVE;
        state.owner = selected == null ? null : selected.name;
        if (selected != null) {
            base = natural ? LIVE : base(selected.line.environment,stage == null ? null : stage.environment);
            // 只有旧格式在指令定位时固定到终点。分组从所在组的起点开始。
            if (moving && (stage.environment.time.start != null || !book.getBoolean("restore"))) {
                var time = stage.environment.time;
                base = new Target(base.value(),base.moon(),0,StoryTimeClock.read(book),time.limit(),time.rate);
            } else if (!natural && book != null && stage != null && stage.environment == null
                    && !stage.cg_time_cues.isEmpty()) {
                // 旧档可能直接停在共眠幕，尚无递交的入场锚点。
                StoryTimeClock.restoreHold(selected.line,stage,book);
                if (book.getBoolean("skyHold")) {
                    int entry = StoryTimeClock.read(book);
                    base = new Target(entry % StoryTimeClock.DAY,base.moon(),0,entry,entry,0);
                }
            }
            String visit = book != null && book.hasUUID("visit") ? book.getUUID("visit").toString() : "preparing";
            source = selected.name + "/" + (stage == null ? StoryProgress.DONE : stage.id) + "#" + visit;
            if (stage != null && done && stage == state.cgStage && !state.cgCues.isEmpty()) {
                for (var cue : state.cgCues) base = cue.time().over(base);
            }
            if (token != 0) {
                cues = ScenePlayback.cues(p);
                session = "page/" + token;
            } else if (sessionId != null) {
                if (stage != state.cgStage || !sessionId.equals(state.cgId)) {
                    state.cgStage = stage;
                    state.cgId = sessionId;
                    state.cgCues = stage.cg_time_cues.stream().filter(c -> cg.equals(c.cg))
                            .map(c -> new Cue("",c.tick,target(c.time))).sorted(Comparator.comparingInt(Cue::index)).toList();
                    if (book != null && book.getBoolean("skyHold"))
                        state.cgCues = remainingCues(state.cgCues, StoryTimeClock.read(book));
                }
                cues = state.cgCues;
                if (!cues.isEmpty()) session = "cg/" + sessionId;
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

    // 极快流程在第一夜进入共眠，跳过当晚已经经过的时间点，不能为补午夜多转一整天。
    static List<Cue> remainingCues(List<Cue> cues, int entry) {
        if (entry >= StoryTimeClock.DAY || cues.isEmpty()) return cues;
        int first = 0;
        while (first < cues.size()) {
            int value = cues.get(first).time().value();
            if (value < 0 || value > entry || first > 0 && value < cues.get(first-1).time().value()) break;
            first++;
        }
        return cues.subList(first,cues.size());
    }

    static StoryTimePayload inspect(ServerPlayer p, Target preview) {
        sync(p);
        var state = states.get(p.getUUID());
        if (preview != null) {
            state.preview = preview;
            sync(p);
        }
        // 查询时读当前书签，不改动用于网络去重的入场包。
        var msg = state.sent;
        var base = msg.base();
        if (base.rate() == 0) return msg;
        var current = new Target(base.value(),base.moon(),0,StoryTimeClock.read(state.selection.book),
                base.limit(),base.rate());
        return new StoryTimePayload(msg.dimension(),msg.source(),current,msg.preview(),msg.session(),msg.cues());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void tick(ServerTickEvent.Post event) {
        for (var p : event.getServer().getPlayerList().getPlayers()) sync(p,true);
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
