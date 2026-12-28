# 传奇怪物投射物与击退修复验证

2026-12-28 已完成。见[设计与升级检查项](2026-12-28-legendary-monsters-projectile-knockback-design.md)。化龙核心 `master`，对照基线 `21b87bc`。保留原有近战与范围攻击丢失目标保护。

## 环境

- 用 `javap -p -c -l` 筛查传奇怪物 2.2.4 的非渲染类，检查除法、开方、速度写入和伤害来源。下表行号来自发行 JAR。正式服务端和 Gradle 缓存的传奇怪物 SHA-256 一致，均为 `5a659453d7f439f36a1cdf0cb74eb29cfa98d2b6c693424157e2b67ecb16e136`。
- 复制 BeLoong-Server 1.4.1 的 193 个模组、配置和脚本，使用 Java 21、NeoForge 21.1.268。隔离服 `server.properties` 设置 `server-ip=127.0.0.1`、`server-port=0`、`level-type=minecraft:flat`、`level-seed=45512`、`difficulty=hard`。`config/neoforge-server.toml` 保持 `removeErroringEntities=false`。
- 修改前后分别用新世界和相同临时探针运行。只在测试副本内布置实体、调用攻击并采集事件，未修改传奇怪物 JAR。无真人联机或随机 AI 场景验收。

## 投射物

复生骑士 `SoulJavelinEntity.java:151`、堕落圣骑 `SoulTridentEntity.java:150` 均调用 `ModDamageTypes.causeGhostlyDamage`。此前 12 月 27 日的隔离服已复现两种投射物在下表后两种场景的四次崩服，均为 `Ticking entity`，首帧 `ModDamageTypes.java:40`，`caster` 为空。本轮对照核心重跑两组正常场景，修复版重跑全部场景。

让怪物分别用 `shootSoulJavelin` 和 `throwSoulTrident` 向铁傀儡发射，交给游戏处理飞行与碰撞。用 `ProjectileImpactEvent`、`LivingDamageEvent.Post` 和目标最终状态比对。

| 发射者状态 | 修复后两种投射物的结果 |
|---|---|
| 存活 | 伤害归属原怪物，命中结果与对照相同 |
| 飞行一刻后死亡，命中时仍在世界中 | 仍能解析发射者，伤害归属和命中结果与对照相同 |
| 飞行一刻后直接移除 | 正常命中，无伤害责任实体 |
| 飞入停止实体更新的相邻区块，发射者死亡并由游戏移除后恢复区块更新 | 正常命中，无伤害责任实体 |

延迟组从 X=2062 向 X=2070 发射，区块边界为 X=2064。第 107 刻击杀发射者，第 207、387 刻由游戏移除。第 132 到 397 刻两枚投射物的年龄与位置均未改变。第 397 刻恢复区块更新，第 402、404 刻分别命中。八次命中均保留 `legendary_monsters:ghost` 和 `soul_fracture`。伤害事件记录值均为 11，整合包内目标实测生命均从 100 降至 80。复生骑士存活组从 3580 回到 3588，堕落圣骑存活组满血，未单独验证其非满血回血量。

## 击退

对 800 点生命的铁傀儡调用实际攻击方法。攻击者与目标高度差 0.5，逐项设置水平偏移 (1, 0)、(-1, 1)、(0, 0)，攻击返回后立即读取速度、生命与骑乘状态。范围攻击用攻击状态 3、第 20 刻，抓取及直线攻击用状态 17。

| 实体或攻击类 | 发行 JAR 行号 | 分支数 |
|---|---|---:|
| 沙丘哨兵 `BigCannonAttackGoal.performAttack` | 156、167 | 2 |
| 云筑魔像 `launchAOE` 和 `AreaAttack` | 1120、1123、1850 | 3 |
| 霜冻傀儡 `AreaAttack` | 708 | 1 |
| 蔓生巨像 `AreaAttack` | 1088 | 1 |
| 潜影拟态者 `Grab` | 1604 | 1 |
| 湮灭构造体 `Grab`、`PreGrab` 和两种直线攻击 | 5546、5595、5639、5672 | 4 |
| 未注册的旧圣骑类 `PosessedPaladinEntity.AreaAttack` | 1121 | 1 |

旧圣骑类自身缺少同步字段 `Tr` 的初始化，直接实例化失败。仅在测试子类中补齐该字段，调用旧类原方法。正式注册的圣骑使用另一类，不会加载此测试子类。

13 组重合击退在修复前均产生两个水平 `NaN`，修复后均为零。垂直速度、目标生命与骑乘状态逐项相同。26 组正常击退的三轴速度、目标生命及骑乘状态也逐项相同。两次独立服测试均正常退出，修复版持续至第 482 刻，未产生新崩溃报告。两组的 19 条错误日志去掉时间和线程前缀后内容一致。

手动抽查可在测试档执行 `/summon legendary_monsters:cloud_golem ~ ~ ~`、`/summon legendary_monsters:dune_sentinel ~ ~ ~`，以及 `/summon minecraft:iron_golem ~ ~ ~`。用 `/data get entity @e[type=minecraft:iron_golem,limit=1,sort=nearest] Motion` 查看速度。实体碰撞会使水平位置分离，精确重合场景以服务端攻击当刻采样为准。

## 构建与发布边界

- `gradlew.bat build --rerun-tasks --no-build-cache --offline` 成功，60 项测试通过。开发客户端通过临时 Gradle 脚本加入已缓存的 FTB Library 和 FTB Teams Maven 运行依赖，NeoForge 21.1.236 进入标题画面并正常退出。客户端 9 条、独立服 10 条新 Mixin 加载记录，差异为未注册旧类。客户端仍记录资源加载等错误，未发现本次注入失败。
- `build/libs/beloong-1.1.9.jar` 的 SHA-256 为 `de873562afa83a66ce8bb2a1218974ae9d4b1ee575d38fe8422fcd4a1237218d`。逐个比对压缩包条目，服务端测试副本仅额外包含探针。正式构建产物不含探针，未替换正式服或整合包文件。
