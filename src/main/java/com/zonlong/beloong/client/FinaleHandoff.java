package com.zonlong.beloong.client;

import java.util.UUID;

/** Keep only the visit token across a level change. No references to the previous player/world. */
final class FinaleHandoff {
    private UUID visit;
    private int remaining;

    void begin(UUID id) {
        visit = id;
        remaining = 600;
    }

    boolean active() {
        return visit != null;
    }

    boolean complete(UUID id) {
        if (visit != null && !visit.equals(id)) return false;
        reset();
        return true;
    }

    void tick() {
        if (visit != null && --remaining <= 0) reset();
    }

    void reset() {
        visit = null;
        remaining = 0;
    }
}
