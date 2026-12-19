package com.zonlong.beloong.treasure;

import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.util.*;

import static com.zonlong.beloong.BeLoongCore.LOGGER;

public final class TreasureRangeLoader extends SimpleJsonResourceReloadListener {
    public static final TreasureRangeLoader INSTANCE = new TreasureRangeLoader();
    // 最多 33³ 个候选位置，防止错误数据把单次遍历扩大到任意范围。
    public static final int MAX_RADIUS = 16;

    record Node(double growth, int radius) {
        static final Codec<Node> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, Double.MAX_VALUE).fieldOf("growth").forGetter(Node::growth),
                TreasureNumbers.positiveInt(MAX_RADIUS).fieldOf("radius").forGetter(Node::radius)
        ).apply(i, Node::new));
    }

    record Curve(Optional<ResourceLocation> species, Optional<ResourceLocation> tag, List<Node> ranges) {
        static final Codec<Curve> CODEC = RecordCodecBuilder.<Curve>create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("species").forGetter(Curve::species),
                ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(Curve::tag),
                Node.CODEC.listOf().fieldOf("ranges").forGetter(Curve::ranges)
        ).apply(i, Curve::new)).validate(curve -> {
            if ((curve.species.isPresent() && curve.tag.isPresent()) || curve.ranges.isEmpty()) {
                return DataResult.error(() -> "Expected non-empty ranges and at most one species or tag");
            }
            double growth = -1;
            int radius = 0;
            for (Node point : curve.ranges) {
                if (!Double.isFinite(point.growth) || point.growth <= growth || point.radius < radius) {
                    return DataResult.error(() -> "Expected increasing growth and non-decreasing radius");
                }
                growth = point.growth;
                radius = point.radius;
            }
            return DataResult.success(curve);
        });

        int radius(double growth) {
            Node from = ranges.getFirst();
            if (growth <= from.growth) return from.radius;
            for (int i = 1; i < ranges.size(); i++) {
                Node to = ranges.get(i);
                if (growth < to.growth) {
                    double ratio = (growth - from.growth) / (to.growth - from.growth);
                    return (int) Math.floor(from.radius + (to.radius - from.radius) * ratio);
                }
                from = to;
            }
            return from.radius;
        }
    }

    private Map<ResourceLocation, Curve> species = Map.of();
    private List<Curve> tags = List.of();
    private Curve fallback;

    private TreasureRangeLoader() {
        super(new Gson(), "beloong/treasure_range");
    }

    @Override
    protected void apply(@NotNull Map<ResourceLocation, JsonElement> files,
                         @NotNull ResourceManager manager, @NotNull ProfilerFiller profiler) {
        Map<ResourceLocation, Curve> direct = new HashMap<>();
        Map<String, Curve> tagged = new TreeMap<>();
        Curve defaultCurve = null;
        for (var file : new TreeMap<>(files).entrySet()) {
            var result = Curve.CODEC.parse(JsonOps.INSTANCE, file.getValue());
            if (result.error().isPresent()) {
                LOGGER.error("[BeLoong] treasure range: {}: {}", file.getKey(), result.error().get().message());
                continue;
            }
            var curve = result.getOrThrow();
            if (file.getKey().toString().equals("beloong:default") && curve.species.isEmpty() && curve.tag.isEmpty()) {
                defaultCurve = curve;
            } else if (curve.species.isPresent() && direct.putIfAbsent(curve.species.get(), curve) == null) {
                continue;
            } else if (curve.tag.isPresent() && tagged.putIfAbsent(curve.tag.get().toString(), curve) == null) {
                continue;
            } else {
                LOGGER.error("[BeLoong] treasure range: duplicate or missing selector in {}", file.getKey());
            }
        }
        if (defaultCurve == null) {
            LOGGER.error("[BeLoong] treasure range: missing valid beloong:default, using radius 3");
        }
        fallback = defaultCurve;
        species = Map.copyOf(direct);
        tags = List.copyOf(tagged.values());
        LOGGER.info("[BeLoong] treasure range: {} species, {} tags", species.size(), tags.size());
    }

    public int radius(Holder<DragonSpecies> holder, double growth) {
        var direct = holder.unwrapKey().map(key -> species.get(key.location())).orElse(null);
        if (direct != null) return direct.radius(growth);
        for (var curve : tags) {
            if (holder.is(TagKey.create(DragonSpecies.REGISTRY, curve.tag.orElseThrow()))) return curve.radius(growth);
        }
        return fallback == null ? 3 : fallback.radius(growth);
    }
}
