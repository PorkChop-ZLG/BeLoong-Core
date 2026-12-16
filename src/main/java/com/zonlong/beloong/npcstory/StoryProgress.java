package com.zonlong.beloong.npcstory;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.dialogue.NpcDialogueStage;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.*;

import static com.zonlong.beloong.npcstory.NpcScripts.*;

/** 只在服务端线程访问。书签与玩家一起保存，角色租约继续使用原有的世界轮次。 */
final class StoryProgress {
    static final String DONE = "done";
    private static final String KEY = "BeloongStoryV1";

    private static CompoundTag child(CompoundTag parent, String key) {
        if (!parent.contains(key, CompoundTag.TAG_COMPOUND)) parent.put(key, new CompoundTag());
        return parent.getCompound(key);
    }

    static CompoundTag data(ServerPlayer p) {
        return child(child(p.getPersistentData(), Player.PERSISTED_NBT_TAG), KEY);
    }

    static CompoundTag book(ServerPlayer p, String name) {
        return data(p).getCompound(name);
    }

    static String current(ServerPlayer p, String name) {
        return book(p, name).getString("stage");
    }

    static boolean read(ServerPlayer p, String topic) {
        return topic != null && data(p).getCompound("read").getBoolean(topic);
    }

    static void markRead(ServerPlayer p, String topic) {
        child(data(p), "read").putBoolean(topic, true);
    }

    static NpcEntity actor(ServerPlayer p, String name) {
        if (name == null) return null;
        var type = type(name);
        var round = PendingStoryRevoke.current(p.server, p.getUUID(), type);
        if (round != null) {
            return p.serverLevel().getEntity(round.actor()) instanceof NpcEntity npc && npc.isAlive()
                    && npc.getType() == type && p.getUUID().equals(npc.owner()) ? npc : null;
        }
        NpcEntity found = null;
        for (var npc : LoadedNpcIndex.loadedIn(p.serverLevel())) {
            if (npc.getType() != type || !p.getUUID().equals(npc.owner()) || !npc.isAlive()) continue;
            if (found != null) return null;
            found = npc;
        }
        return found;
    }

    static boolean earned(ServerPlayer p, String name) {
        return NpcDialogueStage.isEarned(p, id(name));
    }

    private static boolean inWorld(ServerPlayer p, Line line) {
        return line.dimension == null || line.dimension.equals(p.level().dimension().location().toString());
    }

    static boolean active(ServerPlayer p, String name, String stage) {
        var line = lines.get(name);
        return line != null && Config.NpcStory.enabled.get() && inWorld(p, line)
                && stage.equals(current(p, name)) && book(p,name).getBoolean("ready")
                && !book(p,name).getBoolean("blocked") && !book(p,name).getBoolean("answered")
                && (!line.prologue || validRound(p, line, book(p,name)));
    }

    // 开场、租约和离线结算统一从这里读取通关状态。迁移前才回退到旧档终点。
    static boolean finished(ServerPlayer player, NpcStory story) {
        for (var entry : lines.entrySet()) {
            Line line = entry.getValue();
            if (line.prologue && story.startAdvancement().toString().equals(line.start)) {
                String stage = current(player,entry.getKey());
                if (!stage.isEmpty() && !stage.equals("pending_review")) return DONE.equals(stage);
            }
        }
        return NpcDialogueStage.isEarned(player, story.endAdvancement());
    }

    private static boolean validRound(ServerPlayer p, Line line, CompoundTag state) {
        var type = type(line.actor);
        var round = PendingStoryRevoke.current(p.server, p.getUUID(), type);
        return !PendingStoryRevoke.isWaiting(p,type) && earned(p, line.start)
                && (round == null ? !state.hasUUID("round") :
                state.hasUUID("round") && round.id().equals(state.getUUID("round")));
    }

    static void resetPrologue(ServerPlayer p) {
        lines.forEach((name,line) -> {
            if (line.prologue) data(p).remove(name);
        });
        ScriptTalk.close(p);
    }

    // 本轮刚开场，禁止再根据曾经去过的地点推测幕号。
    static void opening(ServerPlayer p) {
        lines.forEach((name,line) -> {
            if (line.prologue) move(p, name, line, line.stages.getFirst().id, false);
        });
    }

