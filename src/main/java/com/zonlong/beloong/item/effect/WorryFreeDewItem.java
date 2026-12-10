package com.zonlong.beloong.item.effect;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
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
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 忘忧露 —— 供龙族无损更新当前物种技能列表的饮品。
 * <p>
 * 刻意不挂载 {@code FoodProperties}，以绕过 Dragon Survival 的龙类饮食拦截与中毒惩罚，
 * 使人类与任意龙物种在满饱食度下均可饮用；人类饮用后无效果，仅消耗并返还空玻璃瓶。
 */
@EventBusSubscriber(modid = BeLoongCore.MODID)
public class WorryFreeDewItem extends Item {

    private static final int DRINK_DURATION_TICKS = 32;
    private static final Set<UUID> PENDING_MAGIC_SYNCS = new HashSet<>();
    /** 淡青碧翠仙露粒子色（#6BE8D6）。 */
    private static final DustParticleOptions DEW_DUST =
            new DustParticleOptions(new Vector3f(0.42F, 0.91F, 0.84F), 0.9F);

    public WorryFreeDewItem() {
        super(new Item.Properties()
                .stacksTo(16)
                .rarity(Rarity.RARE)
                .craftRemainder(Items.GLASS_BOTTLE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.DRINK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return DRINK_DURATION_TICKS;
    }

    @Override
    public SoundEvent getDrinkingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public SoundEvent getEatingSound() {
        return SoundEvents.GENERIC_DRINK;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        tooltipComponents.add(Component.translatable("item.beloong.worry_free_dew.tooltip.1"));
        tooltipComponents.add(Component.translatable("item.beloong.worry_free_dew.tooltip.2"));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        Player player = entity instanceof Player p ? p : null;
        if (player instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.CONSUME_ITEM.trigger(serverPlayer, stack);
            DragonStateHandler handler = DragonStateProvider.getData(serverPlayer);
            if (!handler.isDragon()) {
                hint(serverPlayer, "item.beloong.worry_free_dew.human_no_effect");
            } else {
                refreshDragonAbilities(serverPlayer, handler);
            }
        }

        if (player != null) {
            player.awardStat(Stats.ITEM_USED.get(this));
            stack.consume(1, player);
        } else {
            stack.shrink(1);
        }
        entity.gameEvent(GameEvent.DRINK);

        if (player == null || !player.hasInfiniteMaterials()) {
            if (stack.isEmpty()) {
                return new ItemStack(Items.GLASS_BOTTLE);
            }
            if (player != null) {
                ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
                if (!player.getInventory().add(bottle)) {
                    player.drop(bottle, false);
                }
            }
        }
        return stack;
    }

    private static void refreshDragonAbilities(ServerPlayer player, DragonStateHandler handler) {
        Holder<DragonSpecies> species = handler.species();
        if (species == null) {
            BeLoongCore.LOGGER.warn("[BeLoong] worry_free_dew: dragon player {} has null species holder",
                    player.getGameProfile().getName());
            hint(player, "item.beloong.worry_free_dew.state_error");
            return;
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
            hint(player, "item.beloong.worry_free_dew.state_error");
            return;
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
            UUID playerId = player.getUUID();
            if (magic.isCasting()) {
                PENDING_MAGIC_SYNCS.add(playerId);
            } else {
                PENDING_MAGIC_SYNCS.remove(playerId);
                syncMagicData(player, magic, updatedMagicData);
            }
        }

        playFeedback(player, addedCount, updatedCount);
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

    private static void playFeedback(ServerPlayer player, int addedCount, int updatedCount) {
        ServerLevel serverLevel = player.serverLevel();
        serverLevel.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.15F);

        double cx = player.getX();
        double cy = player.getY() + player.getBbHeight() * 0.5;
        double cz = player.getZ();
        double spread = Math.max(0.45, player.getBbWidth() * 0.6);
        serverLevel.sendParticles(DEW_DUST, cx, cy, cz, 18, spread, player.getBbHeight() * 0.35, spread, 0.02);
        serverLevel.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, 8, spread * 0.8, player.getBbHeight() * 0.3, spread * 0.8, 0.04);

        if (addedCount > 0 && updatedCount > 0) {
            player.displayClientMessage(Component.translatable(
                    "item.beloong.worry_free_dew.refreshed_both", addedCount, updatedCount), true);
        } else if (addedCount > 0) {
            player.displayClientMessage(Component.translatable(
                    "item.beloong.worry_free_dew.refreshed_added", addedCount), true);
        } else if (updatedCount > 0) {
            player.displayClientMessage(Component.translatable(
                    "item.beloong.worry_free_dew.refreshed_updated", updatedCount), true);
        } else {
            hint(player, "item.beloong.worry_free_dew.up_to_date");
        }
    }

    private static void hint(Player player, String translationKey) {
        player.displayClientMessage(Component.translatable(translationKey), true);
    }
}
