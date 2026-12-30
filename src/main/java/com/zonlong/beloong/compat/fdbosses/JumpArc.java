package com.zonlong.beloong.compat.fdbosses;

/** 一次连续离地。以服务端刻为时钟，查询次数和重复包都不能延长时限。 */
final class JumpArc {
    private static final int MAX_AGE = 60;
    private static final double DRAG = 0.98;
    private final long start;
    private final double ground;
    private long launch, sampled = Long.MIN_VALUE;
    private double origin, velocity, gravity, peak, lastY;
    private int limit, apex, overshoots, hovering;
    private boolean forced, doubled, rising, expired;

    JumpArc(long now, double y, double speed, double gravity, boolean forced) {
        start = now;
        ground = y;
        this.forced = forced;
        launch(now, y, speed, gravity);
    }

    private void launch(long now, double y, double speed, double gravity) {
        launch = now;
        origin = lastY = peak = y;
        velocity = speed;
        this.gravity = gravity;
        apex = overshoots = hovering = 0;
        rising = false;
        double v = speed, height = y;
        int duration = 0;
        do {
            height += v;
            duration++;
            if (height > peak) {
                peak = height;
                apex = duration;
            }
            v = (v - gravity) * DRAG;
        } while (duration < MAX_AGE && height > ground);
        limit = Math.clamp(now - start + duration + 4, 40, MAX_AGE);
    }

    void knockUp(long now, double y, double speed, double gravity) {
        forced = true;
        if (!expired && now - start < limit) launch(now, y, speed, gravity);
    }

    void doubleJump(long now, double y, double speed, double gravity) {
        if (doubled || forced || !rising || expired || now - start >= limit) return;
        doubled = true;
        launch(now, y, speed, gravity);
    }

    // 只沿时间轴允许前后两刻偏差，提前回落或撞顶无需达到预测高度。
    private double ceiling(int elapsed) {
        if (Math.abs(elapsed - apex) <= 2) return peak;
        int n = elapsed < apex ? elapsed + 2 : elapsed - 2;
        double terminal = gravity * DRAG / (1 - DRAG);
        return origin + (velocity + terminal) * (1 - Math.pow(DRAG, n)) / (1 - DRAG) - terminal * n;
    }

    boolean allows(long now, double y, boolean punch) {
        int elapsed = (int) (now - launch);
        if (expired || now - start >= limit || (!rising && elapsed > 2)) {
            expired = true;
            return false;
        }
        if (!rising && y <= origin) return false;
        rising = true;
        if (sampled != now) {
            sampled = now;
            overshoots = y > ceiling(elapsed) + 0.5 ? overshoots + 1 : 0;
            hovering = elapsed > apex + 2 && y >= lastY - 0.01 ? hovering + 1 : 0;
            lastY = y;
            expired = overshoots >= 3 || hovering >= 6;
        }
        return !expired && !(punch && forced);
    }

    boolean ended() { return expired; }
    boolean airborne() { return rising; }
}
