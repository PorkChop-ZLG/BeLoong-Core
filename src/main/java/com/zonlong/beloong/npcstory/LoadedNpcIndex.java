package com.zonlong.beloong.npcstory;

import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server-thread index. EntityJoinLevelEvent runs before final cancellation and UUID validation.
 * Never access world state or load a chunk from the join callback. */
public final class LoadedNpcIndex {
    private static final Map<UUID,NpcEntity> LOADED = new HashMap<>();
    private static final List<WeakReference<NpcEntity>> pending = new ArrayList<>();

    @SubscribeEvent
    public void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof NpcEntity npc)
            pending.add(new WeakReference<>(npc));
    }

    @SubscribeEvent
    public void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof NpcEntity npc)) return;
        if (LOADED.get(npc.getUUID()) == npc) LOADED.remove(npc.getUUID());
        pending.removeIf(ref -> ref.get() == null || ref.get() == npc);
    }

    @SubscribeEvent
    public void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        LOADED.values().removeIf(npc -> npc.level() == level);
        pending.removeIf(ref -> {
            var npc = ref.get();
            return npc == null || npc.level() == level;
        });
    }

    @SubscribeEvent
    public void stopped(ServerStoppedEvent event) {
        LOADED.clear();
        pending.clear();
    }

    /** Resolve lazily so a same-tick query immediately after a successful spawn sees the actor.
     * Hidden chunk entities stay weak candidates until visible. A failed join never owns a slot. */
    private static boolean resolve(WeakReference<NpcEntity> ref) {
        var npc = ref.get();
        if (npc == null || npc.isRemoved()) return true;
        if (!(npc.level() instanceof ServerLevel level)) return true;
        var actual = level.getEntity(npc.getUUID());
        if (actual == null) return false;
        if (actual == npc) LOADED.put(npc.getUUID(),npc);
        return true;
    }

    public static List<NpcEntity> loaded() {
        return loadedIn(null);
    }

    public static List<NpcEntity> loadedIn(ServerLevel level) {
        if (!pending.isEmpty()) pending.removeIf(LoadedNpcIndex::resolve);
        List<NpcEntity> result = new ArrayList<>(LOADED.size());
        for (var it = LOADED.values().iterator(); it.hasNext();) {
            var npc = it.next();
            if (npc.isRemoved()) it.remove();
            else if (level == null || npc.level() == level) result.add(npc);
        }
        return result;
    }
}
