package com.zonlong.beloong.worldgen;

import com.zonlong.beloong.block.DisasterPortalBlock;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

/** RandomState 是 ChunkMap 为当前维度单独创建的，规划阶段没有 WorldGenLevel。 */
public interface DisasterGeneration {
    ResourceLocation ARCH = ResourceLocation.parse("biomeswevegone:lush_arch");
    ResourceLocation ROCK = ResourceLocation.parse("biomeswevegone:lush_rounded_rock");

    void beloong$markDisaster();
    boolean beloong$isDisaster();

    static boolean inDisaster(WorldGenLevel level) {
        return level.getLevel().dimension() == DisasterPortalBlock.DISASTER_LEVEL;
    }

    static Holder<StructureSet> adjust(Holder<StructureSet> holder) {
        if (!holder.is(ARCH)) return holder;
        // 保留已注册的 Structure holder，生成、定位、存档继续使用原结构 ID。
        return Holder.direct(new StructureSet(holder.value().structures(),
                new RandomSpreadStructurePlacement(16, 6, RandomSpreadType.TRIANGULAR, 54546651)));
    }
}
