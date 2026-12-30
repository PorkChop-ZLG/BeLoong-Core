package com.zonlong.beloong.worldgen;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jetbrains.annotations.Nullable;

/** 一次放置的保护快照。只从当前阶段可读的区块解引用，绝不发起区块加载。 */
public final class DisasterIslandGuard {
    private static final TagKey<Structure> ISLANDS = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.parse("beloong:protected_disaster_islands"));

    private DisasterIslandGuard() {}

    @Nullable
    private static ChunkAccess available(WorldGenLevel level, int x, int z) {
        if (level instanceof WorldGenRegion region) {
            return region.hasChunk(x, z) ? region.getChunk(x, z) : null;
        }
        return level.getLevel().getChunkSource().getChunkNow(x, z);
    }

    /** 旧存档的三种 BWG 拱门共用同一 piece 类型。通过所属起点辨认繁茂拱门。 */
    public static boolean legacyLushArch(WorldGenLevel level, BlockPos origin, StructurePiece piece) {
        ChunkAccess owner = available(level, origin.getX() >> 4, origin.getZ() >> 4);
        if (owner == null) return false;
        Structure arch = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(DisasterGeneration.ARCH);
        if (arch == null) return false;
        var start = owner.getStartForStructure(arch);
        return start != null && start.isValid() && start.getPieces().contains(piece);
    }

    /** 若引用超出可读范围，则将该次尝试的待写区域视为受保护。 */
    public static List<BoundingBox> conflicts(WorldGenLevel level, BoundingBox area) {
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<BoundingBox> result = new ArrayList<>();
        for (int x = area.minX() >> 4; x <= area.maxX() >> 4; x++) {
            for (int z = area.minZ() >> 4; z <= area.maxZ() >> 4; z++) {
                ChunkAccess target = available(level, x, z);
                if (target == null) return List.of(area);
                for (var entry : target.getAllReferences().entrySet()) {
                    Structure structure = entry.getKey();
                    if (!structures.wrapAsHolder(structure).is(ISLANDS)) continue;
                    var references = entry.getValue().iterator();
                    while (references.hasNext()) {
                        long ref = references.nextLong();
                        ChunkAccess owner = available(level, ChunkPos.getX(ref), ChunkPos.getZ(ref));
                        if (owner == null) return List.of(area);
                        var start = owner.getStartForStructure(structure);
                        if (start == null || !start.isValid()) continue;
                        BoundingBox box = start.getBoundingBox();
                        if (box.intersects(area) && !result.contains(box)) result.add(box);
                    }
                }
            }
        }
        return List.copyOf(result);
    }
}
