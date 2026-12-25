package com.zonlong.beloong.client.storytime;

import com.zonlong.beloong.npcstory.StoryTimeClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * 只在世界绘制和龙宫天空更新期间提供视觉读数。真实日历、客户端 tickTime 和同步包保持原样。
 * apply/tick/reset 由客户端主线程驱动，读取钩子也可能在集成服务端或其他线程运行。
 */
public final class StoryTimeController {
    private static final int DAY = StoryTimeClock.DAY;
    private static final int REAL = -1;
    private static final ThreadLocal<Sample> ACTIVE = new ThreadLocal<>();

    private record Sample(ClientLevel level, long time, int moon) {}

    private static ClientLevel owner;
    private static int target = REAL;
    private static int phase = REAL;
    private static int duration;
    private static int elapsed;
    private static int start;
    private static int delta;
    private static int position = REAL;
    private static int limit;
    private static int rate;

    private StoryTimeController() {}

    /** 新组直接校准，同组换幕延续画面。固定组可能与上一组共用上限，入场也须立即到位。 */
    public static void clock(ClientLevel level, int anchor, int ceiling, int moon, int speed) {
        if (owner != level) reset();
        if (position < 0 || speed != rate || speed == 0
                || speed == 4 && (limit != ceiling || anchor == ceiling)) position = anchor;
        rate = speed;
        limit = Math.max(position,ceiling);
        owner = level;
        phase = moon;
        target = Math.floorMod(limit,DAY);
        elapsed = duration = 0;
    }

    /** 时间和月相各自以 -1 表示跟随真实世界。过渡只对时间生效。 */
    public static void apply(ClientLevel level, int time, int moon, int ticks) {
        if (level != owner) reset();
        int real = Math.floorMod(level.getLevelData().getDayTime(), DAY);
        int current = displayed(real);
        position = REAL;
        owner = level;
        phase = moon;
        target = time;
        duration = Math.max(0, ticks);
        elapsed = 0;
        start = current;
        if (target == REAL) {
            // 从画面到真实时钟的最短偏移。目标随服务器时间向前走。
            delta = Math.floorMod(current - real + DAY / 2, DAY) - DAY / 2;
        } else {
            // 固定目标总是向前推进，如从 18000 到 1000 前进 7000 刻。
            delta = Math.floorMod(target - current, DAY);
        }
        if (delta == 0) duration = 0;
    }

    public static void tick(ClientLevel level) {
        if (level != owner) {
            if (owner != null) reset();
            return;
        }
        if (position >= 0) position = StoryTimeClock.position(position,1,limit,rate);
        else if (elapsed < duration) elapsed++;
    }

    public static void reset() {
        owner = null;
        phase = target = position = REAL;
        duration = elapsed = start = delta = rate = limit = 0;
    }

    private static int displayed(int real) {
        if (position >= 0) {
            float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            return Math.min(limit,position + (int)(Math.clamp(partial,0f,1f) * rate)) % DAY;
        }
        if (elapsed >= duration) return target == REAL ? real : target;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        double t = (elapsed + (double) partial) / duration;
        int value = target == REAL ? real + (int) Math.round(delta * (1.0 - t))
                : start + (int) Math.round(delta * t);
        return Math.floorMod(value, DAY);
    }

    public static void withVisualTime(ClientLevel level, Runnable action) {
        Sample previous = ACTIVE.get();
        if (previous != null && previous.level == level) {
            action.run();
            return;
        }
        Sample sample = null;
        if (level != null && owner == level && (target != REAL || phase != REAL || elapsed < duration)) {
            // 只替换日内刻。Iris 的 worldDay 保留真实日期，月相单独覆盖。
            long raw = level.getLevelData().getDayTime();
            int real = Math.floorMod(raw, DAY);
            sample = new Sample(level, raw - real + displayed(real), phase);
        }
        if (sample == previous) {
            action.run();
            return;
        }
        ACTIVE.set(sample);
        try {
            action.run();
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static long time(Object level, long original) {
        Sample sample = ACTIVE.get();
        return sample != null && sample.level == level ? sample.time : original;
    }

    public static int moonPhase(Object level, int original) {
        Sample sample = ACTIVE.get();
        return sample != null && sample.level == level && sample.moon != REAL ? sample.moon : original;
    }

    public static float moonBrightness(Object level, float original) {
        int moon = moonPhase(level, REAL);
        return moon == REAL ? original : DimensionType.MOON_BRIGHTNESS_PER_PHASE[moon];
    }
}
