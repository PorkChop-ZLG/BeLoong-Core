package com.zonlong.beloong.compat.legendarymonsters;

import org.jetbrains.annotations.Nullable;

/** 注入 LivingEntity，受击事件和物品回调共用这一次使用的状态。 */
public interface WeaponUseHolder {
    @Nullable WeaponUseState beloong$activeWeapon(Object weapon);
}
