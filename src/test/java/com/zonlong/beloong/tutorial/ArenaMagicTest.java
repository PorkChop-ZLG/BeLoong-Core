package com.zonlong.beloong.tutorial;

import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbility;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ArenaMagicTest {
    private static <T> ResourceKey<T> key(String path) {
        return ResourceKey.create(ResourceKey.createRegistryKey(ResourceLocation.parse("test:registry")),
                ResourceLocation.parse("test:"+path));
    }

    @Test void restoringAnUnboundSkillUsesTheNativeHotbar() {
        var magic = new MagicData();
        magic.setCurrentSpecies(null, ArenaMagicTest.<DragonSpecies>key("species"));
        ResourceKey<DragonAbility> breath = key("breath"), sword = key("sword");
        magic.moveAbilityToSlot(sword, 0);
        magic.moveAbilityToSlot(breath, 3);
        magic.moveAbilityToSlot(breath, MagicData.NO_SLOT);
        assertEquals(MagicData.NO_SLOT,magic.slotFromAbility(breath));
        assertTrue(ArenaMagic.placeFallback(magic, breath, 0));
        assertEquals(0,magic.slotFromAbility(breath));
        assertEquals(MagicData.NO_SLOT,magic.slotFromAbility(sword));
        assertFalse(ArenaMagic.placeFallback(magic, breath, 0));
        assertFalse(ArenaMagic.placeFallback(magic, breath, MagicData.HOTBAR_SLOTS));
        assertEquals(0,magic.slotFromAbility(breath));
    }

    @Test void autoFilledSkillSwapsWithThePreviousOccupant() {
        var magic = new MagicData();
        magic.setCurrentSpecies(null, ArenaMagicTest.<DragonSpecies>key("species"));
        ResourceKey<DragonAbility> breath = key("breath"), sword = key("sword");
        magic.moveAbilityToSlot(sword, 0);
        magic.moveAbilityToSlot(breath, 2);
        assertTrue(ArenaMagic.placeFallback(magic, breath, 0));
        assertEquals(0,magic.slotFromAbility(breath));
        assertEquals(2,magic.slotFromAbility(sword));
    }
}
