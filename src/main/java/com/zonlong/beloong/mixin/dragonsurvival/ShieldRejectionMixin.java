package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.registry.dragon.penalty.ItemBlacklistPenalty;
import com.zonlong.beloong.npcstory.StoryTutorial;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=ItemBlacklistPenalty.class,remap=false)
abstract class ShieldRejectionMixin {
    // Only the punished main hand reaches this call. A player tossing an item never does.
    @Inject(method="apply(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/core/Holder;)V",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Inventory;removeItem(Lnet/minecraft/world/item/ItemStack;)V",remap=false),
            remap=false,require=1)
    private void beloong$rejected(ServerPlayer player, Holder<?> penalty, CallbackInfo ci) {
        StoryTutorial.rejected(player,player.getMainHandItem());
    }
}
