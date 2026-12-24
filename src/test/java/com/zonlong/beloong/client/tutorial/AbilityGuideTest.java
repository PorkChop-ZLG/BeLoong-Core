package com.zonlong.beloong.client.tutorial;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class AbilityGuideTest {
    @Test void castPromptsCheckSelectionBeforeSwordResources() {
        assertEquals("breath_select", AbilityScreenGuide.action(false, false, true, true));
        assertEquals("breath_cast", AbilityScreenGuide.action(false, true, true, true));
        assertEquals("sword_select", AbilityScreenGuide.action(true, false, true, true));
        assertEquals("sword_cooldown", AbilityScreenGuide.action(true, true, true, true));
        assertEquals("sword_mana", AbilityScreenGuide.action(true, true, false, true));
        assertEquals("sword_cast", AbilityScreenGuide.action(true, true, false, false));
    }

    @Test void arrowStopsOutsideTheHotbarAndAvoidsCards() {
        for (int width : new int[]{320, 427, 640, 960, 1920}) {
            int left = (width-256)/2, top = 56;
            GuideBox canvas = GuideBox.at(0,0,width,240);
            GuideBox target = GuideBox.at(left-35,top+40,34,34).clip(canvas);
            for (int row = 0; row < 4; row++) {
                GuideBox source = GuideBox.at(left+35,top+40*row,34,34);
                GuideBox corridor = target.union(source);
                GuideBox card = canvas.expand(-5).placeCard(176,34,List.of(source,target,corridor));
                assertNotNull(card);
                assertTrue(card.clip(corridor).empty());
                int dx = target.cx()-source.cx(), dy = target.cy()-source.cy();
                double length = Math.hypot(dx,dy);
                double end = length-target.edgeDistance(dx,dy)-4;
                assertTrue(end > source.edgeDistance(dx,dy)+4);
                assertFalse(target.contains(source.cx()+dx*end/length,source.cy()+dy*end/length));
            }
        }
    }
}
