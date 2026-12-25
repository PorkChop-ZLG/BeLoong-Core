package com.zonlong.beloong.npcstory;

/** One player's transient summon. Story updates normally run every five game ticks. */
final class TrialSummon {
    static final int DURATION = 60;
    static final int FLASH = 10;
    private final long start;
    private int previous = -1;

    TrialSummon(long now) { start = now; }

    boolean due(long now) { return now - start >= DURATION; }

    // Never replay skipped particle batches or send the central flash twice.
    int poll(long now) {
        if (now < start || due(now)) return -1;
        int batch = (int)Math.min(FLASH,(now-start)/5);
        if (batch <= previous) return -1;
        previous = batch;
        return batch;
    }

    static double radius(int batch) {
        return batch < 4 ? 1.9 : (FLASH - batch) * .27;
    }
}
