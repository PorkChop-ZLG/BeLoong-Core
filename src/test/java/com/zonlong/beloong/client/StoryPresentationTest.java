package com.zonlong.beloong.client;

import com.zonlong.beloong.mixin.minecraft.ToastInstanceAccessor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.Toast;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StoryPresentationTest {
    private record Slot(Toast beloong$toast, int beloong$index, int beloong$slotCount)
            implements ToastInstanceAccessor {}

    @Test void enteringOnlyDropsAdvancementsAndFreesTheirOwnSlots() {
        Toast recipe = (g,c,t) -> Toast.Visibility.SHOW;
        Toast tip = (g,c,t) -> Toast.Visibility.SHOW;
        Toast progress = new AdvancementToast(null);
        var queue = new ArrayDeque<>(List.of(progress,recipe,progress,tip));
        Slot a = new Slot(recipe,0,1), b = new Slot(tip,3,2);
        var visible = new ArrayList<>(List.of(a,new Slot(progress,1,2),b));
        BitSet occupied = new BitSet();
        occupied.set(0,5);
        StoryNotifications.removeAdvancements(queue,visible,occupied);
        StoryNotifications.removeAdvancements(queue,visible,occupied);
        assertEquals(List.of(recipe,tip),List.copyOf(queue));
        assertEquals(List.of(a,b),visible);
        assertArrayEquals(new int[]{0,3,4},occupied.stream().toArray());
        assertFalse(StoryNotifications.clearingAdvancements());
    }

    @Test void transferSurvivesOnlyItsOwnVisitAndTimeout() {
        var transition = new FinaleHandoff();
        UUID previous = UUID.randomUUID(), visit = UUID.randomUUID();
        transition.begin(previous);
        transition.begin(visit);
        assertFalse(transition.complete(previous));
        assertTrue(transition.active());
        assertTrue(transition.complete(visit));
        assertFalse(transition.active());
        transition.begin(visit);
        for (int i=0;i<599;i++) transition.tick();
        assertTrue(transition.active());
        transition.tick();
        assertFalse(transition.active());
        transition.begin(previous);
        transition.reset();
        assertFalse(transition.active());
    }

    @Test void captionsNeverOverlapExceptTheClosingMark() {
        var first = new OpeningNarration.Caption("first",250,700,4000,550,0,1);
        var second = new OpeningNarration.Caption("second",4050,700,7000,550,0,1);
        var third = new OpeningNarration.Caption("third",7050,700,10500,550,0,1);
        var last = new OpeningNarration.Caption("last",10550,700,0,0,0,1);
        var mark = new OpeningNarration.Caption("mark",11800,700,0,0,0,.85f,.72f);
        for (int time = 0;time < 13000;time++) {
            int visible = 0;
            for (var caption : List.of(first,second,third,last)) {
                double alpha = caption.opacity(time);
                assertTrue(alpha >= 0 && alpha <= 1);
                if (alpha > 0) visible++;
            }
            assertTrue(visible <= 1);
            if (mark.opacity(time)>0) assertEquals(1,last.opacity(time));
        }
        assertEquals(1,first.opacity(950));
        assertEquals(0,first.opacity(4000));
        assertEquals(1,mark.opacity(12500));
        assertEquals(1,last.opacity(120000));
        assertEquals(1,mark.opacity(120000));
    }
}
