package com.zonlong.beloong.tutorial;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.common.handlers.magic.ManaHandler;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbility;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbilityInstance;
import com.zonlong.beloong.ability.DragonAbilityRefresh;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Server-side checks of native DS state. No client key reports can earn a cast. */
public final class ArenaMagic {
    public static final int BREATH_RELEASE_TICKS = 20;

    private ArenaMagic() {}

    private static ResourceKey<DragonAbility> key(String id) {
        return ResourceKey.create(DragonAbility.REGISTRY, ResourceLocation.parse(id));
    }

    public static int level(ServerPlayer player, String ability) {
        var instance = MagicData.getData(player).getAbility(key(ability));
        return instance == null ? 0 : instance.level();
    }

    public static boolean cast(ServerPlayer player, String ability, int fallbackSlot, CompoundTag state) {
        if (state.getBoolean("lessonDone")) return true;
        var dragon = DragonStateProvider.getData(player);
        if (!dragon.isDragon()) return false;
        var magic = MagicData.getData(player);
        var required = key(ability);
        DragonAbilityInstance casting = magic.getCurrentlyCasting();
        if (casting != null && casting.key().equals(required) && casting.isApplyingEffects()
                && casting.getCurrentTick() > 0) return true;

        boolean missing = magic.getAbility(required) == null || magic.slotFromAbility(required) == MagicData.NO_SLOT;
        if (!state.getBoolean("abilitiesRefreshed")) {
            if (DragonAbilityRefresh.refresh(player, dragon) == null) return false;
            state.putBoolean("abilitiesRefreshed", true);
        }

        // Adding a missing skill can auto-fill an arbitrary free slot. Apply the requested
        // fallback only if the ability was absent before refresh. Keep every valid layout.
        var skill = magic.getAbility(required);
        if (missing && skill != null && !skill.isPassive() && placeFallback(magic, required, fallbackSlot)) {
            DragonAbilityRefresh.sync(player, magic);
        }
        return false;
    }

    static boolean placeFallback(MagicData magic, ResourceKey<DragonAbility> required, int slot) {
        if (slot < 0 || slot >= MagicData.HOTBAR_SLOTS || magic.slotFromAbility(required) == slot) return false;
        magic.moveAbilityToSlot(required, slot);
        return true;
    }

    public static boolean equipped(ServerPlayer player, String ability, int slot) {
        var skill = MagicData.getData(player).fromSlot(slot);
        return skill != null && skill.key().equals(key(ability));
    }

    public static void recover(ServerPlayer player, String ability) {
        var magic = MagicData.getData(player);
        magic.setCurrentMana(player, ManaHandler.getRawMaxMana(player));
        var skill = magic.getAbility(key(ability));
        if (skill != null && skill.level() >= DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS) {
            skill.setCooldown(DragonAbilityInstance.NO_COOLDOWN);
        }
        DragonAbilityRefresh.sync(player, magic);
    }
}
