# 传奇怪物攻击目标丢失保护实施与验证

2026-12-27 在化龙核心 `master` 完成。相关设计见[攻击目标丢失保护](2026-12-27-legendary-monsters-target-guard-design.md)。

## 排查范围

用 `javap -p -c -l` 检查传奇怪物 2.2.4 实际字节码，筛查返回 LivingEntity 的 682 处 `getTarget()` 调用，结合参考源码复核直接解引用、局部变量和攻击结算后重新取目标的情况。下表行号取自发行 JAR。未逐一模拟所有 AI 状态及其他模组的事件干预。

## 独立服对照

用 BeLoong-Server 1.4.1 热修复版的隔离副本，Java 21、NeoForge 21.1.268、铁魔法 3.16.3。独立新档的 `server.properties` 设置 `server-ip=127.0.0.1`、`server-port=0`、`difficulty=hard`、`level-type=minecraft:flat`。原版和修复版核心分别运行相同的临时测试探针。

1. 在 `ServerStartedEvent` 创建真实怪物与 1 点生命的 `RootEntity`。按铁魔法 `RootSpell` 设置被困目标并调用 `startRiding(root, true)`。直接将怪物攻击目标设为根须，省去等待随机选敌。
2. 调用对应攻击目标类的 `performAttack(root)`，保留真实伤害、根须死亡、解除骑乘及清空仇恨的调用链。捕获异常记录首帧，以便在一次启动中完成全部场景。另用普通牛做有目标和无目标对照。
3. 对两个范围攻击方法分别在无目标和有主目标时直接调用，放一头牛观察旁侧伤害与效果。后两种怪物未发现自然调用点。

| 对象与位置 | 修复前 | 修复后 |
|---|---|---|
| 沙丘哨兵 BigCannonAttackGoal 第 182 行 | 击破根须、已丢失目标均抛出空指针 | 均正常返回，根须死亡、解除骑乘、仇恨清空 |
| 紫颂灵 ChoruslingAttackGoal 第 97 行 | 同上 | 同上，无目标时不附加感染 |
| 蔓生巨像 Overgrown_colossusEntity 第 133 行 | 无目标时空指针 | 跳过本次范围攻击 |
| 凋零恶煞 Withered_AbominationEntity 第 144 行 | 无目标时空指针 | 跳过本次范围攻击 |

修复前 6 组异常，修复后 10 组均通过。4 组有目标对照结果相同。牛受沙丘哨兵攻击后生命从 10 降至 0，紫颂灵从 10 打至 5 并附加 60 tick 感染。蔓生巨像与凋零恶煞分别施加 40 tick 中毒、30 tick 凋零，主目标均被排除。两次独立服退出码均为 0，均有 17 条无关错误日志。警告从 413 条增至 414 条，多出的一条为停服时 spark 请求世界信息被拒绝。

手动复核可在测试世界执行 `/summon legendary_monsters:dune_sentinel ~ ~ ~` 或 `/summon legendary_monsters:chorusling ~ ~ ~`，以纠缠根须束缚后等待怪物攻击根须。观察根须解除、服务器继续运行且无对应空指针。随机选敌和根须血量会影响触发概率。本次未进行真人联机复现。

## 构建与客户端

- 22:12 执行 `.\gradlew.bat build --rerun-tasks --no-build-cache --offline`，退出码 0，60 项测试通过，编译警告 0，保留已有弃用 API 提示。
- 22:14–22:15 执行 `runClient --offline --no-configuration-cache`，临时探针确认 NeoForge 21.1.236 开发客户端进入标题画面后自动退出，Gradle 构建成功。客户端日志有 378 条警告和 403 条错误，主要是 FTB 图标及资源加载，未发现这两项 Mixin 的错误。开发客户端与独立服均有四条对应的 `Mixing` 记录。
- `build/libs/beloong-1.1.9.jar` 的 SHA-256 为 `b6ea1a329f87bc7255cc8900e92eb0e0da5cbf1d7e7c011e77b34131021cd262`。逐项比对独立服测试副本，仅副本额外带有测试探针。构建产物无探针，未替换正式实例。
