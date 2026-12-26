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

    static CompoundTag child(CompoundTag parent, String key) {
        if (!parent.contains(key, CompoundTag.TAG_COMPOUND)) parent.put(key, new CompoundTag());
        return parent.getCompound(key);
    }

    static CompoundTag saved(ServerPlayer p) {
        var root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) return null;
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.contains(KEY) ? persisted.getCompound(KEY) : null;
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
                    && npc.getType() == type && p.getUUID().equals(npc.owner())
                    && !expired(npc) ? npc : null;
        }
        NpcEntity found = null;
        for (var npc : LoadedNpcIndex.loadedIn(p.serverLevel())) {
            if (npc.getType() != type || !p.getUUID().equals(npc.owner()) || !npc.isAlive() || expired(npc)) continue;
            if (found != null) return null;
            found = npc;
        }
        return found;
    }

    static boolean expired(NpcEntity npc) {
        return !npc.keptAfterFinish() && npc.hasExpired(npc.level().getGameTime());
    }

    static boolean earned(ServerPlayer p, String name) {
        return NpcDialogueStage.isEarned(p, id(name));
    }

    static boolean inWorld(ServerPlayer p, Line line) {
        return line.dimension == null || line.dimension.equals(p.level().dimension().location().toString());
    }

    static boolean active(ServerPlayer p, String name, String stage) {
        var line = lines().get(name);
        return line != null && Config.NpcStory.enabled.get() && inWorld(p, line)
                && stage.equals(current(p, name)) && book(p,name).getBoolean("ready")
                && !book(p,name).getBoolean("blocked") && !book(p,name).getBoolean("finishing")
                && (line.prologue ? validRound(p,line,book(p,name)) : line.actor == null || actor(p,line.actor) != null);
    }

    // 开场、追踪和回收共用。匹配序章后，即使没有书签也不能回退到旧终点。
    static boolean finished(ServerPlayer player, NpcStory story) {
        String name = prologueFor(story.startAdvancement());
        if (name == null) return NpcDialogueStage.isEarned(player, story.endAdvancement());
        return finishedPrologue(saved(player), name);
    }

    static boolean finishedPrologue(CompoundTag stories, String name) {
        return stories != null && stories.contains(name, CompoundTag.TAG_COMPOUND)
                && DONE.equals(stories.getCompound(name).getString("stage"));
    }

    private static boolean validRound(ServerPlayer p, Line line, CompoundTag state) {
        var type = type(line.actor);
        var round = PendingStoryRevoke.current(p.server, p.getUUID(), type);
        return round != null && state.hasUUID("round") && round.id().equals(state.getUUID("round"))
                && !PendingStoryRevoke.isWaiting(p,type) && earned(p,line.start) && actor(p,line.actor) != null;
    }

    // 同一分身当前幕的路线归属随实体持久化，旧幕结束后自动交还。其他幕不能覆盖或取消。
    static boolean canMove(ServerPlayer p, NpcEntity npc, UUID visit) {
        var owner = npc.routeVisit();
        if (owner == null || owner.equals(visit)) return true;
        for (String name : lines().keySet()) {
            var state = book(p,name);
            if (state.hasUUID("visit") && owner.equals(state.getUUID("visit"))) return false;
        }
        return true;
    }

    static void resetPrologue(ServerPlayer p) {
        lines().forEach((name,line) -> {
            if (line.prologue) data(p).remove(name);
        });
        ScriptTalk.close(p);
    }

    // 本轮刚开场，禁止再根据曾经去过的地点推测幕号。
    static void opening(ServerPlayer p) {
        lines().forEach((name,line) -> {
            if (line.prologue) move(p, name, line, line.stages.getFirst().id, false);
        });
    }

    private static void start(ServerPlayer p, String name, Line line) {
        // 序章只从本轮 CG 提交处开场，不从公开进度推算章节。
        if (line.prologue || line.after != null && !DONE.equals(current(p,line.after))) return;
        if (line.start != null && !earned(p,line.start)) return;
        move(p,name,line,line.stages.getFirst().id,false);
    }

    static void move(ServerPlayer p, String name, Line line, String next, boolean restore) {
        CompoundTag state = new CompoundTag();
        if (!restore && !DONE.equals(next) && !line.stages.getFirst().id.equals(next)
                && book(p,name).getBoolean("naturalTime")) state.putBoolean("naturalTime",true);
        state.putString("stage", next);
        state.putUUID("visit", UUID.randomUUID());
        if (line.actor != null) {
            var round = PendingStoryRevoke.current(p.server, p.getUUID(), type(line.actor));
            if (round != null) state.putUUID("round", round.id());
        }
        if (!restore && !DONE.equals(next) && !line.stages.getFirst().id.equals(next))
            StoryTime.carry(book(p,name), state, line.at(next));
        ScenePlayback.cancel(p,name);
        data(p).put(name,state);
        if (!restore && DONE.equals(next)) StoryTime.completed(p,name,line,state);
        if (restore) state.putBoolean("restore",true);
        if (!DONE.equals(next) && line.at(next) != null) prepare(p,name,line,line.at(next),state);
    }

    private static void prepare(ServerPlayer p, String name, Line line, Stage s, CompoundTag state) {
        if (!inWorld(p,line)) return;
        NpcEntity npc = actor(p,line.actor);
        if (line.actor != null && npc == null) return;
        boolean restore = state.getBoolean("restore");
        var visit = state.getUUID("visit");
        if (s.route != null && !canMove(p,npc,visit)) {
            state.putBoolean("waitingRoute",true);
            return;
        }
        state.remove("waitingRoute");
        if (s.event != null && !state.getBoolean("armed")) {
            if (!arm(p,s)) {
                fail(p,state,"event","Expected a dedicated hidden advancement: " + s.event);
                return;
            }
            state.putBoolean("armed",true);
        }
        if (!restore && !runStage(p,npc,state,"enter",s.enter)) return;
        if (book(p,name) != state) return;
        if (npc != null) {
            if (expired(npc)) return;
            if (s.route != null && !s.route_after_flight) {
                npc.setRoute(id(s.route), visit);
                state.putUUID("guide",npc.getUUID());
            }
            var story = NpcStoryLoader.INSTANCE.get(npc.getType());
            if (story != null && story.lease().renewal() && !restore) {
                long now = p.level().getGameTime();
                npc.setLease(now,story.expiryAt(now));
            }
        }
        state.putBoolean("ready",true);
        state.putLong("started",p.level().getGameTime());
    }

    static boolean arm(ServerPlayer p, Stage s) {
        var holder = p.server.getAdvancements().get(id(s.event));
        if (holder == null || holder.value().display().isPresent()) return false;
        for (String key : holder.value().criteria().keySet()) p.getAdvancements().revoke(holder,key);
        return true;
    }

    private static boolean runStage(ServerPlayer p, NpcEntity npc, CompoundTag state, String slot, List<Action> actions) {
        var result = NpcActions.run(p,npc,actions,state,slot,state.getUUID("visit"));
        if (result == NpcActions.Outcome.WAIT) {
            state.putBoolean("waitingRoute",true);
            return false;
        }
        state.remove("waitingRoute");
        if (result == NpcActions.Outcome.FAILED) {
            fail(p,state,slot,"Failed " + slot + " of " + state.getString("stage"));
            return false;
        }
        return true;
    }

    private static void fail(ServerPlayer p, CompoundTag state, String slot, String error) {
        state.putBoolean("blocked",true);
        state.putString("failure",slot);
        BeLoongCore.LOGGER.error("[BeLoong] NPC story paused for {}: {}",p.getUUID(),error);
    }

    static void result(ServerPlayer p, String name, String stage, String result) {
        if (!active(p,name,stage) || book(p,name).getBoolean("answered")) return;
        var line = lines().get(name);
        var s = line.at(stage);
        if (s == null) return;
        if (s.trial != null) {
            if (result.equals(s.trial.ready_result)) GolemTrial.confirm(p,book(p,name),"ready");
            else if (result.equals(s.result)) GolemTrial.confirm(p,book(p,name),"retry");
            return;
        }
        if (!result.equals(s.result)) return;
        book(p,name).putBoolean("answered",true);
        update(p,name,line);
    }

    static void tick(ServerPlayer p) {
        if (!Config.NpcStory.enabled.get() || !p.isAlive() || p.isSpectator()) return;
        lines().forEach((name,line) -> update(p,name,line));
    }

    private static void update(ServerPlayer p, String name, Line line) {
        CompoundTag state = book(p,name);
        if (!inWorld(p,line)) return;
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
        state.remove("missing");
        if (!state.getBoolean("ready")) {
            prepare(p,name,line,s,state);
            return;
        }
        NpcEntity npc = actor(p,line.actor);
        if (line.actor != null && npc == null) return;
        if (state.getBoolean("finishing")) {
            finish(p,name,line,s,state,npc);
            return;
        }
        if (s.hold) return;
        if (s.trial!=null) {
            if (!GolemTrial.tick(p,npc,state,s.trial)) return;
            state.putBoolean("answered",true);
        }
        if (s.soul_use && !PrologueExit.stored(p,state)) return;
        if (s.narration && !PrologueExit.alarm(p,state)) return;
        if (s.delay > 0 && p.level().getGameTime()-state.getLong("started") < s.delay) return;
        if (s.cutscene != null && !state.getBoolean("cgDone")) {
            if (!StoryCutscene.done(p,s,state)) return;
            state.putBoolean("cgDone",true);
        }
        // Keep the lesson live while its guide is waiting for the player's first takeoff.
        if (s.route_after_flight && !state.hasUUID("guide")) {
            UUID visit = state.getUUID("visit");
            if (npc == null || !(state.getBoolean("tookOff") || StoryTutorial.airborne(p)) || !canMove(p,npc,visit)) return;
            if (!visit.equals(npc.routeVisit()) || !id(s.route).equals(npc.routeName()))
                npc.setRoute(id(s.route),visit);
            state.putUUID("guide",npc.getUUID());
        }
        if (s.waystone != null && !state.getBoolean("event")) WaystoneObjective.precheck(p,s,state);
        if (s.route != null) {
            UUID visit = state.getUUID("visit");
            if (!state.hasUUID("guide") || !npc.getUUID().equals(state.getUUID("guide"))
                    || !visit.equals(npc.routeVisit()) || !id(s.route).equals(npc.routeName())) {
                state.remove("arrived");
                state.remove("waypoint");
                if (!canMove(p,npc,visit)) {
                    state.putBoolean("waitingRoute",true);
                    return;
                }
                fail(p,state,"route","Route assignment changed for " + stage);
                return;
            }
            if (state.getInt("waypoint") != npc.routeIndex()) state.putInt("waypoint",npc.routeIndex());
            if (npc.routeFinished()) state.putBoolean("arrived",true);
            else state.remove("arrived");
        }
        if (s.event != null && !state.getBoolean("event")) {
            var holder = p.server.getAdvancements().get(id(s.event));
            if (holder == null || holder.value().display().isPresent()) {
                fail(p,state,"event","Missing hidden event: " + s.event);
                return;
            }
            if (earned(p,s.event)) {
                if (s.waystone == null) state.putBoolean("event",true);
                else arm(p,s); // 未匹配本幕真实交互的授予（包括编辑）不能通关，重新监听。
            }
        }
        if (!complete(p,s,state)) {
            if (!CgCompletionHandler.isPlaying(p)) hints(p,name,s,state);
            return;
        }
        if (CgCompletionHandler.isPlaying(p)) return;
        // 收尾可能会传送演员、停止路线。失败重试时不能再要求恢复已消费的到达条件。
        state.putBoolean("finishing",true);
        ScenePlayback.cancel(p,name);
        finish(p,name,line,s,state,npc);
    }

    private static void finish(ServerPlayer p, String name, Line line, Stage s, CompoundTag state, NpcEntity npc) {
        if (CgCompletionHandler.isPlaying(p) || !runStage(p,npc,state,"finish",s.finish)) return;
        // 指令可触发撤回、切幕等同步回调，不能用旧状态覆盖新轮次。
        if (book(p,name) != state || npc != null && expired(npc)) return;
        if (s.evacuate) {
            PrologueExit.leave(p,state);
            return;
        }
        int i = line.stages.indexOf(s) + 1;
        String next = i == line.stages.size() ? DONE : line.stages.get(i).id;
        move(p,name,line,next,false);
        if (s.route != null && s.waystone != null && npc != null
                && line.at(next) != null && line.at(next).route == null) {
            npc.transferRoute(state.getUUID("visit"),book(p,name).getUUID("visit"));
        }
        if (line.prologue && DONE.equals(next)) PendingStoryRevoke.setCompleted(p,type(line.actor),true);
        if (s.mirror != null) {
            var holder = p.server.getAdvancements().get(id(s.mirror));
            if (holder != null) for (String key : holder.value().criteria().keySet()) p.getAdvancements().award(holder,key);
        }
    }

    private static boolean complete(ServerPlayer p, Stage s, CompoundTag state) {
        if (s.hold || s.narration && !state.getBoolean("captionRead") || s.cutscene != null && !state.getBoolean("cgDone")) return false;
        if (s.tutorial != null && !state.getBoolean("lessonDone")) return false;
        for (int i=0; i<s.hints.size(); i++)
            if (s.hints.get(i).required && !state.getBoolean("hint"+i)) return false;
        if (s.result != null && !state.getBoolean("answered")) return false;
        if (s.event != null && !state.getBoolean("event")) return false;
        if (s.arrival && !state.getBoolean("arrived")) return false;
        if (s.history != null && !earned(p,s.history)) return false;
        if (s.dragon != null && s.dragon != DragonStateProvider.isDragon(p)) return false;
        return inArea(p,s);
    }

    static boolean inArea(ServerPlayer p, Stage s) {
        double[] a = s.area;
        if (a == null) return true;
        var pos = p.blockPosition();
        return pos.getX() >= a[0] && pos.getY() >= a[1] && pos.getZ() >= a[2]
                && pos.getX() <= a[3] && pos.getY() <= a[4] && pos.getZ() <= a[5];
    }

    // 保持原有 hint0 / hint1 的幕内完成标记，已确认过的旧引导不重播。
    static boolean awaitingScene(ServerPlayer p, String name) {
        if (name == null) return false;
        var line = lines().get(name);
        var state = book(p,name);
        var stage = line == null ? null : line.at(state.getString("stage"));
        if (stage == null) return false;
        if (stage.tutorial != null && stage.result != null && !state.getBoolean("lessonDone")) return true;
        for (int i=0; i<stage.hints.size(); i++)
            if (stage.hints.get(i).required && !state.getBoolean("hint"+i)) return true;
        return false;
    }

    private static void hints(ServerPlayer p, String name, Stage stage, CompoundTag state) {
        if (stage.hints.isEmpty() || ScriptTalk.busy(p) || p.containerMenu != p.inventoryMenu) return;
        var lesson = com.zonlong.beloong.tutorial.TutorialDefinition.get(stage.tutorial);
        if (lesson != null && (state.getInt("elapsed") < lesson.timeout()
                || "growth".equals(lesson.goal().type()) && StoryTutorial.grown(p,lesson))) return;
        for (int i = 0; i < stage.hints.size(); i++) {
            Hint h = stage.hints.get(i);
            String key = "hint" + i;
            if (state.getBoolean(key)) continue;
            // 按顺序解锁，前一段读完才允许为下一段计时。
            if (h.arrival && !state.getBoolean("arrived") || state.getInt("waypoint") < h.waypoint) return;
            int[] pos = stage.waystone;
            if (h.radius > 0 && p.distanceToSqr(pos[0]+.5,pos[1]+.5,pos[2]+.5) > h.radius*h.radius) continue;
            String timer = key + "At";
            long now = p.level().getGameTime();
            if (!state.contains(timer)) state.putLong(timer,now);
            if (now-state.getLong(timer) < h.delay) return;
            UUID visit = state.getUUID("visit");
            var line = lines().get(name);
            if (!h.enter.isEmpty() && !runStage(p,actor(p,line.actor),state,key,h.enter)) return;
            ScenePlayback.start(p,name,h.chatbox,
                    () -> lines().get(name) == line && active(p,name,stage.id) && book(p,name) == state
                            && visit.equals(state.getUUID("visit")) && !complete(p,stage,state)
                            && (!h.arrival || state.getBoolean("arrived")) && state.getInt("waypoint") >= h.waypoint,
                    Set.copyOf(h.endings), result -> {
                        if (h.radius > 0) for (int j=0;j<stage.hints.indexOf(h);j++)
                            if (!stage.hints.get(j).required) state.putBoolean("hint"+j,true);
                        state.putBoolean(key,true);
                        state.putString(key+"Result",result);
                    },
                    () -> fail(p,state,"scene","Cannot play " + h.chatbox), h.time_cues, page -> {
                        for (var trigger : h.page_actions)
                            if (trigger.group.equals(page.group()) && trigger.index == page.index())
                                runStage(p,actor(p,line.actor),state,key+"/"+page.group()+"/"+page.index(),trigger.actions);
                    });
            return;
        }
    }
}
