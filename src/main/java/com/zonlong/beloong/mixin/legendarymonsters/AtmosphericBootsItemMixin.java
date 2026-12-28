package com.zonlong.beloong.mixin.legendarymonsters;

import net.miauczel.legendary_monsters.item.custom.AtmosphericBootsItem;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = AtmosphericBootsItem.class, remap = false)
public abstract class AtmosphericBootsItemMixin {
    // 2.2.4 混淆了附魔能力与单项等级。遵循 IItemExtension，外层 ItemStack 仍负责应用事件修正。
    @Inject(method = "getEnchantmentLevel(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/core/Holder;)I",
            at = @At("HEAD"), remap = false, require = 0, cancellable = true)
    private void beloong$enchantmentLevel(ItemStack stack, Holder<Enchantment> enchantment,
                                          CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(stack.getTagEnchantments().getLevel(enchantment));
    }
}
