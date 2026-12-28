package com.zonlong.beloong.perf;

import by.dragonsurvivalteam.dragonsurvival.common.items.DragonSoulItem;
import by.dragonsurvivalteam.dragonsurvival.registry.DSItems;
import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DSDataComponents;
import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DragonSoulData;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Restore sharing lost when an otherwise identical soul was decoded independently. */
public final class DragonSoulSnapshot {
    private DragonSoulSnapshot() {}

    public static boolean isStatue(ItemStack stack) {
        return stack.getItem() instanceof DragonSoulItem && stack.is(DSItems.DRAGON_SOUL);
    }

    public static @Nullable DragonSoulData soul(ItemStack stack) {
        return stack.get(DSDataComponents.DRAGON_SOUL.get());
    }

    // Do not use record equality here. Identical references are the steady-state fast path.
    static boolean needsComparison(@Nullable DragonSoulData current, @Nullable DragonSoulData previous) {
        return current != previous && current != null && previous != null
                && !current.dragonData().isEmpty() && !previous.dragonData().isEmpty();
    }

    public static boolean candidate(ItemStack current, ItemStack previous) {
        return current.getItem() == previous.getItem() && current.getCount() == previous.getCount()
                && needsComparison(soul(current), soul(previous));
    }

    /** Caller checks slot stability first. Never mutate the stack retained by another listener. */
    public static @Nullable ItemStack replacement(ItemStack current, ItemStack previous) {
        // GeckoLib may ignore the animation id in ItemStack.matches. Require all components here.
        if (!current.getComponents().equals(previous.getComponents())) return null;
        ItemStack copy = previous.copy();
        copy.set(DSDataComponents.DRAGON_SOUL.get(), soul(current));
        return copy;
    }
}
