package com.zonlong.beloong.mixin.minecraft;

import com.zonlong.beloong.perf.DragonSoulSnapshot;
import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leave the original comparison, notifications and packet decisions intact. */
@Mixin(value = AbstractContainerMenu.class, remap = false)
public abstract class DragonSoulMenuSnapshotMixin {
    @Shadow(remap = false) @Final private NonNullList<ItemStack> lastSlots;
    @Shadow(remap = false) @Final private NonNullList<ItemStack> remoteSlots;
    @Shadow(remap = false) @Final public NonNullList<Slot> slots;
    @Shadow(remap = false) private ItemStack remoteCarried;
    @Shadow(remap = false) private boolean suppressRemoteUpdates;
    @Shadow(remap = false) public abstract ItemStack getCarried();

    @Unique private boolean beloong$checkingSoul;

    @Inject(method = "triggerSlotListeners(ILnet/minecraft/world/item/ItemStack;Ljava/util/function/Supplier;)V",
            at = @At("RETURN"), remap = false)
    private void beloong$afterListeners(int index, ItemStack stack, Supplier<ItemStack> supplier, CallbackInfo ci) {
        beloong$shareSlotSoul(lastSlots, index, stack);
    }

    @Inject(method = "synchronizeSlotToRemote(ILnet/minecraft/world/item/ItemStack;Ljava/util/function/Supplier;)V",
            at = @At("RETURN"), remap = false)
    private void beloong$afterRemoteSlot(int index, ItemStack stack, Supplier<ItemStack> supplier, CallbackInfo ci) {
        beloong$shareSlotSoul(remoteSlots, index, stack);
    }

    @Unique
    private boolean beloong$canShareSoul(ItemStack stack) {
        if (suppressRemoteUpdates || beloong$checkingSoul
                || !DragonSoulSnapshot.isStatue(stack)) return false;
        // Integrated servers share a process with client menus, but never their owning thread.
        var server = ServerLifecycleHooks.getCurrentServer();
        return server != null && server.isSameThread();
    }

    @Unique
    private void beloong$shareSlotSoul(NonNullList<ItemStack> snapshots, int index, ItemStack current) {
        if (!beloong$canShareSoul(current) || index < 0 || index >= snapshots.size() || index >= slots.size()) return;
        ItemStack previous = snapshots.get(index);
        if (!DragonSoulSnapshot.candidate(current, previous)) return;

        // Modded slots may synthesize a new stack on read or re-enter the menu.
        beloong$checkingSoul = true;
        try {
            Slot slot = slots.get(index);
            var oldSoul = DragonSoulSnapshot.soul(previous);
            var liveSoul = DragonSoulSnapshot.soul(current);
            if (slot.getItem() != current || DragonSoulSnapshot.soul(previous) != oldSoul
                    || DragonSoulSnapshot.soul(current) != liveSoul) return;
            ItemStack copy = DragonSoulSnapshot.replacement(current, previous);
            if (copy != null && slot.getItem() == current && !suppressRemoteUpdates
                    && index < slots.size() && slots.get(index) == slot
                    && index < snapshots.size() && snapshots.get(index) == previous
                    && DragonSoulSnapshot.soul(previous) == oldSoul
                    && DragonSoulSnapshot.soul(current) == liveSoul) {
                snapshots.set(index, copy);
            }
        } finally {
            beloong$checkingSoul = false;
        }
    }

    @Inject(method = "synchronizeCarriedToRemote()V", at = @At("RETURN"), remap = false)
    private void beloong$afterRemoteCarried(CallbackInfo ci) {
        ItemStack previous = remoteCarried;
        if (!beloong$canShareSoul(previous)) return;
        beloong$checkingSoul = true;
        try {
            ItemStack current = getCarried();
            if (!DragonSoulSnapshot.candidate(current, previous)) return;
            var oldSoul = DragonSoulSnapshot.soul(previous);
            ItemStack copy = DragonSoulSnapshot.replacement(current, previous);
            if (copy != null && getCarried() == current && !suppressRemoteUpdates && remoteCarried == previous
                    && DragonSoulSnapshot.soul(previous) == oldSoul
                    && DragonSoulSnapshot.soul(current) == DragonSoulSnapshot.soul(copy)) {
                remoteCarried = copy;
            }
        } finally {
            beloong$checkingSoul = false;
        }
    }
}
