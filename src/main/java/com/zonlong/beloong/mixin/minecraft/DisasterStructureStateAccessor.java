package com.zonlong.beloong.mixin.minecraft;

import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ChunkGeneratorStructureState.class, remap = false)
public interface DisasterStructureStateAccessor {
    @Mutable
    @Accessor(value = "possibleStructureSets", remap = false)
    void beloong$setStructureSets(List<Holder<StructureSet>> sets);
}