    static String preview(ServerPlayer p, Line line) {
        if (!line.prologue) return line.stages.getFirst().id;
        if (!earned(p, line.start)) return "not_started";
        if (earned(p,"beloong:npc/5_1") && earned(p,"beloong:npc/3_1")
                && earned(p,"beloong:npc/2_1") && earned(p,"beloong:npc/1_1")
                && earned(p,"beloong:npc/4_1") && earned(p,"beloong:beloong/root")) return DONE;
        if (!earned(p, "beloong:npc/1_0")) return line.stages.getFirst().id;
        if (!earned(p, "beloong:npc/1_1")) return "meet";
        // 旧的地点和方块使用记录必须位于前一段对话之后。
        if (!ordered(p, "1_1", "2_0")) return "stone";
        if (!earned(p, "beloong:npc/2_1")) return "teach";
        if (!ordered(p, "2_1", "3_0")) return "walk_throne";
        if (!earned(p, "beloong:npc/3_1")) return "audience";

        var npc = actor(p, line.actor);
        if (npc != null && id("beloong:mo_route_3").equals(npc.routeName())) {
            return npc.routeFinished() && earned(p, "beloong:npc/4_1") ? "pool" : "walk_pool";
        }
        return "ask";
    }

    private static boolean ordered(ServerPlayer p, String first, String second) {
        var before = p.server.getAdvancements().get(id("beloong:npc/" + first));
        var after = p.server.getAdvancements().get(id("beloong:npc/" + second));
        if (before == null || after == null) return false;
        var a = p.getAdvancements().getOrStartProgress(before);
        var b = p.getAdvancements().getOrStartProgress(after);
        return a.isDone() && b.isDone() && a.getFirstProgressDate() != null && b.getFirstProgressDate() != null
                && !b.getFirstProgressDate().isBefore(a.getFirstProgressDate());
    }

    private static void start(ServerPlayer p, String name, Line line) {
        if (line.after != null && !DONE.equals(current(p,line.after))) return;
        if (line.start != null && !earned(p,line.start)) return;
        if (!line.prologue) {
            move(p,name,line,line.stages.getFirst().id,false);
            return;
        }
        if (PendingStoryRevoke.isWaiting(p,type(line.actor)) || CgCompletionHandler.isPlaying(p)) return;
        String stage = preview(p,line);
        if (!DONE.equals(stage) && earned(p,"beloong:npc/5_1")) {
            BeLoongCore.LOGGER.warn("[BeLoong] NPC migration paused, inconsistent old progress: {} {}", p.getUUID(),name);
            move(p,name,line,"pending_review",true);
            return;
        }
        if (!DONE.equals(stage) && actor(p,line.actor) == null) return;
        BeLoongCore.LOGGER.info("[BeLoong] NPC story migration: {} {} -> {}",p.getUUID(),name,stage);
        move(p,name,line,stage,true);
    }

    static void move(ServerPlayer p, String name, Line line, String next, boolean restore) {
        CompoundTag state = new CompoundTag();
        state.putString("stage", next);
        state.putUUID("visit", UUID.randomUUID());
        if (line.actor != null) {
            var round = PendingStoryRevoke.current(p.server, p.getUUID(), type(line.actor));
            if (round != null) state.putUUID("round", round.id());
        }
        data(p).put(name,state);
        if (restore) state.putBoolean("restore",true);
        if (!DONE.equals(next) && line.at(next) != null) prepare(p,line,line.at(next),state);
    }

    private static void prepare(ServerPlayer p, Line line, Stage s, CompoundTag state) {
        if (!inWorld(p,line)) return;
        NpcEntity npc = actor(p,line.actor);
        if (line.actor != null && npc == null) return;
        boolean restore = state.getBoolean("restore");
        if (s.event != null) {
            // 专用可重复判据，在进入这一幕时重新布防，不撤销玩家的公开成就。
            var holder = p.server.getAdvancements().get(id(s.event));
            if (holder == null || holder.value().display().isPresent()) {
                fail(p,state,"Expected a dedicated hidden advancement: " + s.event);
                return;
            }
            for (var criterion : holder.value().criteria().keySet()) p.getAdvancements().revoke(holder, criterion);
        }
        if (!restore && !NpcActions.run(p, npc, s.enter)) {
            fail(p,state,"Cannot perform stage entry actions: " + s.id);
            return;
        }
        if (npc != null) {
            if (s.route != null) {
                if (!restore || !id(s.route).equals(npc.routeName())) npc.setRoute(id(s.route));
                state.putUUID("guide",npc.getUUID());
            }
            var story = NpcStoryLoader.INSTANCE.get(npc.getType());
            if (story != null && story.lease().renewal() && !restore) {
                long now = p.level().getGameTime();
                npc.setLease(now,story.expiryAt(now));
            }
        }
        state.putBoolean("ready",true);
    }

