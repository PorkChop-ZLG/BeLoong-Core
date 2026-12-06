# NPC 通关分身休眠与剧情热路径节流实施计划

状态：已实施，编译通过，待作者实机验收。对应设计见 [通关分身休眠与剧情热路径节流](2026-12-06-npc-dormant-double-design.md)。

## 一、改动

1. `entity/NpcEntity.java`：新增 `aiStep` 覆写与 `isDormant` 判定（设计 §一）。
2. `npcstory/NpcStoryHandler.java`：`onAdvancementProgress` 只在完成状态变化时调 `NpcDialogueStage.invalidate`（设计 §二）。
3. `npcstory/NpcPrologueHandler.java`：新增 `SCAN_INTERVAL_TICKS = 20`，离线结算与自动开场检查同 tick 节流（设计 §三）。

未改 Mixin、配置项、语言文件和数据文件。

## 二、证据

在云端环境（Linux）执行：

```
./gradlew createMinecraftArtifacts                                   # 生成并解压原版源码到 build/review-src/
./gradlew compileJava --rerun-tasks --no-build-cache --warning-mode all
```

- 改动前基线：2026-12-06T19:08:45Z–19:09:21Z，`BUILD SUCCESSFUL`，退出码 0，javac 警告 0。
- 改动后：2026-12-06T19:10:28Z–19:10:35Z，`BUILD SUCCESSFUL`，退出码 0，javac 警告 0。`javap` 确认产物含 `NpcEntity#aiStep`、`NpcEntity#isDormant` 与 `NpcPrologueHandler.SCAN_INTERVAL_TICKS = 20`。
- 补入流体条件后（PR #7 Codex 评审）：2026-12-06T20:25:01Z–20:25:30Z，`BUILD SUCCESSFUL`，退出码 0，javac 警告 0。
- 合并上游 `ccd7a1b`（1.1.1：龙之生存与 GeckoLib 升级）后完整构建 `./gradlew build --rerun-tasks --no-build-cache --warning-mode all`：2026-12-06T20:32:35Z–20:32:45Z，`BUILD SUCCESSFUL`，退出码 0，javac 警告 0；产物 `build/libs/beloong-1.1.1.jar`，`javap` 确认含上述成员，jar 内无 `*_test` / 探针条目。
- 各次构建日志里都有 `build.gradle:300-301` 的两条 Gradle DSL 弃用提示，是原有内容，不属于 javac 警告。
- 未运行 `runClient` / `runServer`，未做 spark 对照。

## 三、实机验收清单

| 编号 | 场景 | 期望 | 判据 |
| --- | --- | --- | --- |
| 1 | 玩家 A 完成末的剧情，看着末走完第二段路线并坐下 | 路线、终点坐下与对话与之前一致 | 走完全程，终点 `sit`，可正常对话 |
| 2 | 玩家 A 在末走第二段路线途中离开（下线或远离） | 末继续走完路线（未满足「已停下」，不休眠） | A 回来时末在终点坐着 |
| 3 | 末已在终点坐下，A 下线，B 进入龙宫终点附近 | 服务端不再运算 A 的末 | 开调试视角（`/beloong npcdebug`）的 OP 看到它静止不动；`/data get entity` 位置不变 |
| 4 | A 重新上线并走到终点 | 末恢复正常：看向 A、可对话 | 进入追踪距离后立即可交互 |
| 5 | 未通关玩家 C 的剧情进行中，C 下线 | C 的分身照旧运行，租约与撤回行为不变 | 与改动前一致 |
| 6 | 龙宫附近堆多只通关分身（可用多个测试账号或临时数据），用 spark 对比改动前后 | 有人在附近时 MSPT 下降 | 判据是 MSPT，不用 CPU 采样百分比推断 |
| 7 | 首次进入龙宫的新玩家 | 序章自动开场照常，最多晚约 1 秒 | CG 正常播放，开场进度正常授予 |
| 8 | 大量授予配方进度（如 `/recipe give @s *`）时观察 MSPT | 不再出现尖峰；NPC 对话的进度判定仍即时 | 完成 NPC 进度后对话选项立即刷新 |
| 9 | 末在终点坐下后，在它脚下放流动水，主人离开到追踪距离外几分钟再回来 | 分身留在流体中时照常运算、被水流带走，不会在主人回来时突然高速滑走 | 主人回来时位置与速度连续 |

旋钮：第 1 条的休眠距离不是常量，取实体追踪距离（`clientTrackingRange = 10`，即 160 格，乘服务器广播比例）；第 3 条的节流是 `NpcPrologueHandler.SCAN_INTERVAL_TICKS`，调小则开场更及时、开销更高。
