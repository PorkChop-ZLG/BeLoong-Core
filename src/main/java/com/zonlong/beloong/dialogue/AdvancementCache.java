package com.zonlong.beloong.dialogue;

import net.minecraft.resources.ResourceLocation;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Server thread only. Evict the least recently used player bucket without a global TTL sweep. */
final class AdvancementCache<T> {
    private record Entry<T>(T value, long tick) {}
    private final LinkedHashMap<UUID,Map<ResourceLocation,Entry<T>>> players = new LinkedHashMap<>(16,.75f,true);
    private final int limit, ttl;
    private int count;

    AdvancementCache(int limit, int ttl) {
        this.limit = limit;
        this.ttl = ttl;
    }

    T get(UUID player, ResourceLocation id, long now) {
        var bucket = players.get(player);
        if (bucket == null) return null;
        var entry = bucket.get(id);
        if (entry == null) return null;
        long age = now - entry.tick;
        if (age >= 0 && age < ttl) return entry.value;
        bucket.remove(id);
        count--;
        if (bucket.isEmpty()) players.remove(player);
        return null;
    }

    void put(UUID player, ResourceLocation id, T value, long now) {
        var bucket = players.computeIfAbsent(player, key -> new HashMap<>());
        if (bucket.put(id,new Entry<>(value,now)) == null) count++;
        if (count > limit) count -= players.pollFirstEntry().getValue().size();
    }

    void invalidate(UUID player) {
        var removed = players.remove(player);
        if (removed != null) count -= removed.size();
    }

    void clear() {
        players.clear();
        count = 0;
    }
}
