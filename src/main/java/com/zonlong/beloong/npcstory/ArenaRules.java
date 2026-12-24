package com.zonlong.beloong.npcstory;

/** Per-attempt grace period for the vanilla kill advancement. */
final class ArenaRules {
    private long settleAt = Long.MAX_VALUE;

    void markDeath(long tick) {
        if (!settling()) settleAt = tick + 20;
    }

    boolean settling() {
        return settleAt != Long.MAX_VALUE;
    }

    boolean retryReady(long tick) {
        return tick >= settleAt;
    }

    static float nonlethalDamage(float damage, float health, float absorption) {
        return Math.min(damage, Math.max(0f, health - 1f) + absorption);
    }

}
