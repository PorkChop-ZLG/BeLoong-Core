package com.zonlong.beloong.ability;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncDisableAbility;
import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncMagicData;
import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncStopCast;
import by.dragonsurvivalteam.dragonsurvival.network.player.SyncDragonPassengerID;
import by.dragonsurvivalteam.dragonsurvival.network.syncing.SyncComplete;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbility;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbilityInstance;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.entity_effects.AbilityEntityEffect;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.ConditionUpgrade;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.ExperienceLevelUpgrade;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.ExperiencePointsUpgrade;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.InputData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.ItemUpgrade;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.upgrade.UpgradeType;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.body.DragonBody;
import by.dragonsurvivalteam.dragonsurvival.server.handlers.DragonRidingHandler;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.registry.ModAttachments;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 在数据包配对的两种龙物种之间切换。 */
public record BeHumanEffect(
        boolean syncGrowth,
        boolean syncMana,
        boolean syncCooldown,
        boolean syncExtraAbilities,
        boolean syncHotbar,
        boolean dismount,
        List<TransformEntry> transform
) implements AbilityEntityEffect {
    public static final MapCodec<BeHumanEffect> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("sync_growth", true).forGetter(BeHumanEffect::syncGrowth),
            Codec.BOOL.optionalFieldOf("sync_mana", true).forGetter(BeHumanEffect::syncMana),
            Codec.BOOL.optionalFieldOf("sync_cooldown", true).forGetter(BeHumanEffect::syncCooldown),
            Codec.BOOL.optionalFieldOf("sync_extra_abilities", true).forGetter(BeHumanEffect::syncExtraAbilities),
            Codec.BOOL.optionalFieldOf("sync_hotbar", true).forGetter(BeHumanEffect::syncHotbar),
            Codec.BOOL.optionalFieldOf("dismount", true).forGetter(BeHumanEffect::dismount),
            TransformEntry.CODEC.listOf().validate(BeHumanEffect::validateTransform)
                    .fieldOf("transform").forGetter(BeHumanEffect::transform)
    ).apply(instance, BeHumanEffect::new));

    public record TransformEntry(
            ResourceKey<DragonSpecies> dragonSpecies,
            Optional<ResourceKey<DragonBody>> dragonBody,
            ResourceKey<DragonSpecies> humanSpecies,
            Optional<ResourceKey<DragonBody>> humanBody
    ) {
        public static final Codec<TransformEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ResourceKey.codec(DragonSpecies.REGISTRY).fieldOf("dragon_species").forGetter(TransformEntry::dragonSpecies),
                ResourceKey.codec(DragonBody.REGISTRY).optionalFieldOf("dragon_body").forGetter(TransformEntry::dragonBody),
                ResourceKey.codec(DragonSpecies.REGISTRY).fieldOf("human_species").forGetter(TransformEntry::humanSpecies),
                ResourceKey.codec(DragonBody.REGISTRY).optionalFieldOf("human_body").forGetter(TransformEntry::humanBody)
        ).apply(instance, TransformEntry::new));
    }

    @Override
    public void apply(final ServerPlayer dragon, final DragonAbilityInstance ability, final Entity target) {
        if (!(target instanceof ServerPlayer player)) {
            return;
        }

        DragonStateHandler handler = DragonStateProvider.getData(player);
        if (!handler.isDragon()) {
            return;
        }

        ResourceKey<DragonSpecies> oldSpecies = handler.speciesKey();
        Destination destination = findDestination(oldSpecies);
        if (destination == null || oldSpecies.equals(destination.species())) {
            return;
        }

        Holder.Reference<DragonSpecies> targetSpecies = player.registryAccess()
                .lookupOrThrow(DragonSpecies.REGISTRY).get(destination.species()).orElse(null);
        if (targetSpecies == null) {
            BeLoongCore.LOGGER.warn("[BeLoong] behuman: unknown target species {}", destination.species().location());
            return;
        }
        if (targetSpecies.value().getStages(player.registryAccess()).size() == 0) {
            BeLoongCore.LOGGER.warn("[BeLoong] behuman: no stages for target species {}", targetSpecies.key().location());
            return;
        }

        MorphBodies bodies = player.getExistingData(ModAttachments.MORPH_BODIES).orElse(MorphBodies.EMPTY);
        Holder<DragonBody> targetBody = resolveTargetBody(player, targetSpecies, bodies, destination.fallbackBody());
        if (targetBody == null) {
            BeLoongCore.LOGGER.warn("[BeLoong] behuman: no body for target species {}", targetSpecies.key().location());
            return;
        }

        ResourceKey<DragonBody> oldBody = handler.bodyKey();
        double oldGrowth = handler.getGrowth();
        double oldDesiredGrowth = handler.getDesiredGrowth();
        boolean wasGrowthStopped = handler.isGrowthStopped;
        boolean wasGrowing = handler.isGrowing;
        MagicData magic = MagicData.getData(player);
        float oldMana = magic.getCurrentMana();
        int triggerCooldown = (player.hasInfiniteMaterials() && !ability.isPassive())
                || ability.level() < DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS
                ? DragonAbilityInstance.NO_COOLDOWN
                : ability.value().activation().getCooldown(ability.level());
        Map<ResourceKey<DragonAbility>, AbilitySnapshot> oldAbilities = syncExtraAbilities || syncCooldown
                ? snapshotAbilities(magic) : Map.of();
        Map<Integer, ResourceKey<DragonAbility>> oldHotbar = syncHotbar ? snapshotHotbar(magic) : Map.of();

        if (dismount && !dismount(player, handler)) {
            BeLoongCore.LOGGER.warn("[BeLoong] behuman: aborted morph for {} because dismount was cancelled",
                    player.getGameProfile().getName());
            return;
        }
        stopOldCast(player, magic, dragon == player ? ability : null);

        player.setData(ModAttachments.MORPH_BODIES, bodies.with(oldSpecies, oldBody));
        // 先预置已验证的体型，避免 DS 切换物种时随机换体。
        handler.setBody(player, targetBody);
        handler.setSpecies(player, targetSpecies);
        if (syncGrowth && oldGrowth != DragonStateHandler.NO_GROWTH) {
            handler.setDesiredGrowth(player, oldDesiredGrowth == DragonStateHandler.NO_GROWTH ? oldGrowth : oldDesiredGrowth);
            handler.setGrowth(player, oldGrowth, true);
            handler.isGrowthStopped = wasGrowthStopped;
            handler.isGrowing = wasGrowing;
        } else if (handler.getGrowth() == DragonStateHandler.NO_GROWTH || !handler.isDragon()) {
            // 关闭成长同步且首次进入无历史成长的目标物种时，用起始成长初始化，避免 stage 置空丢失龙形态。
            double startingGrowth = targetSpecies.value().getStartingGrowth(player.registryAccess());
            handler.setDesiredGrowth(player, startingGrowth);
            handler.setGrowth(player, startingGrowth, true);
        }

        if (syncExtraAbilities) {
            synchronizeAbilities(player, magic, oldAbilities);
        }
        if (syncHotbar) {
            synchronizeHotbar(magic, oldHotbar);
        }
        if (syncCooldown) {
            synchronizeCooldowns(magic, oldAbilities, ability.key(), triggerCooldown);
        }

        SyncComplete.handleDragonSync(player, false);
        if (syncMana) {
            // 输入由 DS 按已刷新的目标最大魔力和保留魔力范围裁剪。
            magic.setCurrentMana(player, oldMana);
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                player, new SyncComplete(player.getId(), handler.serializeNBT(player.registryAccess())));
        PacketDistributor.sendToPlayer(player, new SyncMagicData(magic.serializeNBT(player.registryAccess())));
        // DS 的技能 Codec 不序列化自动禁用标志，全量同步后补发以对齐客户端状态。
        for (DragonAbilityInstance instance : magic.getAbilities().values()) {
            if (instance.isDisabled(false)) {
                PacketDistributor.sendToPlayer(player, new SyncDisableAbility(instance.key(), true, false));
            }
        }
    }

    private static DataResult<List<TransformEntry>> validateTransform(List<TransformEntry> entries) {
        if (entries.isEmpty()) {
            return DataResult.error(() -> "transform must not be empty");
        }
        Set<ResourceKey<DragonSpecies>> seen = new HashSet<>();
        for (TransformEntry entry : entries) {
            if (entry.dragonSpecies().equals(entry.humanSpecies())) {
                return DataResult.error(() -> "transform entry maps species to itself: " + entry.dragonSpecies().location());
            }
            if (!seen.add(entry.dragonSpecies())) {
                return DataResult.error(() -> "duplicate species in transform: " + entry.dragonSpecies().location());
            }
            if (!seen.add(entry.humanSpecies())) {
                return DataResult.error(() -> "duplicate species in transform: " + entry.humanSpecies().location());
            }
        }
        return DataResult.success(entries);
    }

    private @Nullable Destination findDestination(ResourceKey<DragonSpecies> species) {
        for (TransformEntry entry : transform) {
            if (entry.dragonSpecies().equals(species)) {
                return new Destination(entry.humanSpecies(), entry.humanBody());
            }
            if (entry.humanSpecies().equals(species)) {
                return new Destination(entry.dragonSpecies(), entry.dragonBody());
            }
        }
        return null;
    }

    private static @Nullable Holder<DragonBody> resolveTargetBody(
            ServerPlayer player, Holder.Reference<DragonSpecies> species, MorphBodies bodies,
            Optional<ResourceKey<DragonBody>> fallback) {
        HolderLookup.RegistryLookup<DragonBody> registry = player.registryAccess().lookupOrThrow(DragonBody.REGISTRY);
        Optional<Holder.Reference<DragonBody>> configured = Optional.ofNullable(bodies.get(species.key()))
                .flatMap(registry::get).filter(species.value()::isValidForBody)
                .or(() -> fallback.flatMap(registry::get).filter(species.value()::isValidForBody));
        if (configured.isPresent()) {
            return configured.get();
        }

        var unlocked = DragonBody.getBodies(player, false);
        if (unlocked.stream().anyMatch(body -> body.isUnlocked() && species.value().isValidForBody(body.body()))) {
            return DragonBody.getRandomUnlocked(species, unlocked);
        }
        return DragonBody.getBodiesForSpecies(player.registryAccess(), species).size() == 0
                ? null : DragonBody.getRandom(player.registryAccess(), species);
    }

    private static boolean dismount(ServerPlayer player, DragonStateHandler handler) {
        Entity vehicle = player.getVehicle();
        if (vehicle != null) {
            player.stopRiding();
            if (player.getVehicle() == null && vehicle instanceof ServerPlayer carrier) {
                carrier.connection.send(new ClientboundSetPassengersPacket(carrier));
                DragonStateProvider.getOptional(carrier).ifPresent(carrierState -> {
                    if (carrierState.getPassengerId() == player.getId() || !carrier.isVehicle()) {
                        carrierState.setPassengerId(DragonRidingHandler.NO_PASSENGER);
                        PacketDistributor.sendToPlayersTrackingEntityAndSelf(carrier,
                                new SyncDragonPassengerID(carrier.getId(), DragonRidingHandler.NO_PASSENGER));
                    }
                });
            }
        }
        int previousPassengerCount = player.getPassengers().size();
        if (previousPassengerCount > 0) {
            player.ejectPassengers();
        }
        int trackedPassengerId = handler.getPassengerId();
        boolean trackedStillRiding = trackedPassengerId != DragonRidingHandler.NO_PASSENGER
                && player.getPassengers().stream().anyMatch(passenger -> passenger.getId() == trackedPassengerId);
        if (trackedPassengerId != DragonRidingHandler.NO_PASSENGER && !trackedStillRiding) {
            handler.setPassengerId(DragonRidingHandler.NO_PASSENGER);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new SyncDragonPassengerID(player.getId(), DragonRidingHandler.NO_PASSENGER));
        }
        if (player.getPassengers().size() != previousPassengerCount) {
            player.connection.send(new ClientboundSetPassengersPacket(player));
        }
        return player.getVehicle() == null && !player.isVehicle();
    }

    private static void stopOldCast(ServerPlayer player, MagicData magic, @Nullable DragonAbilityInstance trigger) {
        DragonAbilityInstance casting = magic.getCurrentlyCasting();
        if (trigger != null && trigger != casting) {
            SyncStopCast.handleServer(player, trigger.key());
        }
        if (casting == null) {
            magic.stopCasting(player);
        } else {
            SyncStopCast.handleServer(player, casting.key());
        }
        // 客户端在收到切物种的快捷栏前停止当前引导。
        PacketDistributor.sendToPlayer(player, new SyncStopCast(player.getId(), Optional.empty()));
    }

    private static Map<ResourceKey<DragonAbility>, AbilitySnapshot> snapshotAbilities(MagicData magic) {
        Map<ResourceKey<DragonAbility>, AbilitySnapshot> snapshot = new LinkedHashMap<>();
        for (DragonAbilityInstance instance : magic.getAbilities().values()) {
            snapshot.put(instance.key(), new AbilitySnapshot(
                    instance.ability(), instance.level(), instance.cooldown(), instance.isDisabled(true)));
        }
        return snapshot;
    }

    private static Map<Integer, ResourceKey<DragonAbility>> snapshotHotbar(MagicData magic) {
        Map<Integer, ResourceKey<DragonAbility>> snapshot = new LinkedHashMap<>();
        for (int slot = 0; slot < MagicData.HOTBAR_SLOTS; slot++) {
            DragonAbilityInstance instance = magic.fromSlot(slot);
            if (instance != null) {
                snapshot.put(slot, instance.key());
            }
        }
        return snapshot;
    }

    private static void synchronizeAbilities(
            ServerPlayer player, MagicData magic, Map<ResourceKey<DragonAbility>, AbilitySnapshot> oldAbilities) {
        for (var entry : oldAbilities.entrySet()) {
            ResourceKey<DragonAbility> key = entry.getKey();
            AbilitySnapshot snapshot = entry.getValue();
            DragonAbilityInstance instance = magic.getAbility(key);
            if (instance == null) {
                magic.addAbility(player, snapshot.ability());
                instance = magic.getAbility(key);
                if (instance == null) {
                    continue;
                }
            }
            UpgradeType<?> upgrade = instance.value().upgrade().orElse(null);
            if (upgrade instanceof ExperiencePointsUpgrade || upgrade instanceof ItemUpgrade) {
                instance.setLevel(snapshot.level());
            } else if (upgrade instanceof ConditionUpgrade) {
                upgrade.attempt(player, instance, null);
            } else if (upgrade instanceof ExperienceLevelUpgrade) {
                upgrade.attempt(player, instance, InputData.experienceLevels(player.experienceLevel));
            }
            if (instance.isDisabled(true) != snapshot.manuallyDisabled()) {
                instance.setDisabled(player, snapshot.manuallyDisabled(), true);
            }
        }
    }

    private static void synchronizeHotbar(MagicData magic, Map<Integer, ResourceKey<DragonAbility>> oldHotbar) {
        magic.validateHotbar();
        // 先对调已有技能，避免后续导入未入栏技能时覆盖仍需对齐的槽位。
        for (var entry : oldHotbar.entrySet()) {
            int slot = magic.slotFromAbility(entry.getValue());
            if (slot != MagicData.NO_SLOT && slot != entry.getKey()) {
                magic.moveAbilityToSlot(entry.getValue(), entry.getKey());
            }
        }
        for (var entry : oldHotbar.entrySet()) {
            ResourceKey<DragonAbility> key = entry.getValue();
            DragonAbilityInstance instance = magic.getAbility(key);
            if (instance == null || instance.isPassive() || magic.slotFromAbility(key) != MagicData.NO_SLOT) {
                continue;
            }
            int desiredSlot = entry.getKey();
            if (magic.fromSlot(desiredSlot) != null) {
                int freeSlot = firstFreeSlot(magic);
                if (freeSlot != MagicData.NO_SLOT) {
                    magic.moveAbilityToSlot(key, freeSlot);
                }
                // 满栏时仅替换槽位；被挪出的技能仍保留在目标物种的技能列表。
            }
            magic.moveAbilityToSlot(key, desiredSlot);
        }
        magic.validateHotbar();
    }

    private static int firstFreeSlot(MagicData magic) {
        for (int slot = 0; slot < MagicData.HOTBAR_SLOTS; slot++) {
            if (magic.fromSlot(slot) == null) {
                return slot;
            }
        }
        return MagicData.NO_SLOT;
    }

    private static void synchronizeCooldowns(MagicData magic, Map<ResourceKey<DragonAbility>, AbilitySnapshot> oldAbilities,
                                             ResourceKey<DragonAbility> triggeringAbility, int triggerCooldown) {
        for (var entry : oldAbilities.entrySet()) {
            DragonAbilityInstance instance = magic.getAbility(entry.getKey());
            if (instance != null && instance.level() >= DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS) {
                // 非当前物种不计时，必须同步 0，避免切回时复活旧冷却；0 级未解锁技能跳过查表冷却上限计算。
                instance.setCooldown(entry.getValue().cooldown());
            }
        }
        DragonAbilityInstance trigger = magic.getAbility(triggeringAbility);
        if (trigger != null && triggerCooldown > DragonAbilityInstance.NO_COOLDOWN
                && trigger.level() >= DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS) {
            trigger.setCooldown(triggerCooldown);
        }
    }

    private record Destination(ResourceKey<DragonSpecies> species, Optional<ResourceKey<DragonBody>> fallbackBody) {}

    private record AbilitySnapshot(Holder<DragonAbility> ability, int level, int cooldown, boolean manuallyDisabled) {}

    @Override
    public MapCodec<BeHumanEffect> entityCodec() {
        return CODEC;
    }

    @Override
    public List<MutableComponent> getDescription(final Player dragon, final DragonAbilityInstance ability) {
        return List.of();
    }
}
