# 龙之生存飞行交接审查

审查基线为 `64f3975`。本轮自行复核化龙核心的客户端滑翔、稳定悬停和服务端展翅入口，并追到龙之生存的姿态、相机和原版移动。两份依赖的版本和锁定入口见 [gradle.properties](../../gradle.properties) 与 [build.gradle](../../build.gradle)。修复步骤见 [飞行交接修复计划](../plans/2026-12-11-dragon-flight-landing-fix-plan.md)。

## 重要

1. **滑翔落地后，接地标记可以在脚未离地时翻转。** `ClientFlightHandlerMixin.java:324–339` 在滑翔期间将重力归零。普通方块触地清零竖直速度后，`LivingEntity.travel` 仍使用本 tick 已读取的零重力，下一次移动便可能以 `dy = 0` 清掉 `onGround`，继而触发龙之生存的飞行姿态。修复点是让零重力结束后的首次地面移动恢复正常向下碰撞。 [滑翔重力门](../../src/main/java/com/zonlong/beloong/mixin/dragonsurvival/ClientFlightHandlerMixin.java#L324) · [整合包字节码对应的原版移动源码](</D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/world/entity/Entity.java:657>) · [移动后的重力计算](</D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/world/entity/LivingEntity.java:2326>)
2. **退出疾跑后，稳定悬停仍可锁住错误的低姿态。** `ClientFlightHandlerMixin.java:409–431` 在飞行等级至少为 1 时直接依赖龙之生存的 `isFlying` 接地判定。如果问题 1 已清掉 `onGround`，稳定悬停便能将正常重力刚恢复的负速度清零，玩家沿平地移动时仍被判为飞行。修复时覆盖零重力滑翔到地面和悬停到地面的交接，并把真正退出疾跑列为独立验收场景。 [悬停分支](../../src/main/java/com/zonlong/beloong/mixin/dragonsurvival/ClientFlightHandlerMixin.java#L409) · [龙之生存飞行判定](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/server/handlers/ServerFlightHandler.java:168>)

## 可选

3. **上游兼容问题｜第三人称滑翔的相机位移在同一帧被覆盖。** 龙之生存 `ClientFlightHandler.java:191–235` 在 `ComputeCameraAngles` 中调用 `Camera.move`。整合包的 NeoForge `Camera.setup` 在发出该事件后又执行 `setPosition`，把这次位移覆盖。优先由上游把位移放到初始相机定位之后、相机避障之前，并单独验收离地滑翔画面。 [龙之生存相机回调](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/handlers/ClientFlightHandler.java:191>) · [相机初始化顺序](</D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/client/Camera.java:47>)
4. **上游相机问题｜第三人称滑翔结束后可能继续使用旧视野角。** 龙之生存 `ClientFlightHandler.java:263–303` 将 `lastZoom` 插值回 `1.0F`，只在精确等于 `1.0F` 时释放 `lastFlightBaseFov`。浮点步进在固定 60 FPS 条件下可停在 `0.99999994`，因此即便缩放量肉眼已不可见，捕获的旧视野角仍可能覆盖之后的原版值。让回退到中性值的插值在小误差范围内结束，并释放捕获的基础视野角。 [缩放回退和基础视野角缓存](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/handlers/ClientFlightHandler.java:263>) · [原版视野角计算](</D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/client/renderer/GameRenderer.java:864>)

## 落地抖动的证据链

以下按普通实心地面、翅膀保持展开、玩家持续向前且服务器允许滑翔推演。`dy` 是竖直速度或传给碰撞的竖直位移，普通基准重力按 `0.08` 计算。

| 时机 | 碰撞前后 | 下一 tick 的状态 |
|---|---|---|
| 滑翔着地 | 负 `dy` 撞到地面，`onGround = true`，方块把竖直速度清零 | 本 tick 的重力也是零，保留 `dy = 0` |
| 着地后第一次地面移动 | HEAD 摘掉零重力，移动仍沿用上次的 `dy = 0`。没有向下碰撞，`onGround = false` | `travel` 在移动后才补回普通重力，默认留下约 `-0.0784` |
| 仍在疾跑的下一次移动 | 翅膀展开且 `onGround = false`，重新判为滑翔。近平视下降时，仍为负的 `dy` 再次撞地 | 回到表中第一行，接地与滑翔可以交替 |
| 已退出疾跑且符合稳定悬停 | `onGround = false` 仍满足飞行判定，悬停把刚补回的 `dy` 和重力置零 | 在理想平地模型中，错误飞行姿态可以持续。普通步行有无连续交替需实机取证 |

**镜头上下移动的来源。** 龙之生存在玩家 tick 前依据飞行判定选择 `FALL_FLYING` 或地面姿态，飞行姿态的眼高乘以龙体型的 `crouchHeightRatio`。原版相机每 tick 向当前眼高插值，并把眼高加到实体位置上。地面标记交替就能让镜头高度交替，玩家脚的位置可以基本保持原高度。 [姿态判定](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/handlers/DragonSizeHandler.java:120>) · [姿态尺寸与眼高](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/handlers/DragonSizeHandler.java:80>) · [相机眼高](</D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/client/Camera.java:57>)

**松开 Ctrl 的含义。** 原版在疾跑已经开始后，主要依据前进输入、饥饿、水和碰撞退出疾跑。继续按 W 就有可能仍是 `isSprinting() == true`。因此采集时应单独记录物理按键、疾跑标记与实际姿态。 [原版疾跑状态](</D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/client/player/LocalPlayer.java:770>) · [龙之生存滑翔判定](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/server/handlers/ServerFlightHandler.java:346>)

**收翅再开为什么能恢复。** `ToggleFlight` 翻转翅膀展开标记并通过 `SyncWingsSpread` 同步。收翅后滑翔和悬停条件均失效，普通重力重新产生负速度，下一次向下移动重新确认地面。重新开翅时，已经恢复的 `onGround` 会把玩家留在地面姿态。源码中的开关没有直接重置相机缓存。 [展翅与收翅](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/network/flight/ToggleFlight.java:64>) · [客户端接收同步](</D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/network/flight/SyncWingsSpread.java:23>)

## 已知取舍

- `fold_wings_on_land = false` 允许着地后保留展开的翅膀。改为自动收翅会改变现有玩法，飞行交接的修复应在现有配置下成立。 [整合包服务端配置](</D:/BeLoong/.minecraft/versions/BeLoong/config/dragonsurvival-server.toml:397>)
- 历史设计有意保留空中零重力、平视前向缓加速、滑翔退出后的自然水平减速和人形门控。滑翔 HEAD 与 TAIL 在一次 DS 回调中的判定一致，但原版移动在回调之后，接地问题跨越了 tick 边界。 [悬停重写](../plans/2026-09-23-flight-stable-hover-rewrite-design.md) · [滑翔去重力设计](../plans/2026-09-27-glide-gravity-free-look-follow-design.md) · [平视与人形门控复盘](2026-10-01-glide-human-form-leak-and-speed-overshoot-diagnosis.md)
- 已查看的整合包实例关闭了原版 `bobView` 和 Dragon Barrel Roll 的总开关。第三人称的两项相机问题各有独立触发条件。 [原版选项](</D:/BeLoong/.minecraft/versions/BeLoong/options.txt:41>) · [Dragon Barrel Roll 配置](</D:/BeLoong/.minecraft/versions/BeLoong/config/dragon_barrel_roll-client.toml:4>)

## 核对记录

- 龙之生存安装包与 Gradle 锁定的 CurseMaven JAR 的 SHA-256 一致，仓库构建产物与整合包内的 `ClientFlightHandlerMixin.class` 的 SHA-256 一致。整合包日志显示 `ClientFlightHandlerMixin` 和 `ToggleFlightMixin` 已应用。 [整合包调试日志](</D:/BeLoong/.minecraft/versions/BeLoong/logs/debug.log:19043>)
- 对整合包 NeoForge 客户端 JAR 使用 `javap -p -c` 验证了 `Entity.move` 向下碰撞后写接地、`LivingEntity.travel` 先移动后处理重力、`Camera.setup` 先派发角度事件再设位置，以及 `Camera.tick` 读取眼高的顺序。问题 4 的精确相等分支和调用 `setFOV` 亦在安装的龙之生存 JAR 中核对。
- 用无文件的数值模型走读了普通平地上的持续疾跑、停止疾跑后错误悬停、收翅复位和恢复首个向下碰撞四种轨迹。另按源码的单精度计算验证了 60 与 144 FPS 的 FOV 插值停滞。结果用于检查源码推导的边界，实际游戏仍需采样。

## 未能验证

- 未采集整合包实机逐 tick 数据。完全退出疾跑后，在用户现场的地形、姿态及多人网络条件下是否仍会反复晃动，暂未确认。
- 问题 3、4 已核对源码和安装包字节码。第三人称画面上的表现，以及其他相机模组和可变帧时间对现象的影响，尚未实测。
- 本轮产物为审查报告和修复计划，未修改源码、整合包或历史文档，未运行构建和游戏客户端。
