package com.zonlong.beloong.ability;

import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.body.DragonBody;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceKey;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/** 按物种记住玩家离开该形态时使用的体型。 */
public record MorphBodies(Map<ResourceKey<DragonSpecies>, ResourceKey<DragonBody>> bodies) {
    public static final MorphBodies EMPTY = new MorphBodies(Map.of());
    public static final Codec<MorphBodies> CODEC = Codec.unboundedMap(
            ResourceKey.codec(DragonSpecies.REGISTRY),
            ResourceKey.codec(DragonBody.REGISTRY)
    ).xmap(MorphBodies::new, MorphBodies::bodies);

    public MorphBodies {
        bodies = Map.copyOf(bodies);
    }

    public @Nullable ResourceKey<DragonBody> get(ResourceKey<DragonSpecies> species) {
        return bodies.get(species);
    }

    public MorphBodies with(ResourceKey<DragonSpecies> species, ResourceKey<DragonBody> body) {
        Map<ResourceKey<DragonSpecies>, ResourceKey<DragonBody>> updated = new HashMap<>(bodies);
        updated.put(species, body);
        return new MorphBodies(updated);
    }
}
