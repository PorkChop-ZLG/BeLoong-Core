package com.zonlong.beloong.client;

import com.zonlong.beloong.mixin.minecraft.ToastInstanceAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.BitSet;
import java.util.Deque;
import java.util.List;

/** Client-thread only. Advancement progress, chat and unrelated toasts stay active. */
public final class StoryNotifications {
    private static final ResourceLocation TASK = ResourceLocation.parse("advancementplaques:ui.toast.task_complete");
    private static final ResourceLocation GOAL = ResourceLocation.parse("advancementplaques:ui.toast.goal_complete");
    private static boolean clearing;

    private StoryNotifications() {}

    public static boolean suppressed() {
        return OpeningNarration.presenting() || NpcClientSyncHandler.presenting() || ScenePlayer.presenting();
    }

    public static boolean clearingAdvancements() {
        return clearing;
    }

    public static void removeAdvancements(Deque<Toast> queued, List<?> visible, BitSet occupiedSlots) {
        queued.removeIf(AdvancementToast.class::isInstance);
        visible.removeIf(value -> {
            if (!(value instanceof ToastInstanceAccessor slot) || !(slot.beloong$toast() instanceof AdvancementToast))
                return false;
            occupiedSlots.clear(slot.beloong$index(), slot.beloong$index() + slot.beloong$slotCount());
            return true;
        });
    }

    static void enter() {
        var mc = Minecraft.getInstance();
        // The plaque wrapper delegates clear() to vanilla before clearing its own active slot and queue.
        // ToastComponentMixin preserves non-advancement entries during this call only.
        clearing = true;
        try {
            mc.getToasts().clear();
        } finally {
            clearing = false;
        }
        // A challenge fanfare already playing may outlive its toast. The generic in/out sounds
        // are shared with recipes and tutorials, so leave those alone.
        var sounds = mc.getSoundManager();
        sounds.stop(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE.getLocation(), SoundSource.MASTER);
        sounds.stop(TASK, SoundSource.MASTER);
        sounds.stop(GOAL, SoundSource.MASTER);
    }
}
