package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.compat.chatbox.SceneScript;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.*;
import java.util.function.*;

import static com.zonlong.beloong.npcstory.InteractionPayload.*;

/** 每个在线玩家至多一段演出。外部只提供有效期、结局白名单与回调，不依赖演员实体。 */
public final class ScenePlayback {
    private ScenePlayback() {}
    private static final Map<UUID,Session> active = new HashMap<>();
    private static int nextToken;

    private static final class Session {
        final int token = ++nextToken;
        final SceneScript script;
        final String owner;
        final BooleanSupplier valid;
        final Set<String> endings;
        final Consumer<String> finish;
        final Runnable failure;
        List<StoryTimePayload.Cue> cues = List.of();
        SceneScript.Page page = SceneScript.START;
        int sequence;
        Consumer<SceneScript.Page> onPage;

        Session(SceneScript script, String owner, BooleanSupplier valid, Set<String> endings,
                Consumer<String> finish, Runnable failure) {
            this.script = script;
            this.owner = owner;
            this.valid = valid;
            this.endings = Set.copyOf(endings);
            this.finish = finish;
            this.failure = failure;
        }

        boolean current(ServerPlayer p) {
            return p.isAlive() && !p.isSpectator() && !CgCompletionHandler.isPlaying(p)
                    && script.current() && valid.getAsBoolean();
        }
    }

    static boolean playing(ServerPlayer p) { return active.containsKey(p.getUUID()); }

    static String owner(ServerPlayer p) {
        var s = active.get(p.getUUID());
        return s == null ? null : s.owner;
    }

    static int token(ServerPlayer p) {
        var s = active.get(p.getUUID());
        return s == null ? 0 : s.token;
    }

    static List<StoryTimePayload.Cue> cues(ServerPlayer p) {
        var s = active.get(p.getUUID());
        return s == null ? List.of() : s.cues;
    }

    public static boolean start(ServerPlayer p, String owner, String dialogue, BooleanSupplier valid,
                                Set<String> endings, Consumer<String> finish, Runnable failure) {
        return start(p, owner, dialogue, valid, endings, finish, failure, List.of(),null);
    }

    static boolean start(ServerPlayer p, String owner, String dialogue, BooleanSupplier valid,
                         Set<String> endings, Consumer<String> finish, Runnable failure, List<StoryTimeData.PageCue> cues, Consumer<SceneScript.Page> onPage) {
        if (ScriptTalk.busy(p)) return false;
        SceneScript script;
        try {
            script = SceneScript.server(ResourceLocation.parse(dialogue),endings);
        } catch (RuntimeException ex) {
            BeLoongCore.LOGGER.error("[BeLoong] Cannot open scene {}",dialogue,ex);
            p.displayClientMessage(Component.translatable("beloong.npc.guide_unavailable"),false);
            failure.run();
            return false;
        }
        var s = new Session(script,owner,valid,endings,finish,failure);
        s.onPage = onPage;
        s.cues = cues.stream().map(c -> new StoryTimePayload.Cue(c.group,c.index,StoryTime.target(c.time))).toList();
        active.put(p.getUUID(),s);
        ScriptTalk.clearTargets(p);
        StoryTime.sync(p);
        PacketDistributor.sendToPlayer(p,new Scene(dialogue,s.token));
        return true;
    }

    static void step(ServerPlayer p, SceneStep packet) {
        var s = active.get(p.getUUID());
        if (s == null || packet.token() != s.token) return;
        if (!s.current(p) || packet.choice() == SceneScript.INTERRUPTED) {
            cancel(p,null);
            return;
        }
        if (packet.sequence() < s.sequence) return;
        if (packet.sequence() != s.sequence || packet.choice() == SceneScript.FAILED) {
            fail(p,s);
            return;
        }
        String result = s.script.ending(s.page);
        if (result == null) {
            try {
                var next = s.script.advance(s.page,packet.choice());
                if (next == SceneScript.FINISH) {
                    if (s.endings.contains("finish")) finish(p,s,"finish");
                    else fail(p,s);
                } else {
                    s.page = next;
                    s.sequence++;
                    if (s.onPage != null) s.onPage.accept(next);
                }
            } catch (IllegalArgumentException ex) {
                fail(p,s);
            }
            return;
        }
        if (packet.choice() != SceneScript.NEXT || !s.endings.contains(result)) {
            fail(p,s);
            return;
        }
        finish(p,s,result);
    }

    private static void finish(ServerPlayer p, Session s, String result) {
        if (!active.remove(p.getUUID(),s)) return;
        try {
            s.finish.accept(result);
            // 同一幕下一段如果已就绪，直接替换令牌。不要先下发关闭包造成客户端解锁一帧。
            if (!s.owner.isEmpty()) StoryProgress.tick(p);
        } finally {
            if (!playing(p)) PacketDistributor.sendToPlayer(p,new Scene("",s.token));
        }
    }

    private static void fail(ServerPlayer p, Session s) {
        cancel(p,null);
        BeLoongCore.LOGGER.warn("[BeLoong] Scene {} interrupted at {} for {}",s.script.id(),s.page,p.getUUID());
        p.displayClientMessage(Component.translatable("beloong.npc.guide_unavailable"),false);
        s.failure.run();
    }

    static void tick(ServerPlayer p) {
        var s = active.get(p.getUUID());
        if (s != null && !s.current(p)) cancel(p,null);
    }

    static void cancel(ServerPlayer p, String owner) {
        var s = active.get(p.getUUID());
        if (s == null || owner != null && !owner.equals(s.owner)) return;
        active.remove(p.getUUID());
        PacketDistributor.sendToPlayer(p,new Scene("",s.token));
    }

    static void forget(UUID id) { active.remove(id); }
    static void clear() { active.clear(); }
}
