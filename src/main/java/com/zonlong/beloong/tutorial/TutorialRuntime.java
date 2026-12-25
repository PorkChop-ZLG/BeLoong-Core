package com.zonlong.beloong.tutorial;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** Server-thread foreground slot. Callers retain their own checkpoint and completion receipts. */
public final class TutorialRuntime {
    private static final Map<UUID, Session> sessions = new HashMap<>();

    public record Session(UUID visit, String lesson, String dimension, CompoundTag state, CompoundTag receipts) {
        public boolean done() { return state.getBoolean("lessonDone"); }
        public boolean hidden() { return state.getBoolean("hideGuide"); }
        public void hide(boolean hide) { state.putBoolean("hideGuide",hide); }
        public void reset() {
            state.remove("lessonDone");
            state.remove("castSeen");
            state.remove("castIdle");
            state.remove("elapsed");
            state.remove("landTicks");
            state.remove("hideGuide");
        }
    }

    /** Reusing a visit is idempotent. Never replace another owner's active lesson. */
    public static Session start(ServerPlayer p, UUID visit, String lesson, CompoundTag state, CompoundTag receipts) {
        if (TutorialDefinition.get(lesson) == null) throw new IllegalArgumentException("Unknown tutorial " + lesson);
        Session active = get(p);
        if (active != null) return active.visit.equals(visit) && active.lesson.equals(lesson) ? active : null;
        var session = new Session(visit,lesson,p.level().dimension().location().toString(),state,receipts);
        sessions.put(p.getUUID(),session);
        return session;
    }

    public static Session get(ServerPlayer p) {
        var active = sessions.get(p.getUUID());
        if (active != null && (!p.isAlive() || p.isSpectator()
                || !active.dimension.equals(p.level().dimension().location().toString())
                || TutorialDefinition.get(active.lesson) == null)) {
            sessions.remove(p.getUUID());
            return null;
        }
        return active;
    }

    public static void cancel(ServerPlayer p,UUID visit) {
        sessions.computeIfPresent(p.getUUID(),(id, session) -> session.visit.equals(visit) ? null : session);
    }

    public static void disconnect(ServerPlayer p) { sessions.remove(p.getUUID()); }
    private TutorialRuntime() {}
}
