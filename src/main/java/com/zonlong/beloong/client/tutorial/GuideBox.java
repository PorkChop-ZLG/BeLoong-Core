package com.zonlong.beloong.client.tutorial;

import java.util.ArrayList;
import java.util.List;

/** Coordinates use GUI pixels, with exclusive right and bottom edges. */
record GuideBox(int x, int y, int right, int bottom) {
    static GuideBox at(int x, int y, int width, int height) {
        return new GuideBox(x, y, x + width, y + height);
    }

    int width() { return right - x; }
    int height() { return bottom - y; }
    int cx() { return (x + right) / 2; }
    int cy() { return (y + bottom) / 2; }
    boolean empty() { return right <= x || bottom <= y; }
    boolean contains(double mx, double my) { return x <= mx && mx < right && y <= my && my < bottom; }

    GuideBox expand(int n) { return new GuideBox(x - n, y - n, right + n, bottom + n); }
    // Distance from the center to the first edge along a ray, in GUI pixels.
    int edgeDistance(int dx, int dy) {
        if (dx == 0 && dy == 0) return 0;
        double ratio = Math.max(Math.abs((double)dx)/width(), Math.abs((double)dy)/height());
        return (int)Math.ceil(Math.hypot(dx,dy)/(2*ratio));
    }

    GuideBox union(GuideBox other) {
        return new GuideBox(Math.min(x, other.x), Math.min(y, other.y),
                Math.max(right, other.right), Math.max(bottom, other.bottom));
    }

    GuideBox clip(GuideBox other) {
        return new GuideBox(Math.max(x, other.x), Math.max(y, other.y),
                Math.min(right, other.right), Math.min(bottom, other.bottom));
    }

    // Subtract each window from the remaining opaque area. Never draw two dim layers over the same pixel.
    List<GuideBox> shadeOutside(List<GuideBox> holes) {
        List<GuideBox> pieces = List.of(this);
        for (GuideBox hole : holes) {
            List<GuideBox> next = new ArrayList<>();
            for (GuideBox area : pieces) {
                GuideBox h = area.clip(hole);
                if (h.empty()) { next.add(area); continue; }
                if (h.y > area.y) next.add(new GuideBox(area.x, area.y, area.right, h.y));
                if (h.bottom < area.bottom) next.add(new GuideBox(area.x, h.bottom, area.right, area.bottom));
                if (h.x > area.x) next.add(new GuideBox(area.x, h.y, h.x, h.bottom));
                if (h.right < area.right) next.add(new GuideBox(h.right, h.y, area.right, h.bottom));
            }
            pieces = next;
        }
        return pieces;
    }

    // Prefer a nearby location. A card may never cover the target, a required control or the pointer.
    GuideBox placeCard(int w, int h, List<GuideBox> avoid) {
        if (w > width() || h > height()) return null;
        GuideBox ref = avoid.isEmpty() ? this : avoid.getFirst();
        int[] xs = { ref.cx()-w/2, ref.right+10, ref.x-w-10, cx()-w/2, x, right-w };
        int[] ys = { ref.y-h-10, ref.bottom+10, ref.cy()-h/2, y, bottom-h };
        for (int yy : ys) for (int xx : xs) {
            GuideBox candidate = at(Math.clamp(xx, x, right-w), Math.clamp(yy, y, bottom-h), w, h);
            if (avoid.stream().allMatch(obstacle -> candidate.clip(obstacle).empty())) return candidate;
        }
        return null;
    }
}
