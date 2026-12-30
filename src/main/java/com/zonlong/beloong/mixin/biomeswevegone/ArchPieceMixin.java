package com.zonlong.beloong.mixin.biomeswevegone;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zonlong.beloong.worldgen.DisasterArch;
import com.zonlong.beloong.worldgen.DisasterGeneration;
import com.zonlong.beloong.worldgen.DisasterIslandGuard;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchConfig.ArchGeneratorConfig;
import net.potionstudios.biomeswevegone.world.level.levelgen.structure.arch.ArchPiece;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ArchPiece.class, remap = false)
public abstract class ArchPieceMixin implements DisasterArch.VersionedPiece {
    @Unique private boolean beloong$boundedArch;

    @Override public void beloong$markBoundedArch() { beloong$boundedArch = true; }

    @Inject(method = "<init>(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;Lnet/minecraft/nbt/CompoundTag;)V",
            remap = false, at = @At(value = "RETURN", remap = false))
    private void beloong$loadArch(StructurePieceSerializationContext context, CompoundTag tag, CallbackInfo ci) {
        beloong$boundedArch = tag.getBoolean("beloong:bounded_arch_v1");
    }

    @Inject(method = "addAdditionalSaveData", remap = false, at = @At(value = "RETURN", remap = false))
    private void beloong$saveArch(StructurePieceSerializationContext context, CompoundTag tag, CallbackInfo ci) {
        if (beloong$boundedArch) tag.putBoolean("beloong:bounded_arch_v1", true);
    }

    // 在建立坐标缓存前排除保护区。石头填充和苔藓装饰都只遍历这个缓存。
    @WrapOperation(method = "postProcess", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/potionstudios/biomeswevegone/world/level/levelgen/structure/arch/ArchConfig$ArchGeneratorConfig;generate(JILnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/levelgen/structure/BoundingBox;Ljava/util/function/Consumer;)V"))
    private void beloong$generateArch(ArchGeneratorConfig config, long seed, int height, Vec3 first, Vec3 origin,
                                      Vec3 second, BoundingBox box, Consumer<BlockPos> sink,
                                      Operation<Void> original, WorldGenLevel level) {
        Consumer<BlockPos> target = sink;
        if (DisasterGeneration.inDisaster(level) && (beloong$boundedArch ||
                DisasterIslandGuard.legacyLushArch(level, BlockPos.containing(origin), (StructurePiece) (Object) this))) {
            var conflicts = DisasterIslandGuard.conflicts(level, box);
            if (!conflicts.isEmpty()) {
                target = pos -> {
                    for (var protectedBox : conflicts) {
                        if (protectedBox.isInside(pos)) return;
                    }
                    sink.accept(pos);
                };
            }
        }
        if (beloong$boundedArch) {
            DisasterArch.generate(config, seed, height, first, origin, second, box, target);
        } else {
            original.call(config, seed, height, first, origin, second, box, target);
        }
    }
}
