package com.zonlong.beloong.treasure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.PrimitiveCodec;

import java.math.BigDecimal;

/** 先读取 JSON 原始数值，避免先转 double 或 int 导致精度丢失、截断或溢出。 */
final class TreasureNumbers {
    private TreasureNumbers() {}

    private static final Codec<BigDecimal> NUMBER = new PrimitiveCodec<>() {
        @Override
        public <T> DataResult<BigDecimal> read(DynamicOps<T> ops, T input) {
            return ops.getNumberValue(input).flatMap(number -> {
                try {
                    return DataResult.success(new BigDecimal(number.toString()));
                } catch (NumberFormatException ex) {
                    return DataResult.error(() -> "Invalid decimal: " + number);
                }
            });
        }

        @Override
        public <T> T write(DynamicOps<T> ops, BigDecimal value) {
            return ops.createNumeric(value);
        }
    };

    // 客户端提示协议仍传 double。拒绝非零值下溢为零及溢出为无穷的输入。
    static final Codec<BigDecimal> PRICE = NUMBER.validate(value -> {
        double display = value.doubleValue();
        if (value.signum() < 0 || !Double.isFinite(display) || (value.signum() != 0 && display == 0)) {
            return DataResult.error(() -> "Expected non-negative finite treasure value: " + value);
        }
        return DataResult.success(value.signum() == 0 ? BigDecimal.ZERO : value);
    });

    static Codec<Integer> positiveInt(int max) {
        return NUMBER.comapFlatMap(value -> {
            if (value.compareTo(BigDecimal.ONE) >= 0 && value.compareTo(BigDecimal.valueOf(max)) <= 0
                    && value.stripTrailingZeros().scale() <= 0) {
                return DataResult.success(value.intValueExact());
            }
            return DataResult.error(() -> "Expected integer in [1, " + max + "], got " + value);
        }, BigDecimal::valueOf);
    }
}
