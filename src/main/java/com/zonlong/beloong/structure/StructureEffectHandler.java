package com.zonlong.beloong.structure;

import com.zonlong.beloong.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * World reads and membership decisions are shared by all entries for a player.
 * Only the tick-end pass may insert a new key in the active effects map.
 */
public final class StructureEffectHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(StructureEffectHandler.class);
    private final Map<UUID, State> players = new HashMap<>();
    private final Map<ResourceKey<Level>, StructureCandidates> dimensions = new HashMap<>();
    private StructureEffectIndex index;
    private volatile boolean configDirty = true;

    private record Owned(MobEffectInstance instance, EffectEntry entry) {
        boolean matches(MobEffectInstance current) {
            return current == instance && current.getAmplifier() == entry.amplifier()
                    && (entry.durationTicks() == -1 ? current.isInfiniteDuration()
                    : !current.isInfiniteDuration() && current.getDuration() <= entry.durationTicks());
        }
    }

    private static final class State {
        final int entityId;
        final ResourceKey<Level> dimension;
        final Map<ResourceKey<MobEffect>, Owned> owned = new HashMap<>();
        final Set<ResourceLocation> grants = new HashSet<>();
        StructureCandidates.Snapshot candidates;
        long chunk;
        BlockPos position;
        AABB bounds;
        Set<Structure> inside = Set.of();
        Map<ResourceKey<MobEffect>, EffectEntry> wanted = Map.of();
        boolean dirty = true;
        boolean reconcile = true;
        int misses;
        MobEffectInstance adding;
        MobEffectInstance removing;
        boolean mixedDuringAdd;

        State(ServerPlayer player) {
            entityId = player.getId();
            dimension = player.level().dimension();
        }

        boolean matches(ServerPlayer player) {
            return entityId == player.getId() && dimension == player.level().dimension();
        }

        void membership(ServerPlayer player, StructureEffectIndex index, boolean newChunk) {
            BlockPos pos = player.blockPosition();
            AABB box = player.getBoundingBox();
            if (position == null || !candidates.hits.isEmpty() && (!pos.equals(position) || !box.equals(bounds))) {
                Set<Structure> current = Set.of();
                for (int i = 0; i < candidates.hits.size(); i++) {
                    var hit = candidates.hits.get(i);
                    if (hit.contains(pos, box) && !current.contains(hit.structure())) {
                        if (current.isEmpty()) current = new HashSet<>();
                        current.add(hit.structure());
                    }
                }
                if (!inside.equals(current)) {
                    inside = current;
                    dirty = true;
                }
                position = pos;
                bounds = box;
            }
            if (dirty) {
                dirty = false;
                wanted = index.resolve(player, inside);
                reconcile = true;
            }
            if (newChunk) reconcile = true;
        }
    }

    public void onConfigReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == Config.SERVER_SPEC) configDirty = true;
    }

    private void bind(MinecraftServer server) {
        var entries = StructureEffectLoader.INSTANCE.getConfigMap();
        if (index == null || index.source != entries) {
            index = new StructureEffectIndex(server.registryAccess().registryOrThrow(Registries.STRUCTURE), entries);
            dimensions.clear();
            for (State state : players.values()) {
                state.candidates = null;
                state.grants.clear();
                state.dirty = true;
            }
            configDirty = true;
        }
        if (configDirty) {
            configDirty = false;
            index.watch(Config.StructureEffects.watchedEffects.get());
            for (State state : players.values()) state.reconcile = true;
        }
    }

    /** An event may run before Post or after a teleport. Never use a stale position in that case. */
    private State resolve(ServerPlayer player, boolean allowLoad) {
        UUID id = player.getUUID();
        State state = players.get(id);
        if (state == null || !state.matches(player)) {
            state = new State(player);
            players.put(id, state);
        }
        ServerLevel level = player.serverLevel();
        ChunkPos chunk = player.chunkPosition();
        boolean moved = state.chunk != chunk.toLong();
        if (moved || state.candidates == null || !state.candidates.valid(level.getGameTime())) {
            var cache = dimensions.computeIfAbsent(level.dimension(), ignored -> new StructureCandidates());
            state.candidates = cache.get(level, chunk, index.structures, allowLoad);
            if (state.candidates == null) {
                state.reconcile = true;
                if (allowLoad && ++state.misses % 200 == 0)
                    LOGGER.warn("[BeLoong] structure_effects: still waiting for {} in {}", chunk, level.dimension().location());
                return null;
            }
            state.misses = 0;
            state.chunk = chunk.toLong();
            state.position = null;
        }
        state.membership(player, index, moved);
        return state;
    }

    @SubscribeEvent
    public void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        bind(server);
        if (index.structures.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            State state = resolve(player, true);
            if (state != null && state.reconcile) apply(player, state);
        }
    }

    /** Complete any pending gate changes before applying a weaker remaining contribution. */
    private void apply(ServerPlayer player, State state) {
        state.reconcile = false;
        if (!state.grants.isEmpty()) {
            Set<ResourceLocation> grants = Set.copyOf(state.grants);
            state.grants.clear();
            // Removal fires other handlers, including advancement callbacks; don't iterate a live map.
            for (Owned own : List.copyOf(state.owned.values())) {
                EffectEntry old = own.entry();
                var key = old.effect().getKey();
                if (state.owned.get(key) != own || !index.revokes(state.inside, grants, key)) continue;
                EffectEntry next = state.wanted.get(key);
                if (next != null && next.amplifier() >= old.amplifier()) continue;
                if (!own.matches(player.getEffect(old.effect()))) {
                    state.owned.remove(key);
                    continue;
                }
                state.removing = own.instance();
                try {
                    if (player.removeEffect(old.effect())) state.owned.remove(key);
                } finally {
                    state.removing = null;
                }
            }
        }
        for (EffectEntry entry : state.wanted.values()) {
            var active = player.getEffect(entry.effect());
            if (active == null || active.getAmplifier() < entry.amplifier()) {
                add(player, state, entry, active);
            }
        }
    }

    private static boolean add(ServerPlayer player, State state, EffectEntry entry, MobEffectInstance before) {
        var key = entry.effect().getKey();
        var old = state.owned.get(key);
        var incoming = new MobEffectInstance(entry.effect(), entry.durationTicks(), entry.amplifier(),
                false, entry.showParticles(), true);
        state.mixedDuringAdd = false;
        state.adding = incoming;
        boolean changed;
        try {
            changed = player.addEffect(incoming);
        } finally {
            state.adding = null;
        }
        var actual = player.getEffect(entry.effect());
        if (!changed || actual == null || actual.getDuration() == 0) return false;
        if (!state.mixedDuringAdd && ((before == null && actual == incoming) ||
                (old != null && state.owned.get(key) == old && before == old.instance() && before == actual))) {
            state.owned.put(key, new Owned(actual, entry));
        }
        return actual == before || actual == incoming;
    }

    /** Vanilla can merge into the same instance. An external addition invalidates exclusive ownership. */
    @SubscribeEvent
    public void onEffectAdded(MobEffectEvent.Added event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        State state = players.get(player.getUUID());
        if (state == null || !state.matches(player) || state.adding == event.getEffectInstance()) return;
        var key = event.getEffectInstance().getEffect().getKey();
        if (state.adding != null && state.adding.getEffect().getKey() == key) state.mixedDuringAdd = true;
        state.owned.remove(key);
    }

    @SubscribeEvent
    public void onEffectRemoved(MobEffectEvent.Remove event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        MobEffectInstance active = event.getEffectInstance();
        // removeEffect(holder) posts even when the player doesn't have this effect.
        if (active == null || player.getEffect(event.getEffect()) != active) return;
        bind(player.server);
        var key = event.getEffect().getKey();
        if (!index.watches(key)) return;
        State state = resolve(player, false);
        if (state == null || state.removing == active) return;
        if (state.wanted.containsKey(key)) event.setCanceled(true);
        else state.owned.remove(key);
    }

    @SubscribeEvent
    public void onEffectExpired(MobEffectEvent.Expired event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var active = event.getEffectInstance();
        if (active == null || player.getEffect(active.getEffect()) != active) return;
        bind(player.server);
        var key = active.getEffect().getKey();
        if (!index.watches(key)) return;
        State state = resolve(player, false);
        if (state == null || state.removing == active || state.adding != null) return;
        EffectEntry entry = state.wanted.get(key);
        if (entry == null) {
            state.owned.remove(key);
            return;
        }
        if (active.getAmplifier() > entry.amplifier()) {
            // A stronger external effect is ending. Let it go before inserting the weaker key at Post.
            state.owned.remove(key);
            state.reconcile = true;
            return;
        }
        if (add(player, state, entry, active) && player.getEffect(entry.effect()) == active
                && (active.isInfiniteDuration() || active.getDuration() > 0)) {
            event.setCanceled(true);
        } else {
            state.owned.remove(key);
        }
    }

    @SubscribeEvent
    public void onAdvancementProgressed(AdvancementEvent.AdvancementProgressEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        bind(player.server);
        ResourceLocation id = event.getAdvancement().id();
        if (!index.gates.containsKey(id)) return;
        State state = players.get(player.getUUID());
        if (state == null || !state.matches(player)) return; // First post already resolves all gates.
        state.dirty = true;
        if (event.getProgressType() == AdvancementEvent.AdvancementProgressEvent.ProgressType.GRANT
                && event.getAdvancementProgress().isDone()) state.grants.add(id);
        else state.grants.remove(id);
    }

    @SubscribeEvent
    public void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var cache = dimensions.get(level.dimension());
            if (cache != null) cache.unload(event.getChunk().getPos().toLong());
        }
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            dimensions.remove(level.dimension());
            players.values().removeIf(state -> state.dimension == level.dimension());
        }
    }

    @SubscribeEvent
    public void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) players.remove(player.getUUID());
    }

    @SubscribeEvent
    public void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) players.remove(player.getUUID());
    }

    @SubscribeEvent
    public void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) players.remove(player.getUUID());
    }

    @SubscribeEvent
    public void onStop(ServerStoppedEvent event) {
        players.clear();
        dimensions.clear();
        index = null;
    }
}
