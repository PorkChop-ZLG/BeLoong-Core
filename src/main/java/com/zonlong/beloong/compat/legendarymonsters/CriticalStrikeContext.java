package com.zonlong.beloong.compat.legendarymonsters;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;

import java.util.function.BooleanSupplier;

/** 每名玩家各自持有，范围仅限 Player.attack 对主目标的同步 hurt 调用。 */
public final class CriticalStrikeContext<T, S> {
    public interface Owner {
        boolean beloong$consumeCriticalStrike(Entity target, DamageSource source);
    }

    private T target;
    private S source;

    public boolean during(T victim, S damage, boolean critical, BooleanSupplier hurt) {
        T outerTarget = target;
        S outerSource = source;
        // 非暴击的嵌套攻击也必须暂时遮蔽外层暴击。
        target = critical ? victim : null;
        source = critical ? damage : null;
        try {
            return hurt.getAsBoolean();
        } finally {
            target = outerTarget;
            source = outerSource;
        }
    }

    public boolean consume(T victim, S damage) {
        if (target == null || target != victim || source != damage) {
            return false;
        }
        target = null;
        source = null;
        return true;
    }
}
