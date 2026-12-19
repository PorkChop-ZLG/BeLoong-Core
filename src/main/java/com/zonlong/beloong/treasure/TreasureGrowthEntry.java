package com.zonlong.beloong.treasure;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.math.BigDecimal;
import java.util.Optional;

/** 选择器是规则的一部分。两个同价、同上限的不同标签仍各自计数。 */
public record TreasureGrowthEntry(Optional<ResourceLocation> block, Optional<ResourceLocation> tag,
                                  BigDecimal value, int limit) {
    public static final Codec<TreasureGrowthEntry> CODEC = RecordCodecBuilder.<TreasureGrowthEntry>create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("block").forGetter(TreasureGrowthEntry::block),
            ResourceLocation.CODEC.optionalFieldOf("tag").forGetter(TreasureGrowthEntry::tag),
            TreasureNumbers.PRICE.fieldOf("value").forGetter(TreasureGrowthEntry::value),
            TreasureNumbers.positiveInt(Integer.MAX_VALUE).optionalFieldOf("limit", Integer.MAX_VALUE)
                    .forGetter(TreasureGrowthEntry::limit)
    ).apply(i, TreasureGrowthEntry::new)).validate(entry ->
            entry.block.isPresent() == entry.tag.isPresent()
                    ? DataResult.error(() -> "Expected exactly one of block or tag")
                    : DataResult.success(entry));

    static DataResult<TreasureGrowthEntry> parse(JsonElement input) {
        // JsonOps 会把显式 null 当成缺省字段。只有真正省略 limit 才表示不限量。
        if (input.isJsonObject() && input.getAsJsonObject().has("limit") && input.getAsJsonObject().get("limit").isJsonNull()) {
            return DataResult.error(() -> "Expected a positive integer for limit, got null");
        }
        return CODEC.parse(JsonOps.INSTANCE, input);
    }
}
