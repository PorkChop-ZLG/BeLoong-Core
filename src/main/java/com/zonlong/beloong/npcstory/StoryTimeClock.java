package com.zonlong.beloong.npcstory;

import net.minecraft.nbt.CompoundTag;

/** 每个书签独立计时，绝对位置只在显示时对一天取模。所有读操作均不计时。 */
public final class StoryTimeClock {
    public static final int DAY = 24000;
    static final int MAX_DAY = Integer.MAX_VALUE / DAY - 1;
    private static final String START = "skyStart";
    private static final String ELAPSED = "skyElapsed";
    private static final String LIMIT = "skyLimit";

    // 旧版书签只有起算位置和上限。分组另存配置起点，重登时可区分已走过的时间和组边界。
    private static final String FROM = "skyFrom";
    private static final String RATE = "skyRate";

    private StoryTimeClock() {}

    public static int position(int start, int ticks, int limit) {
        return position(start,ticks,limit,2);
    }

    public static int position(int start, int ticks, int limit, int rate) {
        return (int)Math.max(start, Math.min((long)limit, start + (long)rate * ticks));
    }

    static int read(CompoundTag book) {
        return position(book.getInt(START),book.getInt(ELAPSED),book.getInt(LIMIT),
                book.contains(RATE) ? book.getInt(RATE) : 2);
    }

    private static void init(CompoundTag book, int start, int limit) {
        book.putInt(START,start);
        book.putInt(LIMIT,limit);
        book.remove(ELAPSED);
        book.remove(FROM);
        book.remove(RATE);
    }

    private static boolean sameGroup(CompoundTag book, StoryTimeData.Time time) {
        return book.contains(FROM) && book.getInt(FROM) == time.initial()
                && book.getInt(LIMIT) == time.limit() && book.getInt(RATE) == time.rate;
    }

    private static void enterGroup(CompoundTag book, StoryTimeData.Time time, int position) {
        init(book,Math.clamp(position,time.initial(),time.limit()),time.limit());
        book.putInt(FROM,time.initial());
        book.putInt(RATE,time.rate);
    }

    static boolean moving(NpcScripts.Stage stage) {
        return stage != null && stage.environment != null && stage.environment.time.rate != 0;
    }

    // 时间点驱动的 CG 入场时停在上一幕当前位置。CG 完成后改用下一幕自己的锚点。
    static void carry(CompoundTag old, CompoundTag next, NpcScripts.Stage stage) {
        if (moving(stage) && stage.environment.time.start != null) {
            var time = stage.environment.time;
            enterGroup(next,time,sameGroup(old,time) ? read(old) : time.initial());
            return;
        }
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
        int index = line.stages.indexOf(stage);
        if (index <= 0) return;
        var previous = line.stages.get(index-1);
        if (!moving(previous)) return;
        var time = previous.environment.time;
        // 老存档可能带着白天的读数进入共眠。固定组之后的镜头必须从该组的夜色开始。
        if (book.contains(START) && (time.start == null || time.initial() != time.limit()
                || book.getBoolean("skyHold") && read(book) == time.limit())) return;
        int start = time.limit();
        init(book,start,start);
        book.putBoolean("skyHold",true);
    }

    static void resume(CompoundTag book, StoryTimeData.Time time) {
        if (time.start != null) {
            if (!sameGroup(book,time))
                enterGroup(book,time,book.contains(START) ? read(book) : time.initial());
        } else if (!book.contains(START)) {
            int initial = time.legacy_value != null && !book.getBoolean("restore")
                    ? time.day * DAY + time.legacy_value : time.limit();
            init(book,initial,time.limit());
        } else if (book.contains(FROM) || book.getInt(LIMIT) != time.limit()) {
            // 数据重载后若修改了上限，重新起算，不能把封顶时的等待折算为天色。
            init(book,read(book),time.limit());
        }
    }

    static void tick(CompoundTag book) {
        if (read(book) < book.getInt(LIMIT)) book.putInt(ELAPSED,book.getInt(ELAPSED)+1);
    }
}
