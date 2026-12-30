package com.zonlong.beloong.mixin.biomeswevegone;

import com.zonlong.beloong.worldgen.DisasterArch;
import com.zonlong.beloong.worldgen.DisasterGeneration;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchConfig;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchStructure;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ArchStructure.class, remap = false)
public abstract class ArchStructureMixin extends Structure {
    @Shadow(remap = false) @Final private ArchConfig config;

    protected ArchStructureMixin(StructureSettings settings) { super(settings); }

    @Inject(method = "findGenerationPoint", remap = false, cancellable = true, at = @At(value = "HEAD", remap = false))
    private void beloong$planArch(GenerationContext context, CallbackInfoReturnable<Optional<GenerationStub>> cir) {
        if (!((DisasterGeneration) (Object) context.randomState()).beloong$isDisaster()) return;
        if (context.registryAccess().registryOrThrow(Registries.STRUCTURE).get(DisasterGeneration.ARCH) != this) return;
        cir.setReturnValue(onTopOfChunkCenter(context, Heightmap.Types.OCEAN_FLOOR,
                pieces -> DisasterArch.plan(context, config, pieces)));
    }
}
