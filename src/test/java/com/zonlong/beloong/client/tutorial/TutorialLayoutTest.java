package com.zonlong.beloong.client.tutorial;

import java.util.List;

/** Run without Minecraft or a window. No external test library required. */
public final class TutorialLayoutTest {
    private static void require(boolean result, String problem) {
        if (!result) throw new AssertionError(problem);
    }

    @org.junit.jupiter.api.Test
    void overlayRespectsGuiScaleAndInput() {
        for (int[] size : new int[][]{{1280,720},{1920,1080},{2560,1440},{3840,2160},{900,630}}) {
            for (int scale = 1; scale <= Math.min(size[0]/320,size[1]/240); scale++) {
                int w = Math.ceilDiv(size[0],scale), h = Math.ceilDiv(size[1],scale);
                GuideBox screen = GuideBox.at(0,0,w,h);
                GuideBox row = GuideBox.at(w/4,h/4,w/2,30);
                GuideBox plus = GuideBox.at(w*3/4-15,h/4+4,12,12);
                GuideBox checkout = GuideBox.at(w-53,h-24,50,20);
                List<GuideBox> targets = List.of(row,plus,checkout);
                var card = screen.expand(-5).placeCard(180,36,targets);
                require(card != null && card.clip(screen).equals(card),"card outside screen");
                for (GuideBox box : targets) require(card.clip(box).empty(),"obscured control");
                var shade = screen.shadeOutside(targets);
                int pixels = 0;
                for (int i=0; i<shade.size(); i++) {
                    GuideBox box = shade.get(i);
                    pixels += box.width()*box.height();
                    require(!box.empty() && box.clip(screen).equals(box),"invalid shade");
                    for (GuideBox hole : targets) require(box.clip(hole).empty(),"darkened target");
                    for (int j=0; j<i; j++) require(box.clip(shade.get(j)).empty(),"double shade");
                }
                require(pixels + row.width()*row.height() + checkout.width()*checkout.height() == w*h,"gap in shade");
                GuideFrame frame = new GuideFrame("test");
                frame.allow(row);
                frame.allow(checkout);
                require(frame.accepts(0,0),"guide blocked input");
                frame.strict = true;
                require(!frame.accepts(0,0) && frame.accepts(plus.cx(),plus.cy()),"strict mode failed");
                require(!frame.accepts(row.right(),row.cy()),"edge leaked");
                require(frame.accepts(checkout.cx(),checkout.cy()),"checkout blocked");
            }
        }
        System.out.println("TUTORIAL_LAYOUT_PASS");
    }
}
