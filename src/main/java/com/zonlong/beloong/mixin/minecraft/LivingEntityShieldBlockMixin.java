package com.zonlong.beloong.mixin.minecraft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zonlong.beloong.compat.legendarymonsters.LegendaryShieldEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = LivingEntity.class, remap = false)
public abstract class LivingEntityShieldBlockMixin {
    @WrapOperation(method = "hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/neoforged/neoforge/common/damagesource/DamageContainer;setBlockedDamage("
                            + "Lnet/neoforged/neoforge/event/entity/living/LivingShieldBlockEvent;)V"))
    private void beloong$onSuccessfulBlock(DamageContainer container, LivingShieldBlockEvent event,
            Operation<Void> original) {
        LivingEntity defender = (LivingEntity) (Object) this;
        ItemStack shield = defender.getUseItem();
        original.call(container, event);
        // 此时容器已写入实际格挡量，盾还未扣耐久。事件的 getter 会被剩余伤害截断。
        if (!defender.level().isClientSide && !shield.isEmpty() && shield == defender.getUseItem()
                && defender.isBlocking() && ModList.get().isLoaded("legendary_monsters")
                && LegendaryShieldEffects.successfulBlock(event.isCanceled(), event.getBlocked(), container.getBlockedDamage())) {
            LegendaryShieldEffects.onBlock(defender, shield, container.getSource());
        }
    }
}
