# 化形技能完工版代码审查

范围为 `693cf38..b761f31` 的模组实现，以及本机整合包中以太龙和苔原龙的两份技能配置。三名审查者分别核对形态与发包、技能状态、整合包与持久化。以下结论已用源码、已安装的依赖或数据复核。

## 严重

1. **首次进入新物种时，关闭成长同步会丢失龙形态。** `BeHumanEffect.java:134–140` 仅在开启同步时设置成长。没有目标存档时，DS 将 `NO_GROWTH` 传给 `updateGrowthAndStage`，清空阶段。最终同步会省略当前龙形态，玩家无法继续用化形技能切回。修法是在目标成长为 `NO_GROWTH` 时用目标物种的起始成长初始化当前值和目标值，已有记录则继续沿用目标物种记录。[化形实现](/D:/Minecraft/BeLoong-Core/src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java:134) · [DS 切换物种](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/capability/DragonStateHandler.java:425) · [DS 无阶段状态](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/capability/DragonStateHandler.java:275)
2. **未解锁技能的查表冷却可以打断服务器刻。** `BeHumanEffect.java:338` 对等级 0 的实例也调用 `setCooldown`。在使用 `minecraft:lookup` 冷却的技能仍未解锁时，即使快照冷却为 0，DS 也会求上限并读取索引 `-1`。异常发生在已修改物种之后、最终同步之前。实装数据含用查表冷却的「地脉突进」，此处的触发条件还要求目标实例仍处于等级 0。修法是在所有冷却写入入口防止用等级 0 调用 DS 的冷却上限计算，保留已解锁技能的零冷却同步。[化形实现](/D:/Minecraft/BeLoong-Core/src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java:338) · [DS 冷却设置](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/dragon/ability/DragonAbilityInstance.java:335) · [原版查表](/D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/world/item/enchantment/LevelBasedValue.java:166) · [整合包查表配置](/D:/BeLoong/.minecraft/versions/BeLoong/kubejs/data/dragonsurvival/dragonsurvival/dragon_ability/tectonic_dash.json:118)

## 重要

3. **客户端会丢失目标形态已有的自动禁用状态。** `BeHumanEffect.java:159` 全量重建客户端技能实例，DS 的 Codec 只序列化手动禁用。切回已有形态且服务端自动禁用状态不变时，后续 tick 不会补发。默认苔原龙的精准听力可在两次都离地化形时触发，客户端显示可用而服务端仍拒绝。修法是发完最终全量包后补同步目标技能的自动禁用状态。[化形实现](/D:/Minecraft/BeLoong-Core/src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java:159) · [DS 技能 Codec](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/dragon/ability/DragonAbilityInstance.java:48) · [精准听力配置](/D:/BeLoong/.minecraft/versions/BeLoong/kubejs/data/dragonsurvival/dragonsurvival/dragon_ability/precise_hearing.json:78)
4. **下骑被取消后仍会切换体型。** `BeHumanEffect.java:215` 和 `:226` 调用的原版方法可能被 NeoForge 的下骑事件取消。此时骑乘关系仍在，代码却清除 DS 乘客 ID 并继续化形。修法是检查实际解除结果，只清理已解除的 DS 关系，仍有载具或乘客时中止化形。[化形实现](/D:/Minecraft/BeLoong-Core/src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java:212) · [NeoForge 下骑守卫](/D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/world/entity/Entity.java:2143)
5. **有体型但无成长阶段的目标会在施法时抛异常。** `BeHumanEffect.java:98–109` 验证物种和体型，接下来允许切换到显式空阶段集合。DS 在 `setSpecies` 内对空集合调用阶段查询，解引用找不到的最小阶段。修法是在任何玩家状态变更前拒绝无成长阶段的目标并记录配置 ID。[化形实现](/D:/Minecraft/BeLoong-Core/src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java:98) · [DS 物种 Codec](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/dragon/DragonSpecies.java:49) · [DS 阶段查询](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/dragon/stage/DragonStage.java:208)

## 可选

6. **配置了结束动画的自定义化形会在观察者端被提前截断。** `BeHumanEffect.java:129–134` 停掉旧实例并切换物种后，DS 普通施法的收尾会对新物种的同名实例再发送停动画包。现有两份技能仅配置结束音效。若要支持自定义结束动画，需要让原施法实例先走完 DS 的收尾，再切换或恢复相应动画。[化形实现](/D:/Minecraft/BeLoong-Core/src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java:129) · [DS 施法收尾](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/dragon/ability/DragonAbilityInstance.java:213) · [停止动画的判定](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/network/magic/SyncStopCast.java:58)
7. **单次化形会逐个广播 200 个粒子。** 两份整合包技能的 `particle_count` 都为 200，DS 每个粒子都调用一次发送接口，因此单次施法遍历维度玩家 200 次，每个范围内玩家最多收到 200 个包。需要保留粒子密度时，可改用一次批量发送。[以太龙 JSON](/D:/BeLoong/.minecraft/versions/BeLoong/kubejs/data/dragonsurvival/dragonsurvival/dragon_ability/behuman.json:61) · [苔原龙 JSON](/D:/BeLoong/.minecraft/versions/BeLoong/kubejs/data/dragonsurvival/dragonsurvival/dragon_ability/be_tundra_human.json:61) · [DS 粒子循环](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/codecs/SpawnParticles.java:71)

## 已知取舍

实施计划明确跳过源快捷栏空槽，所以切换时会保留目标栏已有的技能，往返时该技能可能回填到源栏。本轮按计划核对，未将该行为列为缺陷。成长道具使用次数、满栏替换及旧物种常驻被动的当刻收尾沿用既有记录。[实施计划](/D:/Minecraft/BeLoong-Core/docs/plans/2026-12-09-behuman-ability-effect-plan.md:275) · [实施期审查](/D:/Minecraft/BeLoong-Core/docs/reviews/2026-12-09-behuman-ability-effect.md:10)

## 验证

- 22:20:50（UTC+08:00）运行 `compileJava --rerun-tasks --no-build-cache`，退出码 0，编译告警 0。
- 本机整合包的核心 JAR 与构建产物 SHA-256 一致。两份技能的数据配对、体型、成长区间和技能标签匹配。已从现有存档解析到以太龙两个方向的体型记忆。
- 用锁定的 DS JAR 和本地 NeoForge 产物复核了冷却计算与成长切换调用链。

## 未能验证

本轮为代码审查，未复跑实机或用临时数据包触发以上异常。动态发包表现、死亡复制和其他模组取消下骑的交互仍以对应实测为准。
