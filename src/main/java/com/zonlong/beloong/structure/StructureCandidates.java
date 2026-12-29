package com.zonlong.beloong.structure;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;

import java.util.*;

/** Server-thread cache for one dimension and one set of datapack/registry bindings. */
final class StructureCandidates {
    static final int RECHECK_TICKS = 100;
    private static final int MAX_CHUNKS = 512;
    private static final int MAX_ORIGINS = 2048;
    private final Long2ObjectLinkedOpenHashMap<Snapshot> chunks = new Long2ObjectLinkedOpenHashMap<>();
    private final Long2ObjectLinkedOpenHashMap<Origin> origins = new Long2ObjectLinkedOpenHashMap<>();

    // A cold read can resolve several configured structures sharing this start chunk.
    // No ChunkAccess, StructureStart, level or player survives the call.
    private static final class Origin {
        final Map<Structure, AABB> boxes = new IdentityHashMap<>();
        long expires;
        boolean unloaded;

        Origin(ChunkAccess chunk, Map<Structure, List<EffectEntry>> configured, long expires) {
            this.expires = expires;
            chunk.getAllStarts().forEach((structure, start) -> {
                if (configured.containsKey(structure) && start.isValid()) {
                    BoundingBox b = start.getBoundingBox();
                    boxes.put(structure, new AABB(b.minX(), b.minY(), b.minZ(),
                            b.maxX() + 1.0, b.maxY() + 1.0, b.maxZ() + 1.0));
                }
            });
        }
    }

    record Hit(Structure structure, AABB box) {
        boolean contains(BlockPos pos, AABB player) {
            return box.contains(pos.getX(), pos.getY(), pos.getZ()) && box.intersects(player);
        }
    }

    static final class Snapshot {
        private final long expires;
        private final List<Origin> dependencies;
        private boolean unloaded;
        final List<Hit> hits;

        Snapshot(long expires, List<Origin> dependencies, List<Hit> hits) {
            this.expires = expires;
            this.dependencies = List.copyOf(dependencies);
            this.hits = List.copyOf(hits);
        }

        boolean valid(long now) {
            if (unloaded || now >= expires) return false;
            for (int i = 0; i < dependencies.size(); i++) {
                Origin origin = dependencies.get(i);
                if (origin.unloaded || now >= origin.expires) return false;
            }
            return true;
        }
    }

    void unload(long pos) {
        Snapshot chunk = chunks.remove(pos);
        if (chunk != null) chunk.unloaded = true;
        Origin origin = origins.remove(pos);
        if (origin != null) origin.unloaded = true;
    }

    /** Null means not ready. Never turn a missing chunk into a cached negative result. */
    Snapshot get(ServerLevel level, ChunkPos pos, Map<Structure, List<EffectEntry>> configured, boolean allowLoad) {
        long now = level.getGameTime();
        long key = pos.toLong();
        Snapshot cached = chunks.getAndMoveToFirst(key);
        if (cached != null && cached.valid(now)) return cached;
        ChunkAccess chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null || !chunk.getPersistedStatus().isOrAfter(ChunkStatus.STRUCTURE_REFERENCES)) return null;

        List<Hit> hits = new ArrayList<>();
        List<Origin> dependencies = new ArrayList<>();
        long expires = nextCheck(now, key);
        for (var entry : chunk.getAllReferences().entrySet()) {
            Structure structure = entry.getKey();
            if (!configured.containsKey(structure)) continue;
            var refs = entry.getValue().iterator();
            while (refs.hasNext()) {
                long id = refs.nextLong();
                Origin origin = origins.getAndMoveToFirst(id);
                if (origin == null || now >= origin.expires) {
                    int x = ChunkPos.getX(id), z = ChunkPos.getZ(id);
                    ChunkAccess source = id == key ? chunk : level.getChunkSource().getChunkNow(x, z);
                    if (source == null && origin != null) {
                        // Recheck loaded data, but do not reopen a remote chunk just because a timer fired.
                        // An unload notification explicitly evicts the origin below the snapshot.
                        origin.expires = nextCheck(now, id);
                    } else {
                        if (source == null) {
                            if (!allowLoad) return null;
                            source = level.getChunk(x, z, ChunkStatus.STRUCTURE_STARTS);
                        }
                        if (source == null || !source.getPersistedStatus().isOrAfter(ChunkStatus.STRUCTURE_STARTS))
                            return null;
                        if (origin != null) origin.unloaded = true;
                        origin = new Origin(source, configured, nextCheck(now, id));
                        origins.putAndMoveToFirst(id, origin);
                        if (origins.size() > MAX_ORIGINS) origins.removeLast().unloaded = true;
                    }
                }
                dependencies.add(origin);
                AABB box = origin.boxes.get(structure);
                if (box != null) hits.add(new Hit(structure, box));
            }
        }
        Snapshot result = new Snapshot(expires, dependencies, hits);
        chunks.putAndMoveToFirst(key, result);
        if (chunks.size() > MAX_CHUNKS) chunks.removeLast().unloaded = true;
        return result;
    }

    static long nextCheck(long now, long key) {
        return now + RECHECK_TICKS - Math.floorMod(now - Long.hashCode(key), RECHECK_TICKS);
    }
}
