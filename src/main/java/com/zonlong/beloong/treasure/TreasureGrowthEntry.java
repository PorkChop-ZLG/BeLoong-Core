package com.zonlong.beloong.treasure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;

/** 选择器是规则的一部分。两个同价、同上限的不同标签仍各自计数。 */
public record TreasureGrowthEntry(Optional<ResourceLocation> block, Optional<ResourceLocation> tag,
                                  double value, int limit) {
    public static final Codec<TreasureGrowthEntry> CODEC = RecordCodecBuilder.<TreasureGrowthEntry>create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("block").forGetter(TreasureGrowthEntry::block),
            ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(TreasureGrowthEntry::tag),
            Codec.doubleRange(0, Double.MAX_VALUE).fieldOf("value").forGetter(TreasureGrowthEntry::value),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("limit", Integer.MAX_VALUE)
                    .forGetter(TreasureGrowthEntry::limit)
    ).apply(i, TreasureGrowthEntry::new)).validate(entry ->
            entry.block.isPresent() == entry.tag.isPresent() || !Double.isFinite(entry.value)
                    ? DataResult.error(() -> "Expected exactly one of block or tag and a finite value")
                    : DataResult.success(entry));
}
