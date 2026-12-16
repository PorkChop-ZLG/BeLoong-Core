package com.zonlong.beloong.npcstory;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import com.zonlong.beloong.Config;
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
    private record Session(UUID actor, String dimension, Role role, String node, int token, long until,
                           List<Choice> visible, Map<String,UUID> visits, List<String> path) {}
    private record VoiceState(String line, long until) {}
    private static final Map<UUID,Session> sessions = new HashMap<>();
    private static final Map<UUID,VoiceState> voices = new HashMap<>();
    private static final Map<UUID,List<Target>> offered = new HashMap<>();
    private static int nextToken;

    private static long now(ServerPlayer p) { return p.level().getGameTime(); }

    static boolean busy(ServerPlayer p) {
        VoiceState v = voices.get(p.getUUID());
        return sessions.containsKey(p.getUUID()) || v != null && v.until > now(p);
    }

    static void hint(ServerPlayer p, String name, String chatbox, String text) {
        voices.put(p.getUUID(),new VoiceState(name,now(p)+120));
        PacketDistributor.sendToPlayer(p,new Voice(chatbox == null ? "" : chatbox,text));
    }

    static void silence(ServerPlayer p, String line) {
        var v = voices.get(p.getUUID());
        if (v != null && (line == null || line.equals(v.line))) {
            voices.remove(p.getUUID());
            PacketDistributor.sendToPlayer(p,new Voice("",""));
        }
    }

    static void close(ServerPlayer p) {
        var s = sessions.remove(p.getUUID());
        if (s != null) dismiss(p,s);
        silence(p,null);
    }

    private static void dismiss(ServerPlayer p, Session session) {
        PacketDistributor.sendToPlayer(p,new NpcDialogueOpenPayload(Optional.empty(),"",List.of(),
                0,session.token,List.of()));
    }

    private static Role role(Entity e) {
        var variants = roles.get(e.getType());
        if (variants != null) for (Role r : variants) {
            if (r.tag == null || e.getTags().contains(r.tag)) return r;
        }
        return null;
    }

    public static boolean handles(Entity e) { return role(e) != null; }

    private static boolean allowed(ServerPlayer p, Entity e, Role role, double margin) {
        if (!Config.NpcDialogue.enabled.get() || p.isSpectator() || !p.isAlive() || !e.isAlive() ||
                e == p || e.level() != p.level() || e.isInvisibleTo(p) || CgCompletionHandler.isPlaying(p)) return false;
        if (e instanceof NpcEntity npc && (!npc.isTalkableBy(p) ||
                npc.owner() != null && StoryProgress.actor(p,role.entity) != npc)) return false;
        double range = role.range + margin;
        return e.getBoundingBox().distanceToSqr(p.getEyePosition()) <= range*range && p.hasLineOfSight(e);
    }

    private static boolean matches(ServerPlayer p, Choice c) {
        if (c.story != null && !StoryProgress.active(p,c.story,c.stage)) return false;
        var w = c.when;
        if (w == null) return true;
        if (w.stalled != null) {
            var line = lines.get(c.story);
            if (line == null) return false;
            var guide = StoryProgress.actor(p,line.actor);
            if (guide == null || guide.needsRouteHelp() != w.stalled) return false;
        }
        boolean ok = (w.advancement == null || StoryProgress.earned(p,w.advancement))
                && (w.completed == null || StoryProgress.DONE.equals(StoryProgress.current(p,w.completed)))
                && (w.dimension == null || p.level().dimension().location().toString().equals(w.dimension))
                && (w.read == null || StoryProgress.read(p,w.read))
                && (w.item == null || p.getInventory().contains(BuiltInRegistries.ITEM.get(id(w.item)).getDefaultInstance()))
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
        if (!r.right.equals("off")) flags |= RIGHT;
        if (r.right.equals("empty_hand")) flags |= EMPTY;
        return new Target(e.getId(),e.getUUID(),r.name == null ? "" : r.name,r.icon,flags,(float)r.range);
    }

    public static boolean open(ServerPlayer p, Entity e, boolean right) {
        Role r = role(e);
        if (r == null || sessions.containsKey(p.getUUID()) || p.containerMenu != p.inventoryMenu) return false;
        if (right ? r.right.equals("off") || r.right.equals("empty_hand") && !p.getMainHandItem().isEmpty() : !r.key)
            return false;
        if (!available(p,e,r)) return false;
        silence(p,null);
        return show(p,e,r,r.root,List.of());
    }

    private static boolean show(ServerPlayer p, Entity e, Role r, String key, List<String> path) {
        Node node = r.nodes.get(key);
        if (!NpcActions.run(p,e,node.enter)) return false;
        List<Choice> visible = node.choices.stream().filter(c -> matches(p,c)).toList();
        List<NpcDialogueOpenPayload.VisibleReply> replies = new ArrayList<>();
        Map<String,UUID> visits = new HashMap<>();
        for (int i=0; i<visible.size(); i++) {
            var c = visible.get(i);
            if (c.story != null) visits.put(c.story,StoryProgress.book(p,c.story).getUUID("visit"));
            replies.add(new NpcDialogueOpenPayload.VisibleReply(c.text,i,c.icon,StoryProgress.read(p,c.read),c.next != null));
        }
        // 正号为兼容旧数据的单轮会话，负号为新剧本的段落。
        if (nextToken == Integer.MIN_VALUE) nextToken = 0;
        int token = --nextToken;
        sessions.put(p.getUUID(),new Session(e.getUUID(),p.level().dimension().location().toString(),r,key,token,
                now(p)+6000,visible,visits,path));
        var pages = node.pages.stream().map(t -> new NpcDialogueEntry.Page(t,Optional.empty())).toList();
        PacketDistributor.sendToPlayer(p,new NpcDialogueOpenPayload(
                Optional.ofNullable(node.speaker == null ? r.name : node.speaker),e.getType().getDescriptionId(),
                pages,e.getId(),token,replies));
        return true;
    }

    private static boolean valid(ServerPlayer p, Entity e, Session s) {
        if (e == null || !s.actor.equals(e.getUUID()) || role(e) != s.role || now(p) > s.until ||
                !s.dimension.equals(p.level().dimension().location().toString()) || !allowed(p,e,s.role,2)) return false;
        for (var entry : s.visits.entrySet()) {
            var book = StoryProgress.book(p,entry.getKey());
            if (!book.hasUUID("visit") || !entry.getValue().equals(book.getUUID("visit"))) return false;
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
        if (!matches(p,c) || !NpcActions.run(p,e,c.actions)) {
            dismiss(p,s);
            return;
        }
        LastDialogueNpc.remember(p,e);
        if (c.result != null) StoryProgress.result(p,c.story,c.stage,c.result);
        if (c.next != null) {
            var path = new ArrayList<>(s.path);
            String next = c.next;
            if (next.equals("$back")) next = path.isEmpty() ? s.role.root : path.removeLast();
            else if (next.equals(s.role.root)) path.clear();
            else if (path.size() < 32) path.add(s.node);
            if (!show(p,e,s.role,next,List.copyOf(path))) dismiss(p,s);
        }
    }

    @SubscribeEvent
    public void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 5 != 0) return;
        UUID player = p.getUUID();
        Session s = sessions.get(player);
        if (s != null && !valid(p,p.serverLevel().getEntity(s.actor),s)) close(p);
        if (CgCompletionHandler.isPlaying(p)) silence(p,null);
        if (!lines.isEmpty()) StoryProgress.tick(p);
        if (roles.isEmpty() && !offered.containsKey(player)) return;
        List<Target> nearby = new ArrayList<>();
        if (Config.NpcDialogue.enabled.get() && p.isAlive() && !p.isSpectator() && !roles.isEmpty()) {
            for (var entity : p.level().getEntities(p,p.getBoundingBox().inflate(radius),e -> roles.containsKey(e.getType()))) {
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
        voices.remove(id);
    }

    @SubscribeEvent
    public void stop(ServerStoppedEvent event) {
        sessions.clear();
        voices.clear();
        offered.clear();
        lines = Map.of();
        roles = Map.of();
    }
}
