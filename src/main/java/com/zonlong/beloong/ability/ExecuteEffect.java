package com.zonlong.beloong.ability;

import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbilityInstance;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.entity_effects.AbilityEntityEffect;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.LevelBasedValue;

import java.util.List;

/** 斩杀数据与动态说明。实际目标和最终伤害来自 ExecuteMarkHandler，冷却由被动激活定义提供。 */
public record ExecuteEffect(
        LevelBasedValue damage,
        LevelBasedValue threshold,
        LevelBasedValue markDuration
) implements AbilityEntityEffect {

    /** 同时支持纯数字和 LevelBasedValue 对象格式（与 AirStrikeEffect / TornadoEffect 同一取舍）。 */
    private static final Codec<LevelBasedValue> FLEXIBLE_LBV = Codec.either(
            LevelBasedValue.CODEC,
            Codec.DOUBLE
    ).xmap(
            either -> either.map(lbv -> lbv, d -> LevelBasedValue.constant((float) (double) d)),
            Either::left
    );

    public static final MapCodec<ExecuteEffect> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            FLEXIBLE_LBV.fieldOf("damage").forGetter(ExecuteEffect::damage),
            FLEXIBLE_LBV.fieldOf("threshold").forGetter(ExecuteEffect::threshold),
            FLEXIBLE_LBV.fieldOf("mark_duration").forGetter(ExecuteEffect::markDuration)
    ).apply(instance, ExecuteEffect::new));

    /**
     * 说明载体：真正的标记与结算都不在这里，见类注释。
     * 专用触发器不运行常驻行动。
     */
    @Override
    public void apply(final ServerPlayer dragon, final DragonAbilityInstance ability, final Entity target) {
        // no-op by design
    }

    @Override
    public MapCodec<? extends AbilityEntityEffect> entityCodec() {
        return CODEC;
    }

    @Override
    public List<MutableComponent> getDescription(final Player dragon, final DragonAbilityInstance ability) {
        // 未学习（等级 0）时按 1 级展示；Lookup 不接受 level 0。
        int level = Math.max(DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS, ability.level());
        float percent = threshold.calculate(level);
        float seconds = ability.value().activation().getCooldown(level) / 20.0F;

        return List.of(
                Component.translatable("dragon_ability.beloong.execute.dynamic_desc",
                        String.format("%.1f%%", percent),
                        String.format("%.2f", seconds),
                        String.format("%.0f", damage.calculate(level)),
                        String.format("%.1f", markDuration.calculate(level) / 20.0F))
        );
    }
}
