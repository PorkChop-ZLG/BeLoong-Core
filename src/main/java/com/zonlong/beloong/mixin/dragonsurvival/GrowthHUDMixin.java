package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.client.gui.hud.GrowthHUD;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zonlong.beloong.item.effect.EssenceItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GrowthHUD.class, remap = false)
public abstract class GrowthHUDMixin {
    // 仅让物品预览视作空手，龙生仍会绘制实际成长值与目标成长值的差距。
    @WrapOperation(method = "render", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/entity/player/Player;getMainHandItem()Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack beloong$previewStack(Player player, Operation<ItemStack> original) {
        ItemStack stack = original.call(player);
        return EssenceItem.blocksGrowth(player, stack) ? ItemStack.EMPTY : stack;
    }
}
