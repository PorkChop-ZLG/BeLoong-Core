package com.zonlong.beloong.ability;

import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.activation.trigger.ActivationTrigger;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.chat.Component;

/**
 * Opt out of DS's ConstantTrigger loop. Only ExecuteMarkHandler has the victim
 * and the final damage, and only a completed attempt starts the passive timer.
 */
public record ExecuteTrigger() implements ActivationTrigger<Void> {
    public static final MapCodec<ExecuteTrigger> CODEC = MapCodec.unit(new ExecuteTrigger());

    @Override public Component translation() {
        return Component.translatable("trigger_type.beloong.execute");
    }

    @Override public MapCodec<? extends ActivationTrigger<?>> codec() {
        return CODEC;
    }
}
