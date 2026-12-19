package com.zonlong.beloong.treasure;

import com.zonlong.beloong.network.TreasureSyncPayload.SyncedEntry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 仅供物品提示读取，计价始终使用服务端索引。 */
public final class ClientTreasureCache {
    public static final ClientTreasureCache INSTANCE = new ClientTreasureCache();
    private Map<Block, SyncedEntry> entries = Map.of();

    public void loadFromSync(List<SyncedEntry> list) {
        Map<Block, SyncedEntry> refreshed = new HashMap<>();
        for (var entry : list) {
            BuiltInRegistries.BLOCK.getOptional(entry.blockId()).ifPresent(block -> {
                if (entry.isDragon()) refreshed.put(block, entry);
                else refreshed.putIfAbsent(block, entry);
            });
        }
        entries = Map.copyOf(refreshed);
    }

    @Nullable
    public SyncedEntry get(Block block) {
        return entries.get(block);
    }
}
