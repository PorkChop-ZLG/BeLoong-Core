package com.zonlong.beloong.npcstory;

import net.minecraft.nbt.CompoundTag;

/** 每个书签独立计时，绝对位置只在显示时对一天取模。所有读操作均不计时。 */
public final class StoryTimeClock {
    public static final int DAY = 24000;
    static final int MAX_DAY = Integer.MAX_VALUE / DAY - 1;
    private static final String START = "skyStart";
    private static final String ELAPSED = "skyElapsed";
    private static final String LIMIT = "skyLimit";

    private StoryTimeClock() {}

    public static int position(int start, int ticks, int limit) {
        return (int)Math.max(start, Math.min((long)limit, start + 2L * ticks));
    }

    static int read(CompoundTag book) {
        return position(book.getInt(START),book.getInt(ELAPSED),book.getInt(LIMIT));
    }

    private static void init(CompoundTag book, int start, int limit) {
        book.putInt(START,start);
        book.putInt(LIMIT,limit);
        book.remove(ELAPSED);
    }

    static boolean moving(NpcScripts.Stage stage) {
        return stage != null && stage.environment != null && stage.environment.time.rate == 2;
    }

    // 时间点驱动的 CG 入场时停在上一幕当前位置。CG 完成后改用下一幕自己的锚点。
    static void carry(CompoundTag old, CompoundTag next, NpcScripts.Stage stage) {
        if (!old.contains(START) || old.getBoolean("cgDone") && old.getBoolean("skyHold")) return;
        int position = read(old);
        if (moving(stage)) {
            init(next,position,stage.environment.time.limit());
        } else if (stage != null && stage.environment == null && !stage.cg_time_cues.isEmpty()) {
            init(next,position,position);
            next.putBoolean("skyHold",true);
        }
    }

    static void restoreHold(NpcScripts.Line line, NpcScripts.Stage stage, CompoundTag book) {
        if (book.contains(START)) return;
        int index = line.stages.indexOf(stage);
        if (index <= 0) return;
        var previous = line.stages.get(index-1);
        if (!moving(previous)) return;
        int start = previous.environment.time.limit();
        init(book,start,start);
        book.putBoolean("skyHold",true);
    }

    static void resume(CompoundTag book, StoryTimeData.Time time) {
        if (!book.contains(START)) {
            int initial = time.legacy_value != null && !book.getBoolean("restore")
                    ? time.day * DAY + time.legacy_value : time.limit();
            init(book,initial,time.limit());
        } else if (book.getInt(LIMIT) != time.limit()) {
            // 数据重载后若修改了上限，重新起算，不能把封顶时的等待折算为天色。
            init(book,read(book),time.limit());
        }
    }

    static void tick(CompoundTag book) {
        if (read(book) < book.getInt(LIMIT)) book.putInt(ELAPSED,book.getInt(ELAPSED)+1);
    }
}
