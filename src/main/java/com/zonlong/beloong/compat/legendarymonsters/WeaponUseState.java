package com.zonlong.beloong.compat.legendarymonsters;

import net.minecraft.world.InteractionHand;
import org.jetbrains.annotations.Nullable;

/** 一次已被游戏接受的使用。仅由该侧的使用者持有，不写入物品或存档。 */
public abstract sealed class WeaponUseState {
    // 由两个可选物品的 Mixin 实现。原版端不依赖传奇怪物类。
    public interface Weapon {}
    public interface SwordItem extends Weapon {}
    public interface ScytheItem extends Weapon {}

    private final Weapon item;
    private final InteractionHand hand;

    private WeaponUseState(Weapon item, InteractionHand hand) {
        this.item = item;
        this.hand = hand;
    }

    public boolean matches(Object item, InteractionHand hand) {
        return this.item == item && this.hand == hand;
    }

    public static @Nullable WeaponUseState start(Object item, InteractionHand hand, boolean coolingDown,
                                                  float yaw, float pitch) {
        if (item instanceof SwordItem sword) return new Sword(sword, hand);
        if (item instanceof ScytheItem scythe && !coolingDown) return new Scythe(scythe, hand, yaw, pitch);
        return null;
    }

    public static final class Sword extends WeaponUseState {
        public int ticks;
        public boolean parried;
        public double endX, endY, endZ;

        private Sword(SwordItem item, InteractionHand hand) {
            super(item, hand);
        }
    }

    public static final class Scythe extends WeaponUseState {
        public final Float yaw, pitch;
        public int remaining = 20;
        public boolean grounded;

        private Scythe(ScytheItem item, InteractionHand hand, float yaw, float pitch) {
            super(item, hand);
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }
}
