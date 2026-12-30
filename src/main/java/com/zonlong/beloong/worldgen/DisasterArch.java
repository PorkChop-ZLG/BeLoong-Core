package com.zonlong.beloong.worldgen;

import com.zonlong.beloong.mixin.biomeswevegone.ArchPieceAccessor;
import corgitaco.corgilib.math.blendingfunction.BlendingFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.phys.Vec3;
import net.potionstudios.biomeswevegone.util.UnsafeBoundingBox;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchConfig;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchConfig.ArchGeneratorConfig;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchConfig.GenerationConfig;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchStructure;

/** 天灾繁茂拱门。规划和重建共用同一采样器，材质、噪声和分区块存档仍交给 BWG。 */
public final class DisasterArch {
    public interface VersionedPiece {
        void beloong$markBoundedArch();
    }

    private DisasterArch() {}

    private static ArchGeneratorConfig tuned(ArchGeneratorConfig original) {
        var shapes = SimpleWeightedRandomList.<GenerationConfig>builder();
        for (var entry : original.generationConfigs().unwrap()) {
            shapes.add(new GenerationConfig(UniformInt.of(8, 20), entry.data().noiseFreq()), entry.weight().asInt());
        }
        var curves = SimpleWeightedRandomList.<BlendingFunction>builder()
                .add(BlendingFunction.EaseOutCubic.INSTANCE)
                .add(BlendingFunction.EaseInCirc.INSTANCE)
                .add(BlendingFunction.EaseOutQuint.INSTANCE)
                .add(BlendingFunction.EaseOutBounce.INSTANCE).build();
        return new ArchGeneratorConfig(original.xzStepDistance(), original.xyzStepDistance(), shapes.build(), curves);
    }

    public static void plan(GenerationContext context, ArchConfig source, StructurePiecesBuilder pieces) {
        RandomSource random = context.random();
        int x = context.chunkPos().getBlockX(random.nextInt(16));
        int z = context.chunkPos().getBlockZ(random.nextInt(16));
        var origin = floor(context, x, z);
        int height = random.nextIntBetweenInclusive(45, 90);
        int dx = offset(random);
        int dz = offset(random);
        var first = floor(context, x + dx, z + dz).below(10);
        var second = floor(context, x - dx, z - dz).below(10);
        var config = tuned(source.archGeneratorConfig());
        var bounds = new Long2ObjectOpenHashMap<UnsafeBoundingBox>();
        generate(config, context.seed() + origin.asLong(), height, Vec3.atCenterOf(first), Vec3.atCenterOf(origin),
                Vec3.atCenterOf(second), ArchStructure.INFINITE,
                pos -> bounds.computeIfAbsent(ChunkPos.asLong(pos), ignored -> new UnsafeBoundingBox()).encapsulate(pos));
        for (var box : bounds.values()) {
            var piece = ArchPieceAccessor.beloong$create(box.toBoundingBox(), origin, first, second, height,
                    config, source.checkedBlockPlacement());
            ((VersionedPiece) piece).beloong$markBoundedArch();
            pieces.addPiece(piece);
        }
    }

    private static int offset(RandomSource random) {
        return random.nextIntBetweenInclusive(64, 144) / 2 * (random.nextBoolean() ? 1 : -1);
    }

    private static BlockPos floor(GenerationContext context, int x, int z) {
        int y = context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG,
                context.heightAccessor(), context.randomState());
        return new BlockPos(x, y, z);
    }

    public static void generate(ArchGeneratorConfig config, long seed, int height, Vec3 first, Vec3 origin,
                                Vec3 second, BoundingBox area, Consumer<BlockPos> sink) {
        var random = new XoroshiroRandomSource(seed);
        for (Vec3 end : new Vec3[] {first, second}) {
            var curve = config.blendFunction().getRandomValue(random).orElseThrow();
            // 即使只重建其中一个区块，也须按完整顺序取样。BWG 在噪声计算前自行剔除区块外的球体。
            sample(origin, end, height, config.xzStepDistance(), config.xyzStepDistance(), curve,
                    point -> config.generationConfigs().getRandomValue(random).orElseThrow()
                            .generate(seed, point, area, sink));
        }
    }

    static void sample(Vec3 origin, Vec3 end, int height, int horizontalStep, int spatialStep,
                       BlendingFunction curve, Consumer<BlockPos> sink) {
        double distance = end.subtract(origin).horizontalDistance();
        if (!Double.isFinite(distance) || distance <= 0 || horizontalStep <= 0 || spatialStep <= 0) return;
        Vec3 prev = origin.add(0, height, 0);
        sink.accept(BlockPos.containing(prev));
        for (int i = 1; i <= Math.ceil(distance / horizontalStep); i++) {
            double t = Math.min(1.0, i * (double) horizontalStep / distance);
            double blend = curve.apply(1.0 - t);
            if (!Double.isFinite(blend)) return;
            double y = Mth.lerp(Mth.clamp(blend, 0, 1), end.y, origin.y + height);
            Vec3 next = new Vec3(Mth.lerp(t, origin.x, end.x), y, Mth.lerp(t, origin.z, end.z));
            int count = Math.max(1, Mth.ceil(prev.distanceTo(next) / spatialStep));
            for (int j = 1; j <= count; j++) {
                sink.accept(BlockPos.containing(prev.lerp(next, j / (double) count)));
            }
            prev = next;
        }
    }
}
