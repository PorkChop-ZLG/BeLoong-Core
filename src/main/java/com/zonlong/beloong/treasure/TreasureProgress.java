package com.zonlong.beloong.treasure;

import java.math.BigDecimal;

/** level 0 表示无效果，I 级对应放大器 0。 */
public record TreasureProgress(BigDecimal value, int level) {
    public static final int MAX_LEVEL = 256;
    public static final int MAX_VALUE = threshold(MAX_LEVEL);

    public static int threshold(int level) {
        return 5 * level * (level + 3) / 2;
    }

    public static TreasureProgress of(BigDecimal total) {
        BigDecimal value = total.max(BigDecimal.ZERO).min(BigDecimal.valueOf(MAX_VALUE));
        // 门槛均为整数，非负总值可取整数部分判级。显示和差额仍保留小数。
        int whole = value.intValue();
        int low = 0;
        int high = MAX_LEVEL;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (threshold(mid) <= whole) low = mid;
            else high = mid - 1;
        }
        return new TreasureProgress(value, low);
    }

    public BigDecimal remaining() {
        return level == MAX_LEVEL ? BigDecimal.ZERO : BigDecimal.valueOf(threshold(level + 1)).subtract(value);
    }
}
