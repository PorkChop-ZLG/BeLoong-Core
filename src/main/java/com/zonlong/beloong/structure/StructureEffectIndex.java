package com.zonlong.beloong.structure;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/** A binding lives for one server registry and one successful data snapshot. */
final class StructureEffectIndex {
    private static final Logger LOGGER = LoggerFactory.getLogger(StructureEffectIndex.class);
    private static final Comparator<EffectEntry> STRENGTH = Comparator.comparingInt(EffectEntry::amplifier)
            .thenComparingInt(e -> e.durationTicks() == -1 ? Integer.MAX_VALUE : e.durationTicks());

    final Map<ResourceKey<Structure>, List<EffectEntry>> source;
    final Map<Structure, List<EffectEntry>> structures = new IdentityHashMap<>();
    final Map<ResourceLocation, Set<ResourceKey<MobEffect>>> gates = new HashMap<>();
    private final Set<ResourceKey<MobEffect>> configured = new HashSet<>();
    private final Set<ResourceLocation> unknown = new HashSet<>();
    private final Map<Structure, ResourceLocation> ids = new IdentityHashMap<>();
    private Set<ResourceKey<MobEffect>> watched = Set.of();

    StructureEffectIndex(Registry<Structure> registry, Map<ResourceKey<Structure>, List<EffectEntry>> entries) {
        source = entries;
        entries.forEach((key, effects) -> {
            Structure structure = registry.get(key);
            if (structure == null) {
                LOGGER.warn("[BeLoong] structure_effects: unknown structure '{}', skipping", key.location());
                return;
            }
            structures.put(structure, effects);
            ids.put(structure, key.location());
            for (EffectEntry entry : effects) {
                var effect = entry.effect().getKey();
                configured.add(effect);
                entry.advancement().ifPresent(id -> gates.computeIfAbsent(id, ignored -> new HashSet<>()).add(effect));
            }
        });
    }

    void watch(List<? extends String> values) {
        Set<ResourceKey<MobEffect>> result = new HashSet<>();
        for (String value : values) {
            ResourceLocation loc = ResourceLocation.tryParse(value.trim());
            if (loc == null) {
                LOGGER.warn("[BeLoong] structure_effects: invalid watched effect '{}'", value);
                continue;
            }
            var key = ResourceKey.create(Registries.MOB_EFFECT, loc);
            if (configured.contains(key)) result.add(key);
        }
        watched = Set.copyOf(result);
    }

    boolean watches(ResourceKey<MobEffect> key) {
        return key != null && watched.contains(key);
    }

    static EffectEntry stronger(EffectEntry first, EffectEntry next) {
        return STRENGTH.compare(first, next) >= 0 ? first : next;
    }

    /** Choose a whole entry; never combine one source's strength with another one's lifetime. */
    Map<ResourceKey<MobEffect>, EffectEntry> resolve(ServerPlayer player, Set<Structure> inside) {
        if (inside.isEmpty()) return Map.of();
        Map<ResourceLocation, Boolean> done = new HashMap<>();
        Map<ResourceKey<MobEffect>, EffectEntry> wanted = new LinkedHashMap<>();
        List<Structure> ordered = new ArrayList<>(inside);
        if (ordered.size() > 1) ordered.sort(Comparator.comparing(ids::get));
        for (Structure structure : ordered) {
            for (EffectEntry effect : structures.get(structure)) {
                ResourceLocation gate = effect.advancement().orElse(null);
                if (gate != null && done.computeIfAbsent(gate, id -> isDone(player, id))) continue;
                wanted.merge(effect.effect().getKey(), effect, StructureEffectIndex::stronger);
            }
        }
        return wanted;
    }

    // A remaining provider of equal strength may have taken over without a new addEffect call.
    // Consult the present entries, not the gate recorded at the time of the original application.
    boolean revokes(Set<Structure> inside, Set<ResourceLocation> grants, ResourceKey<MobEffect> key) {
        for (Structure structure : inside) {
            for (EffectEntry entry : structures.get(structure)) {
                if (entry.effect().getKey() == key && entry.advancement().filter(grants::contains).isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isDone(ServerPlayer player, ResourceLocation id) {
        var holder = player.server.getAdvancements().get(id);
        if (holder != null) return player.getAdvancements().getOrStartProgress(holder).isDone();
        if (unknown.add(id)) LOGGER.warn("[BeLoong] structure_effects: unknown gate '{}', treating as incomplete", id);
        return false;
    }
}
