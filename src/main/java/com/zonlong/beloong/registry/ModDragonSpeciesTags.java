package com.zonlong.beloong.registry;

import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import com.zonlong.beloong.BeLoongCore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

public final class ModDragonSpeciesTags {
    /** 由整合包按物种选择加入，覆盖该物种的全部体型。 */
    public static final TagKey<DragonSpecies> HIDE_FIRST_PERSON_ON_POSE = TagKey.create(
            DragonSpecies.REGISTRY,
            ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "hide_first_person_on_pose"));

    private ModDragonSpeciesTags() {}
}
