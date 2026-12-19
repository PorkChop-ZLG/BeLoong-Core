package com.zonlong.beloong.treasure;

/** level 0 表示无效果，I 级对应放大器 0。 */
public record TreasureProgress(double value, int level) {
    public static final int MAX_LEVEL = 256;
    public static final int MAX_VALUE = threshold(MAX_LEVEL);

    public static int threshold(int level) {
        return 5 * level * (level + 3) / 2;
    }

    public static TreasureProgress of(double total) {
        double value = Math.clamp(total, 0, MAX_VALUE);
        int low = 0;
        int high = MAX_LEVEL;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (threshold(mid) <= value) low = mid;
            else high = mid - 1;
        }
        return new TreasureProgress(value, low);
    }

    public double remaining() {
        return level == MAX_LEVEL ? 0 : threshold(level + 1) - value;
    }
}