    private static void fail(ServerPlayer p, CompoundTag state, String error) {
        state.putBoolean("blocked",true);
        BeLoongCore.LOGGER.error("[BeLoong] NPC story paused for {}: {}",p.getUUID(),error);
    }

    static void result(ServerPlayer p, String name, String stage, String result) {
        if (!active(p,name,stage)) return;
        var line = lines.get(name);
        var s = line.at(stage);
        if (s == null || !result.equals(s.result)) return;
        book(p,name).putBoolean("answered",true);
        update(p,name,line);
    }

    static void tick(ServerPlayer p) {
        if (!Config.NpcStory.enabled.get() || !p.isAlive() || p.isSpectator()) return;
        lines.forEach((name,line) -> update(p,name,line));
    }

    private static void update(ServerPlayer p, String name, Line line) {
        CompoundTag state = book(p,name);
        if (!inWorld(p,line)) {
            if (state.isEmpty() && line.prologue && earned(p,"beloong:npc/5_1")) start(p,name,line);
            return;
        }
        if (state.isEmpty()) {
            start(p,name,line);
            return;
        }
        String stage = state.getString("stage");
        if (stage.equals(DONE) || state.getBoolean("blocked")) return;
        if (line.prologue && !validRound(p,line,state)) return;
        Stage s = line.at(stage);
        if (s == null) {
            if (!state.getBoolean("missing")) {
                state.putBoolean("missing",true);
                BeLoongCore.LOGGER.warn("[BeLoong] NPC story {}: unresolved stage {} for {}",name,stage,p.getUUID());
            }
            return;
        }
        if (!state.getBoolean("ready")) {
            prepare(p,line,s,state);
            return;
        }
        NpcEntity npc = actor(p,line.actor);
        if (s.route != null && npc != null && state.hasUUID("guide") && npc.getUUID().equals(state.getUUID("guide"))
                && id(s.route).equals(npc.routeName())) {
            if (state.getInt("waypoint") != npc.routeIndex()) state.putInt("waypoint",npc.routeIndex());
            if (npc.routeFinished()) state.putBoolean("arrived",true);
        }
        if (s.event != null && !state.getBoolean("event") && earned(p,s.event)) state.putBoolean("event",true);
        if (!complete(p,s,state)) {
            if (!CgCompletionHandler.isPlaying(p)) hints(p,name,s,state);
            return;
        }
        if ((line.actor != null && npc == null) || CgCompletionHandler.isPlaying(p)) return;
        if (!NpcActions.run(p,npc,s.finish)) {
            fail(p,state,"Failed stage finish: " + stage);
            return;
        }
        ScriptTalk.silence(p,name);
        int i = line.stages.indexOf(s) + 1;
        String next = i == line.stages.size() ? DONE : line.stages.get(i).id;
        move(p,name,line,next,false);
        if (line.prologue && DONE.equals(next)) PendingStoryRevoke.setCompleted(p,type(line.actor),true);
        if (s.mirror != null) {
            var holder = p.server.getAdvancements().get(id(s.mirror));
            if (holder != null) for (String key : holder.value().criteria().keySet()) p.getAdvancements().award(holder,key);
        }
    }

    private static boolean complete(ServerPlayer p, Stage s, CompoundTag state) {
        if (s.result != null && !state.getBoolean("answered")) return false;
        if (s.event != null && !state.getBoolean("event")) return false;
        if (s.arrival && !state.getBoolean("arrived")) return false;
        if (s.history != null && !earned(p,s.history)) return false;
        if (s.dragon != null && s.dragon != DragonStateProvider.isDragon(p)) return false;
        double[] a = s.area;
        if (a == null) return true;
        var pos = p.blockPosition();
        return pos.getX() >= a[0] && pos.getY() >= a[1] && pos.getZ() >= a[2]
                && pos.getX() <= a[3] && pos.getY() <= a[4] && pos.getZ() <= a[5];
    }

    private static void hints(ServerPlayer p, String name, Stage stage, CompoundTag state) {
        if (stage.hints.isEmpty()) return;
        for (int i = 0; i < stage.hints.size(); i++) {
            Hint h = stage.hints.get(i);
            if (h.arrival && !state.getBoolean("arrived") || state.getInt("waypoint") < h.waypoint) continue;
            String key = "hint" + i;
            if (state.getBoolean(key)) continue;
            String timer = key + "At";
            long now = p.level().getGameTime();
            if (!state.contains(timer)) state.putLong(timer,now);
            if (now-state.getLong(timer) < h.delay || ScriptTalk.busy(p)) return;
            state.putBoolean(key,true);
            ScriptTalk.hint(p,name,h.chatbox,h.text);
            return;
        }
    }
}
