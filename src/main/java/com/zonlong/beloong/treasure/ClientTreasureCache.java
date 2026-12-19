package com.zonlong.beloong.treasure;

import com.zonlong.beloong.network.TreasureSyncPayload.SyncedEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 仅供物品提示读取，计价始终使用服务端索引。 */
public final class ClientTreasureCache {
    public static final ClientTreasureCache INSTANCE = new ClientTreasureCache();
    private Map<Block, List<SyncedEntry>> entries = Map.of();

    public void loadFromSync(List<SyncedEntry> list) {
        Map<Block, List<SyncedEntry>> refreshed = new HashMap<>();
        for (var entry : list) {
            BuiltInRegistries.BLOCK.getOptional(entry.blockId()).ifPresent(block ->
                    refreshed.computeIfAbsent(block, key -> new ArrayList<>(2)).add(entry));
        }
        refreshed.replaceAll((block, rules) -> List.copyOf(rules));
        entries = Map.copyOf(refreshed);
    }

    public List<SyncedEntry> get(Block block) {
        return entries.getOrDefault(block, List.of());
    }
}
