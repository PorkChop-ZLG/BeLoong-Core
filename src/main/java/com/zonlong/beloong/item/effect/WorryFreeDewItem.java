package com.zonlong.beloong.item.effect;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import com.zonlong.beloong.ability.DragonAbilityRefresh;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.gameevent.GameEvent;
import org.joml.Vector3f;

import java.util.List;

/**
 * 忘忧露 —— 供龙族无损更新当前物种技能列表的饮品。
 * <p>
 * 刻意不挂载 {@code FoodProperties}，以绕过 Dragon Survival 的龙类饮食拦截与中毒惩罚，
 * 使人类与任意龙物种在满饱食度下均可饮用；人类饮用后无效果，仅消耗并返还空玻璃瓶。
 */
public class WorryFreeDewItem extends Item {

    private static final int DRINK_DURATION_TICKS = 32;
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
                var result = DragonAbilityRefresh.refresh(serverPlayer, handler);
                if (result == null) hint(serverPlayer, "item.beloong.worry_free_dew.state_error");
                else playFeedback(serverPlayer, result.added(), result.updated());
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
