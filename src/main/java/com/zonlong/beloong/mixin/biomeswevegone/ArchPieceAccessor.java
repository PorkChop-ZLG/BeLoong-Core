package com.zonlong.beloong.mixin.biomeswevegone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.potionstudios.biomeswevegone.world.level.levelgen.CheckedBlockPlacement;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchConfig;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchPiece;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ArchPiece.class, remap = false)
public interface ArchPieceAccessor {
    @Invoker(value = "<init>", remap = false)
    static ArchPiece beloong$create(BoundingBox box, BlockPos origin, BlockPos first, BlockPos second,
                                    int height, ArchConfig.ArchGeneratorConfig config, CheckedBlockPlacement placement) {
        throw new AssertionError();
    }
}
