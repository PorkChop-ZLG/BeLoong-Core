package com.zonlong.beloong.treasure;

import by.dragonsurvivalteam.dragonsurvival.common.blocks.TreasureBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.math.BigDecimal;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;

public final class TreasureValueCalculator {
    private TreasureValueCalculator() {}

    public static BigDecimal calculateWeightedValue(ServerLevel level, BlockPos center, int radius) {
        var rules = TreasureGrowthLoader.INSTANCE;
        var dragon = rules.getDragonEntries();
        var other = rules.getOtherEntries();
        // 每条规则在展开时只创建一次。两类规则单独累计，同一标签跨分段合并。
        Map<TreasureGrowthEntry, Integer> layers = new IdentityHashMap<>();
        Map<TreasureGrowthEntry, Integer> blocks = new IdentityHashMap<>();
        Predicate<BlockState> candidate = s -> dragon.containsKey(s.getBlock()) || other.containsKey(s.getBlock());
        int minX = center.getX() - radius, maxX = center.getX() + radius;
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - radius);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + radius);
        int minZ = center.getZ() - radius, maxZ = center.getZ() + radius;
        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
                    LevelChunkSection section = chunk.getSection(level.getSectionIndexFromSectionY(sy));
                    if (section.hasOnlyAir() || !section.maybeHas(candidate)) continue;
                    int x0 = Math.max(0, minX - (cx << 4)), x1 = Math.min(15, maxX - (cx << 4));
                    int z0 = Math.max(0, minZ - (cz << 4)), z1 = Math.min(15, maxZ - (cz << 4));
                    int y0 = Math.max(0, minY - (sy << 4)), y1 = Math.min(15, maxY - (sy << 4));
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                BlockState state = section.getBlockState(x, y, z);
                                Block block = state.getBlock();
                                if (block instanceof TreasureBlock) {
                                    var pile = dragon.get(block);
                                    if (pile != null) layers.merge(pile, state.getValue(TreasureBlock.LAYERS), Integer::sum);
                                }
                                var rule = other.get(block);
                                if (rule != null) blocks.merge(rule, 1, Integer::sum);
                            }
                        }
                    }
                }
            }
        }
        return contribution(layers).add(contribution(blocks));
    }

    private static BigDecimal contribution(Map<TreasureGrowthEntry, Integer> counts) {
        BigDecimal total = BigDecimal.ZERO;
        for (var entry : counts.entrySet()) {
            var rule = entry.getKey();
            int count = Math.min(entry.getValue(), rule.limit());
            total = total.add(rule.value().multiply(BigDecimal.valueOf(count)));
        }
        return total;
    }
}
