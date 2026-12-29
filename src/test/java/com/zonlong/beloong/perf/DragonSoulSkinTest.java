package com.zonlong.beloong.perf;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DragonSoulSkinTest {
    private static final String KEY = "a:dragon";
    private static final String PREF = "render_custom_skin";

    @Test void legacyTableOnlyTransfersTheExactSpeciesAndAllItsStages() {
        CompoundTag old = new CompoundTag();
        CompoundTag preset = new CompoundTag();
        preset.putString("model", "a:model");
        for (String stage : new String[]{"a:young", "a:adult"}) {
            var layer = new CompoundTag();
            layer.putBoolean("defaultSkin", stage.equals("a:young"));
            preset.put(stage, layer);
        }
        old.put(KEY, preset);
        old.put("b:dragon", preset.copy());
        old.put("a:dragon_human", preset.copy());
        old.putBoolean(PREF, true);
        var before = old.copy();
        var local = DragonSoulSkin.incoming(old, KEY, false);
        assertEquals(2, local.size());
        assertFalse(local.getBoolean(PREF));
        assertEquals(preset, local.getCompound(KEY));
        local.getCompound(KEY).getCompound("a:adult").putBoolean("defaultSkin", true);
        assertEquals(before, old);
    }

    @Test void absentAndWrongTypeDoNotOverwriteTheReceiver() {
        var tag = new CompoundTag();
        for (int i = 0; i < 2; i++) {
            var local = DragonSoulSkin.incoming(tag, KEY, true);
            assertTrue(local.getBoolean(PREF));
            assertFalse(local.contains(KEY));
            tag.putString(KEY, "broken");
        }
    }

    @Test void explicitDefaultPresetCanReplaceAnEditedOne() {
        var preset = new CompoundTag();
        preset.putBoolean("defaultSkin", true);
        var tag = new CompoundTag();
        tag.put(KEY, preset);
        var local = DragonSoulSkin.incoming(tag, KEY, true);
        assertEquals(preset, local.getCompound(KEY));
        assertTrue(local.getBoolean(PREF));
        assertFalse(tag.contains(PREF));
    }
}
