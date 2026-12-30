package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.zonlong.beloong.block.DisasterPortalBlock;
import com.zonlong.beloong.worldgen.DisasterGeneration;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChunkMap.class, remap = false)
public abstract class DisasterChunkMapMixin {
    // 在首次 ensureStructuresGenerated 之前只替换这一维度的列表，避免定位仍使用旧间距。
    @ModifyExpressionValue(method = "<init>", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;createState(Lnet/minecraft/core/HolderLookup;Lnet/minecraft/world/level/levelgen/RandomState;J)Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;"))
    private ChunkGeneratorStructureState beloong$disasterPlacement(ChunkGeneratorStructureState state, ServerLevel level) {
        if (level.dimension() == DisasterPortalBlock.DISASTER_LEVEL) {
            ((DisasterGeneration) (Object) state.randomState()).beloong$markDisaster();
            ((DisasterStructureStateAccessor) state).beloong$setStructureSets(
                    state.possibleStructureSets().stream().map(DisasterGeneration::adjust).toList());
        }
        return state;
    }
}
