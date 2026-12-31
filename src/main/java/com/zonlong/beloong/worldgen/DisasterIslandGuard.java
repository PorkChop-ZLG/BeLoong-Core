package com.zonlong.beloong.worldgen;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jetbrains.annotations.Nullable;

/** 一次放置的保护快照。只从当前阶段可读的区块解引用，绝不发起区块加载。 */
public final class DisasterIslandGuard {
    private static final TagKey<Structure> ISLANDS = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.parse("beloong:protected_disaster_islands"));

    private DisasterIslandGuard() {}

    // 一次铺雪会连续查询同一区块的 256 列。只保留每个工作线程最后一份结果，不持有世界。
    private record WeatherSnapshot(WeakReference<WorldGenRegion> region, long chunk, List<BoundingBox> boxes) {}
    private static final ThreadLocal<WeatherSnapshot> WEATHER = new ThreadLocal<>();

    public static boolean protectsWeather(LevelReader reader, BlockPos pos, boolean snow) {
        if (!(reader instanceof WorldGenRegion || reader instanceof ServerLevel)) return false;
        WorldGenLevel level = (WorldGenLevel) reader;
        if (!DisasterGeneration.inDisaster(level)) return false;
        int x = pos.getX() >> 4, z = pos.getZ() >> 4;
        if (level instanceof WorldGenRegion region) {
            long chunk = ChunkPos.asLong(x, z);
            WeatherSnapshot cached = WEATHER.get();
            if (cached == null || cached.region().get() != region || cached.chunk() != chunk) {
                cached = new WeatherSnapshot(new WeakReference<>(region), chunk, weatherBoxes(region, x, z));
                WEATHER.set(cached);
            }
            return coversSurface(cached.boxes(), pos, snow);
        }
        // 运行时天气只抽查少数列，按当下的引用和标签判定，不跨 tick 持有区块或起点。
        return coversSurface(weatherBoxes(level, x, z), pos, snow);
    }

    static boolean coversSurface(List<BoundingBox> boxes, BlockPos pos, boolean snow) {
        if (boxes.isEmpty()) return false;
        // 雪层可能位于最高方块上方一格，结冰则直接替换水方块。
        BlockPos surface = snow ? pos.below() : pos;
        for (BoundingBox box : boxes) {
            if (box.isInside(surface)) return true;
        }
        return false;
    }

    private static List<BoundingBox> weatherBoxes(WorldGenLevel level, int x, int z) {
        ChunkAccess target = available(level, x, z);
        if (target == null || !target.getPersistedStatus().isOrAfter(ChunkStatus.STRUCTURE_REFERENCES)) {
            return List.of();
        }
        var references = target.getAllReferences();
        if (references.isEmpty()) return List.of();
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<BoundingBox> result = new ArrayList<>();
        for (var entry : references.entrySet()) {
            Structure structure = entry.getKey();
            if (!structures.wrapAsHolder(structure).is(ISLANDS)) continue;
            var refs = entry.getValue().iterator();
            while (refs.hasNext()) {
                long ref = refs.nextLong();
                ChunkAccess owner;
                if (level instanceof ServerLevel server) {
                    // 起点可能只完成 STRUCTURE_STARTS。仅查看已完成的 future，不申请区块票。
                    var holder = server.getChunkSource().chunkMap.getVisibleChunkIfPresent(ref);
                    owner = holder == null ? null : holder.getChunkIfPresent(ChunkStatus.STRUCTURE_STARTS);
                } else {
                    owner = available(level, ChunkPos.getX(ref), ChunkPos.getZ(ref));
                }
                // 不把暂时无法解析的引用扩大成整个区块的全天候禁雪区。
                if (owner == null) continue;
                var start = owner.getStartForStructure(structure);
                if (start != null && start.isValid()) result.add(start.getBoundingBox());
            }
        }
        return List.copyOf(result);
    }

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
