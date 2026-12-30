package com.zonlong.beloong.mixin.minecraft;

import com.zonlong.beloong.worldgen.DisasterGeneration;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = RandomState.class, remap = false)
public abstract class DisasterRandomStateMixin implements DisasterGeneration {
    @Unique private boolean beloong$disaster;

    @Override public void beloong$markDisaster() { beloong$disaster = true; }
    @Override public boolean beloong$isDisaster() { return beloong$disaster; }
}
