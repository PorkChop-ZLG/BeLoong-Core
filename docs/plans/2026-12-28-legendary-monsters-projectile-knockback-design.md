# 传奇怪物投射物伤害与击退保护

2026-12-28，化龙核心 `master`。适用于传奇怪物 2.2.4，CurseMaven `legendary-monsters-944035:9301784`。本次沿用[攻击目标丢失保护](2026-12-27-legendary-monsters-target-guard-design.md)，不改复生长戟、全局实体移动或服务端容错配置。

## 发射者消失后的幽魂伤害

复生骑士的 `SoulJavelinEntity` 和堕落圣骑的 `SoulTridentEntity` 命中实体时会把发射者传给 `ModDamageTypes.causeGhostlyDamage`。当发射者被移除，两个入参都可能为空。上游无归属伤害分支在读取 `caster.level()` 时崩溃。

`SoulProjectileDamageMixin` 只包裹这两处伤害来源构造。能解析发射者时调用原方法，包括正在播放死亡动画的怪物。发射者为空时从投射物所在世界取得 `ModDamageTypes.GHOST`，按上游空分支的意图构造无直接实体、无责任实体的伤害来源。命中、伤害值、状态效果、回弹和后续特效仍由传奇怪物处理。这样可避免取消整次攻击或将击杀归给错误实体。

## 水平坐标重合时的击退

目标与攻击者的 X、Z 相同时，水平距离为零。原计算将两个水平分量分别除以零，产生 `NaN`，并通过 `push` 或 `setDeltaMovement` 写入速度。两个 Mixin 只在指定方法的距离开方结果恰好为零时返回 1，两个水平分量都保持零。保留原有的速度叠加或覆盖方式、垂直击飞、伤害、骑乘与同步逻辑。正距离按原值传递，不设最小距离阈值。

| Mixin | 适用方法 | 升级时复核 |
|---|---|---|
| `KnockbackDistanceMixin` | 沙丘哨兵的 `performAttack`、云筑魔像的 `launchAOE`、潜影拟态者的 `Grab`、湮灭构造体的 `Grab`、`PreGrab` 及两种 `StraightLineAreaAttack` | 指定签名内的 `Math.sqrt(D)D` 均用于水平击退。沙丘哨兵两处都要匹配 |
| `AreaKnockbackDistanceMixin` | 云筑魔像、霜冻傀儡、蔓生巨像及旧圣骑类的 `AreaAttack(FFFFIZFZFZ)V` | `ordinal = 1` 指第二次开方。第一次开方参与范围判定，必须保持原值 |
| `SoulProjectileDamageMixin` | 两种投射物的 `onHitEntity(EntityHitResult)` | 复查伤害工厂签名、空分支和伤害归属 |

已用 `Math.max` 限制分母或先判断非零的击退保持原样。正式注册的堕落圣骑为 `PossessedPaladinEntity`，它的 `launch` 已有限制。存在除零的 `PosessedPaladinEntity` 是另一个未注册旧类。所有注入位于 `mixin/legendarymonsters/`，按可选兼容使用 `@Pseudo` 和 `require = 0`。升级后应对照发行 JAR 及[验证记录](2026-12-28-legendary-monsters-projectile-knockback-plan.md)检查注入是否仍命中。
