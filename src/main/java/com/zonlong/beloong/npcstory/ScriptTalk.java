package com.zonlong.beloong.npcstory;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.dialogue.*;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;

import static com.zonlong.beloong.npcstory.NpcScripts.*;
import static com.zonlong.beloong.npcstory.InteractionPayload.*;

/** 服务端一次只开放一个段落，回答索引只在该次打开中有效。 */
public final class ScriptTalk {
    private record Frame(String node, SequencedMap<String,UUID> bindings) {
        Frame(String node) { this(node,new LinkedHashMap<>()); }
        Frame {
            bindings = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(bindings));
        }
    }
    private record Session(UUID actor, String dimension, Role role, Frame frame, int token, long until,
                           List<Choice> visible, Map<String,UUID> offeredVisits, List<Frame> path) {}
    private static final Map<UUID,Session> sessions = new HashMap<>();
    private static final Map<UUID,List<Target>> offered = new HashMap<>();
    private static final Map<UUID,Long> lastReject = new HashMap<>();
    private static int nextToken;

    private static long now(ServerPlayer p) { return p.level().getGameTime(); }

    static boolean busy(ServerPlayer p) {
        return sessions.containsKey(p.getUUID()) || ScenePlayback.playing(p);
    }

    static void clearTargets(ServerPlayer p) {
        offered.remove(p.getUUID());
        PacketDistributor.sendToPlayer(p,new InteractionPayload(List.of()));
    }

    static void close(ServerPlayer p) {
        var s = sessions.remove(p.getUUID());
        if (s != null) dismiss(p,s);
        ScenePlayback.cancel(p,null);
    }

    private static void dismiss(ServerPlayer p, Session session) {
        PacketDistributor.sendToPlayer(p,new NpcDialogueOpenPayload(Optional.empty(),"",List.of(),
                0,session.token,List.of()));
    }

    private static Role role(Entity e) {
        var variants = roles().get(e.getType());
        if (variants != null) for (Role r : variants) {
            if (r.tag == null || e.getTags().contains(r.tag)) return r;
        }
        return null;
    }

    public static boolean handles(Entity e) { return role(e) != null; }

    private static boolean allowed(ServerPlayer p, Entity e, Role role, double margin) {
        if (!Config.NpcDialogue.enabled.get() || p.isSpectator() || !p.isAlive() || !e.isAlive() ||
                e == p || e.level() != p.level() || e.isInvisibleTo(p) || CgCompletionHandler.isPlaying(p)) return false;
        if (e instanceof NpcEntity npc && (!npc.isTalkableBy(p) || StoryProgress.expired(npc) ||
                npc.owner() != null && StoryProgress.actor(p,role.entity) != npc)) return false;
        double range = role.range + margin;
        return e.getBoundingBox().distanceToSqr(p.getEyePosition()) <= range*range && (p.hasLineOfSight(e) || atCounter(p,role));
    }

    // 幼龙视线可能低于柜台。只对当前主线采购和收购的按键入口放宽，保留朝向与距离。
    private static boolean atCounter(ServerPlayer p, Role role) {
        if (!role.icon.equals("shop")) return false;
        var block = p.blockPosition();
        for (var choice : role.nodes.get(role.root).choices) {
            if (!choice.direct || !matches(p,choice)) continue;
            var area = lines().get(choice.story).at(choice.stage).area;
            if (area != null && block.getX() >= area[0] && block.getX() <= area[3]
                    && block.getY() >= area[1] && block.getY() <= area[4]
                    && block.getZ() >= area[2] && block.getZ() <= area[5]) return true;
        }
        return false;
    }

    private static boolean matches(ServerPlayer p, Choice c) {
        if (c.story != null && (!StoryProgress.active(p,c.story,c.stage) || StoryProgress.awaitingScene(p,c.story))) return false;
        if (c.trial_phase != null && !GolemTrial.offers(p,StoryProgress.book(p,c.story),c.trial_phase)) return false;
        if (c.result != null && StoryProgress.book(p,c.story).getBoolean("answered")) return false;
        var w = c.when;
        if (w == null) return true;
        // 未知引用不能借 negate 变成真。先收集已知条件，最后只对合取结果取反一次。
        if (w.advancement != null && p.server.getAdvancements().get(id(w.advancement)) == null) return false;
        boolean routeMatches = true;
        if (w.stalled != null) {
            var line = lines().get(c.story);
            if (line == null) return false;
            var guide = StoryProgress.actor(p,line.actor);
            if (guide == null || !StoryProgress.book(p,c.story).getUUID("visit").equals(guide.routeVisit())) return false;
            routeMatches = guide.needsRouteHelp() == w.stalled;
        }
        var item = w.item == null ? null : BuiltInRegistries.ITEM.getOptional(id(w.item)).orElse(null);
        if (w.item != null && item == null) return false;
        boolean ok = routeMatches && (w.advancement == null || StoryProgress.earned(p,w.advancement))
                && (w.completed == null || StoryProgress.DONE.equals(StoryProgress.current(p,w.completed)))
                && (w.dimension == null || p.level().dimension().location().toString().equals(w.dimension))
                && (w.read == null || StoryProgress.read(p,w.read))
                && (item == null || p.getInventory().contains(stack -> !stack.isEmpty() && stack.is(item)))
                && (w.dragon == null || DragonStateProvider.isDragon(p));
        if (ok && (w.species != null || w.growth_min != null || w.growth_max != null)) {
            var dragon = DragonStateProvider.getData(p);
            ok = (w.species == null || w.species.equals(dragon.speciesKey().location().toString()))
                    && (w.growth_min == null || dragon.getGrowth() >= w.growth_min)
                    && (w.growth_max == null || dragon.getGrowth() <= w.growth_max);
        }
        return ok != w.negate;
    }

    private static boolean available(ServerPlayer p, Entity e, Role r) {
        return r != null && allowed(p,e,r,0) && (!r.require_topic ||
                r.nodes.get(r.root).choices.stream().anyMatch(c -> matches(p,c)));
    }

    private static Target target(ServerPlayer p, Entity e) {
        Role r = role(e);
        if (r == null || !r.key && r.right.equals("off") || !available(p,e,r)) return null;
        int flags = (r.key ? KEY : 0) | (r.prompt ? PROMPT : 0);
        if (atCounter(p,r)) flags |= COUNTER;
        if (!r.right.equals("off")) flags |= RIGHT;
        if (r.right.equals("empty_hand")) flags |= EMPTY;
        return new Target(e.getId(),e.getUUID(),r.name == null ? "" : r.name,r.icon,flags,(float)r.range);
    }

    // Used both before scanning nearby candidates and when receiving a request.
    private static String blocked(ServerPlayer p) {
        if (busy(p)) return "busy";
        return p.containerMenu == p.inventoryMenu ? null : "container";
    }

    static boolean rejected(ServerPlayer p, boolean right, String reason) {
        if (!BeLoongCore.LOGGER.isDebugEnabled()) return false;
        long now = now(p);
        Long previous = lastReject.get(p.getUUID());
        if (previous == null || now < previous || now-previous >= 20) {
            lastReject.put(p.getUUID(),now);
            var saved = StoryProgress.saved(p);
            String stage = saved == null ? "" : saved.getCompound(PrologueExit.NAME).getString("stage");
            BeLoongCore.LOGGER.debug("[BeLoong] NPC talk: rejected player={} stage={} input={} reason={} menu={} id={}",
                    p.getUUID(),stage,right ? "right" : "key",reason,p.containerMenu.getClass().getSimpleName(),
                    p.containerMenu.containerId);
        }
        return false;
    }

    public static boolean open(ServerPlayer p, Entity e, boolean right) {
        Role r = role(e);
        if (r == null) return rejected(p,right,"role");
        String reason = blocked(p);
        if (reason != null) return rejected(p,right,reason);
        if (right ? r.right.equals("off") || r.right.equals("empty_hand") && !p.getMainHandItem().isEmpty() : !r.key)
            return rejected(p,right,"input");
        if (right && (!p.hasLineOfSight(e) || !p.canInteractWithEntity(e,0) || !p.level().getWorldBorder().isWithinBounds(e.blockPosition())))
            return rejected(p,true,"right_reach");
        if (!available(p,e,r)) return rejected(p,right,
                e.getBoundingBox().distanceToSqr(p.getEyePosition()) > r.range*r.range ? "range" : "unavailable");
        if (NpcDialogueHandler.rejectCasting(p)) return false;
        for (Choice c : r.nodes.get(r.root).choices) {
            if (!c.direct || !matches(p,c)) continue;
            var bindings = new LinkedHashMap<String,UUID>();
            bindings.put(c.story,StoryProgress.book(p,c.story).getUUID("visit"));
            var root = new Frame(r.root,bindings);
            if (!run(p,e,r,root,c.actions,"direct/" + c.stage)) return rejected(p,right,"action");
            if (c.next == null) return true;
            return show(p,e,r,new Frame(c.next,bindings),List.of());
        }
        return show(p,e,r,new Frame(r.root),List.of());
    }

    private static boolean run(ServerPlayer p, Entity e, Role role, Frame frame, List<Action> actions, String part) {
        if (actions.isEmpty()) return true;
        String story = frame.bindings.isEmpty() ? null : frame.bindings.lastEntry().getKey();
        var state = story == null ? StoryProgress.data(p) : StoryProgress.book(p,story);
        String key = role.entity + "/" + role.tag + "/" + frame.node + "/" + part;
        return NpcActions.run(p,e,actions,state,key,story == null ? null : frame.bindings.get(story))
                == NpcActions.Outcome.SUCCESS;
    }

    private static boolean show(ServerPlayer p, Entity e, Role r, Frame frame, List<Frame> path) {
        if (!validBindings(p,frame)) return false;
        Node node = r.nodes.get(frame.node);
        if (!run(p,e,r,frame,node.enter,"enter")) return false;
        List<Choice> visible = node.choices.stream().filter(c -> matches(p,c)).toList();
        if (node.reply_first && visible.isEmpty()) return false;
        List<NpcDialogueOpenPayload.VisibleReply> replies = new ArrayList<>();
        Map<String,UUID> visits = new HashMap<>();
        for (int i=0; i<visible.size(); i++) {
            var c = visible.get(i);
            if (c.story != null) visits.put(c.story,StoryProgress.book(p,c.story).getUUID("visit"));
            replies.add(new NpcDialogueOpenPayload.VisibleReply(c.text,i,c.automatic ? "advance" : c.icon,StoryProgress.read(p,c.read),c.next != null && c.chatbox == null));
        }
        // 正号为兼容旧数据的单轮会话，负号为新剧本的段落。
        if (nextToken == Integer.MIN_VALUE) nextToken = 0;
        int token = --nextToken;
        sessions.put(p.getUUID(),new Session(e.getUUID(),p.level().dimension().location().toString(),r,frame,token,
                now(p)+6000,visible,visits,path));
        // 客户端打开时清空候选。结束后即使内容没变也重新下发一次。
        offered.remove(p.getUUID());
        var pages = node.pages.stream().map(t -> new NpcDialogueEntry.Page(t,Optional.empty())).toList();
        PacketDistributor.sendToPlayer(p,new NpcDialogueOpenPayload(
                Optional.ofNullable(node.speaker == null ? r.name : node.speaker),e.getType().getDescriptionId(),
                pages,e.getId(),token,replies));
        return true;
    }

    private static boolean valid(ServerPlayer p, Entity e, Session s) {
        if (e == null || !s.actor.equals(e.getUUID()) || role(e) != s.role || now(p) > s.until ||
                !s.dimension.equals(p.level().dimension().location().toString()) || !allowed(p,e,s.role,2)) return false;
        return validBindings(p,s.frame);
    }

    private static boolean validBindings(ServerPlayer p, Frame frame) {
        for (var entry : frame.bindings.entrySet()) {
            var book = StoryProgress.book(p,entry.getKey());
            if (!book.hasUUID("visit") || !entry.getValue().equals(book.getUUID("visit"))
                    || !StoryProgress.active(p,entry.getKey(),book.getString("stage"))) return false;
        }
        return true;
    }

    public static void reply(ServerPlayer p, NpcDialogueReplyPayload packet) {
        var s = sessions.get(p.getUUID());
        if (s == null || s.token != packet.openId()) return;
        sessions.remove(p.getUUID());
        int i = packet.replyIndex().orElse(-1);
        Entity e = p.serverLevel().getEntity(packet.entityId());
        if (i < 0) return;
        if (i >= s.visible.size() || !valid(p,e,s)) {
            dismiss(p,s);
            return;
        }
        Choice c = s.visible.get(i);
        // 菜单上未选择的其他剧情过幕，不应中断正在谈的分支。
        var bindings = new LinkedHashMap<>(s.frame.bindings);
        if (c.story != null) {
            var book = StoryProgress.book(p,c.story);
            if (!book.hasUUID("visit") || !book.getUUID("visit").equals(s.offeredVisits.get(c.story))) {
                dismiss(p,s);
                return;
            }
            bindings.remove(c.story);
            bindings.put(c.story,book.getUUID("visit"));
        }
        if (!matches(p,c)) {
            dismiss(p,s);
            return;
        }
        if (c.chatbox != null) {
            Frame frame = new Frame(s.frame.node,bindings);
            var endings = new HashSet<>(c.branches.keySet());
            endings.add("finish");
            ScenePlayback.start(p,c.story,c.chatbox,
                    () -> role(e) == s.role && allowed(p,e,s.role,2) && validBindings(p,frame) && matches(p,c),
                    endings, result -> {
                        if (result.equals("finish")) completeChoice(p,e,s,c,bindings);
                        else follow(p,e,s,c.branches.get(result),bindings);
                    },() -> {});
            return;
        }
        completeChoice(p,e,s,c,bindings);
    }

    private static void completeChoice(ServerPlayer p, Entity e, Session s, Choice c, LinkedHashMap<String,UUID> bindings) {
        int choice = s.role.nodes.get(s.frame.node).choices.indexOf(c);
        if (!run(p,e,s.role,new Frame(s.frame.node,bindings),c.actions,"choice/" + choice)) {
            dismiss(p,s);
            return;
        }
        LastDialogueNpc.remember(p,e);
        if (c.result != null) {
            var book = StoryProgress.book(p,c.story);
            if (!book.hasUUID("visit") || !book.getUUID("visit").equals(s.offeredVisits.get(c.story))) {
                dismiss(p,s);
                return;
            }
            StoryProgress.result(p,c.story,c.stage,c.result);
            bindings.remove(c.story);
        }
        if (c.next != null) follow(p,e,s,c.next,bindings);
    }

    private static void follow(ServerPlayer p, Entity e, Session s, String node, LinkedHashMap<String,UUID> bindings) {
        var path = new ArrayList<>(s.path);
        Frame next;
        if (node.equals("$back")) {
            next = path.isEmpty() ? new Frame(s.role.root) : path.removeLast();
        } else if (node.equals(s.role.root)) {
            path.clear();
            next = new Frame(s.role.root);
        } else {
            if (path.size() < 32) path.add(s.frame);
            next = new Frame(node,bindings);
        }
        if (!show(p,e,s.role,next,List.copyOf(path))) dismiss(p,s);
    }

    @SubscribeEvent
    public void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 5 != 0) return;
        UUID player = p.getUUID();
        Session s = sessions.get(player);
        if (s != null && !valid(p,p.serverLevel().getEntity(s.actor),s)) close(p);
        ScenePlayback.tick(p);
        if (!lines().isEmpty()) StoryProgress.tick(p);
        if (blocked(p) != null) {
            if (offered.containsKey(player)) clearTargets(p);
            return;
        }
        if (roles().isEmpty() && !offered.containsKey(player)) return;
        List<Target> nearby = new ArrayList<>();
        if (Config.NpcDialogue.enabled.get() && p.isAlive() && !p.isSpectator() && !roles().isEmpty()) {
            for (var entity : p.level().getEntities(p,p.getBoundingBox().inflate(radius()),e -> roles().containsKey(e.getType()))) {
                var target = target(p,entity);
                if (target != null) nearby.add(target);
            }
        }
        nearby.sort(Comparator.comparingInt(Target::entity));
        if (!nearby.equals(offered.getOrDefault(player,List.of()))) {
            PacketDistributor.sendToPlayer(p,new InteractionPayload(nearby));
            if (nearby.isEmpty()) offered.remove(player);
            else offered.put(player,nearby);
        }
    }

    @SubscribeEvent
    public void changed(PlayerEvent.PlayerChangedDimensionEvent event) { forget(event.getEntity().getUUID()); }
    @SubscribeEvent
    public void respawn(PlayerEvent.PlayerRespawnEvent event) { forget(event.getEntity().getUUID()); }
    @SubscribeEvent
    public void logout(PlayerEvent.PlayerLoggedOutEvent event) { forget(event.getEntity().getUUID()); }
    private static void forget(UUID id) {
        sessions.remove(id);
        offered.remove(id);
        lastReject.remove(id);
        ScenePlayback.forget(id);
    }

    @SubscribeEvent
    public void stop(ServerStoppedEvent event) {
        sessions.clear();
        ScenePlayback.clear();
        offered.clear();
        lastReject.clear();
        NpcScripts.clear();
    }
}
