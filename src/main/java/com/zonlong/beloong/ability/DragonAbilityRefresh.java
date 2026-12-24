package com.zonlong.beloong.ability;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncDisableAbility;
import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncMagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbility;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbilityInstance;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.ConditionUpgrade;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.DragonGrowthUpgrade;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.ExperienceLevelUpgrade;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.InputData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.UpgradeType;
import com.zonlong.beloong.BeLoongCore;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;

/** Shared non-destructive species refresh. Item use owns its feedback and bottle. */
@EventBusSubscriber(modid = BeLoongCore.MODID)
public final class DragonAbilityRefresh {
    private static final Set<UUID> PENDING_MAGIC_SYNCS = new HashSet<>();
    private DragonAbilityRefresh() {}

    public record Result(int added, int updated) {}

    @Nullable
    public static Result refresh(ServerPlayer player, DragonStateHandler handler) {
        Holder<DragonSpecies> species = handler.species();
        if (species == null) {
            BeLoongCore.LOGGER.warn("[BeLoong] worry_free_dew: dragon player {} has null species holder",
                    player.getGameProfile().getName());
            return null;
        }

        MagicData magic = MagicData.getData(player);
        CompoundTag previousMagicData = magic.serializeNBT(player.registryAccess());
        if (magic.getAbilities().isEmpty()) {
            magic.setCurrentSpecies(player, species.getKey());
        }

        magic.validateHotbar();

        Map<ResourceKey<DragonAbility>, Integer> previousLevels = new HashMap<>();
        for (DragonAbilityInstance existing : magic.getAbilities().values()) {
            previousLevels.put(existing.key(), existing.level());
        }

        int addedCount = 0;
        Set<ResourceKey<DragonAbility>> newlyAdded = new HashSet<>();
        try {
            for (Holder<DragonAbility> abilityHolder : species.value().abilities()) {
                ResourceKey<DragonAbility> key = abilityHolder.getKey();
                if (key != null && magic.getAbility(key) == null && magic.addAbility(player, abilityHolder)) {
                    addedCount++;
                    newlyAdded.add(key);
                }
            }
        } catch (UnsupportedOperationException e) {
            BeLoongCore.LOGGER.warn("[BeLoong] worry_free_dew: MagicData.currentSpecies is not populated for {}",
                    player.getGameProfile().getName());
            return null;
        }

        InputData growthInput = InputData.growth((int) handler.getGrowth());
        InputData expLevels = InputData.experienceLevels(player.experienceLevel);
        int updatedCount = 0;
        for (DragonAbilityInstance instance : magic.getAbilities().values()) {
            instance.setLevel(instance.level());
            UpgradeType<?> upgrade = instance.value().upgrade().orElse(null);
            if (upgrade instanceof DragonGrowthUpgrade) {
                upgrade.attempt(player, instance, growthInput);
            } else if (upgrade instanceof ConditionUpgrade) {
                upgrade.attempt(player, instance, null);
            } else if (upgrade instanceof ExperienceLevelUpgrade) {
                upgrade.attempt(player, instance, expLevels);
            }
            if (instance.level() >= DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS
                    && instance.cooldown() > DragonAbilityInstance.NO_COOLDOWN) {
                instance.setCooldown(instance.cooldown());
            }
            Integer before = previousLevels.get(instance.key());
            if (before != null && !newlyAdded.contains(instance.key()) && before != instance.level()) {
                updatedCount++;
            }
        }

        magic.validateHotbar();
        CompoundTag updatedMagicData = magic.serializeNBT(player.registryAccess());
        if (!previousMagicData.equals(updatedMagicData)) {
            sync(player, magic, updatedMagicData);
        }

        return new Result(addedCount, updatedCount);
    }

    public static void sync(ServerPlayer player, MagicData magic) {
        sync(player, magic, magic.serializeNBT(player.registryAccess()));
    }

    private static void sync(ServerPlayer player, MagicData magic, CompoundTag tag) {
        if (magic.isCasting()) {
            PENDING_MAGIC_SYNCS.add(player.getUUID());
        } else {
            PENDING_MAGIC_SYNCS.remove(player.getUUID());
            syncMagicData(player, magic, tag);
        }
    }

    // 等 DS 的施法刻结束再序列化，让最终数据包含施法收尾写入的冷却。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void flushPendingMagicSync(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !PENDING_MAGIC_SYNCS.contains(player.getUUID())) {
            return;
        }

        MagicData magic = MagicData.getData(player);
        if (!magic.isCasting()) {
            PENDING_MAGIC_SYNCS.remove(player.getUUID());
            syncMagicData(player, magic, magic.serializeNBT(player.registryAccess()));
        }
    }

    @SubscribeEvent
    public static void clearPendingMagicSync(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PENDING_MAGIC_SYNCS.remove(player.getUUID());
        }
    }

    private static void syncMagicData(ServerPlayer player, MagicData magic, CompoundTag data) {
        PacketDistributor.sendToPlayer(player, new SyncMagicData(data));
        for (DragonAbilityInstance instance : magic.getAbilities().values()) {
            if (instance.isDisabled(false)) {
                PacketDistributor.sendToPlayer(player, new SyncDisableAbility(instance.key(), true, false));
            }
        }
    }
}
