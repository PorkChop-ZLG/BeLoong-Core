package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.common.handlers.DragonGrowthHandler;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.stage.DragonStage;
import com.zonlong.beloong.item.effect.EssenceItem;
import com.zonlong.beloong.registry.ModAttributes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DragonGrowthHandler.class, remap = false)
public class MixinDragonGrowthHandler {

    // 只结束龙生这个监听器。取消整个事件会阻止随后的物品学习入口。
    @Inject(method = "onItemUse", at = @At("HEAD"), cancellable = true, remap = false)
    private static void beloong$protectEssence(PlayerInteractEvent.RightClickItem event, CallbackInfo ci) {
        if (EssenceItem.blocksGrowth(event.getEntity(), event.getItemStack())) {
            ci.cancel();
        }
    }

    @Redirect(
            method = "onPlayerUpdate",
            at = @At(
                    value = "INVOKE", remap = false,
                    target = "Lby/dragonsurvivalteam/dragonsurvival/registry/dragon/stage/DragonStage;ticksToGrowth(I)D"
            ),
            remap = false
    )
    private static double redirectTicksToGrowth(
            DragonStage stage,
            int ticks,
            PlayerTickEvent.Pre event
    ) {
        double baseGrowth = stage.ticksToGrowth(ticks);

        if (event.getEntity() instanceof ServerPlayer player) {
            AttributeInstance attr = player.getAttribute(ModAttributes.GROWTH_SPEED);
            if (attr != null) {
                return baseGrowth * attr.getValue();
            }
        }

        return baseGrowth;
    }
}
