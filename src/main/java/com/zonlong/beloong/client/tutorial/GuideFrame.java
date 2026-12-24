package com.zonlong.beloong.client.tutorial;

import java.util.ArrayList;
import java.util.List;

/** Fresh per frame, not persisted across screen changes or resource reloads. */
final class GuideFrame {
    String message;
    final List<GuideBox> targets = new ArrayList<>();
    final List<GuideBox> allowed = new ArrayList<>();
    boolean strict;
    boolean arrow;
    boolean dragging;
    int shade = 0x30000000;

    GuideFrame(String message) { this.message = message; }

    GuideFrame focus(GuideBox box) {
        if (box != null && !box.empty()) targets.add(box);
        return this;
    }

    void allow(GuideBox box) {
        if (box != null && !box.empty()) allowed.add(box);
    }

    boolean accepts(double x, double y) {
        return !strict || allowed.stream().anyMatch(r -> r.contains(x, y));
    }
}
