package com.zonlong.beloong.perf;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.common.capability.SkinData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/** Dragon Soul transfers one editor preset. Normal player saves and sync still use the entire table. */
public final class DragonSoulSkin {
    private DragonSoulSkin() {}

    public static CompoundTag outgoing(DragonStateHandler dragon, HolderLookup.Provider access) {
        CompoundTag result = new CompoundTag();
        var key = dragon.speciesKey();
        var preset = dragon.getSkinData().skinPresets.get().get(key);
        if (preset != null) result.put(key.location().toString(), preset.serializeNBT(access));
        return result;
    }

    public static CompoundTag prepare(SkinData previous, SkinData next, DragonStateHandler dragon,
                                      CompoundTag stored) {
        var key = dragon.speciesKey();
        String id = key.location().toString();
        CompoundTag local = incoming(stored, id, previous.renderCustomSkin);
        // DS replaced this player's SkinData. Keep the new render caches and the other presets.
        var presets = next.skinPresets.get();
        previous.skinPresets.get().forEach((species, preset) -> {
            if (!species.equals(key) || (!local.contains(id) && dragon.getModel().equals(preset.getModel()))) {
                presets.put(species, preset);
            }
        });
        return local;
    }

    static CompoundTag incoming(CompoundTag stored, String species, boolean preference) {
        CompoundTag local = new CompoundTag();
        local.putBoolean(SkinData.RENDER_CUSTOM_SKIN, preference);
        // SkinPreset defers reading its layers. Its closures must not retain a live item component.
        if (stored.contains(species, Tag.TAG_COMPOUND)) {
            local.put(species, stored.getCompound(species).copy());
        }
        return local;
    }
}
