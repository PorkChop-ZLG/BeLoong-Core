# 最近新增部分审计（NPC 与商店）

> **现行状态**：第 1–3 条已按修订 rev 1 处理，其余待裁定。正文已按修订 rev 2 压缩成 §八 格式，结论未变。

2026-12-06 · 范围 `d4d5d5b..ffdcf24`（上游 34 个提交，53 个 Java 文件 +3778/−2234）· 行号以 `ffdcf24` 为准

**结论**　没有严重问题。没有普通玩家或恶意客户端能利用的入口。会随人数放大的只有第 1 条，其余都是可选项。

**方法**　三名审查员按「剧情与 CG 服务端 / 实体 AI 与命令 / 对话客户端与商店」分工，NPC 性能与安全同等优先，三份报告都正常返回。主审逐条复核了源码，并用 userdev 补丁核对事件语义。

**安全（已核对，无问题）**
- 客户端→服务端载荷都在主线程处理，字段定长或有上限，都校验发送者自己的会话或序号；商店 ID 只取自服务端数据。
- `/beloong` 整棵树要求 OP2，`mynpc` 只能操作自己的分身。
- 启动重载先 `toRealPath` 再校验目录边界，NBT 有 16 MiB 配额，校验失败不覆盖旧定义。

## 重要

1. 通关分身（`keep_after_finish`）只增不减，全部停在 `mo_route_2` 终点，附近有人就照跑完整 AI 与推挤查询，叠在一处合计 O(N²)。—— `NpcStoryHandler.java:444-447`、`:511-517`
   修法：冻结已通关、主人看不见的分身的 AI（或只在主人在线时保留）。

## 可选

2. 每授予一个进度判据（含配方）都对整张进度缓存做一次前缀扫描。—— `NpcStoryHandler.java:120-126`、`NpcDialogueStage.java:130-133`
   修法：只在完成状态变化时失效。
3. 序章自动开场检查从每 20 tick 变成每 tick，龙宫里每人每 tick 多次查进度并拼缓存键。—— `NpcPrologueHandler.java:145-158`、`:178-199`
   修法：恢复 `SCAN_INTERVAL_TICKS = 20`。
4. 离线结算每秒全扫只增不减的全服待结算表，`revokeStory` 失败时每秒每人刷一条 WARN。—— `NpcPrologueHandler.java:153-155`、`PendingStoryRevoke.java:282`、`NpcStoryHandler.java:802`、`:832`
   修法：按玩家 UUID 建索引，只在登录时结算，失败按退避重试。
5. `move` / `tp` 坐标与路线路点没有范围校验，`1e400` 或 `y=2e9` 可能让地面寻路长时间卡住主线程（仅 OP 或数据包作者能触发）；`tp` 多余的导航停止会停掉载具导航。—— `NpcCommand.java:70-72`、`:342-355`、`NpcRoute.java:67-72`
   修法：命令层校验 `isInSpawnableBounds` 与世界边界、路点拒绝非有限值和越界 Y，并删掉 `NpcCommand.java:348` 的 `getNavigation().stop()`。
6. 每到中间路点，`startMove` 先清空导航与移动输入，新路径下一 tick 才下发，速度骤降到约 55%，路点密时一顿一顿。—— `NpcEntity.java:1289-1301`
   修法：续点时不清输入，同一 tick 直接 `navigation.moveTo` 新目标。
7. `visibleTo` 在归属判断前就查剧情表，主人分支每次还拼字符串键；调用量约为移动玩家数 × 范围内 NPC 数。—— `NpcEntity.java:1424`
   修法：查表挪到归属判断之后，缓存键改用 record。
8. 白龙没有扩大剔除盒（翼展约 ±1.5 格，盒只有 ±0.8 格），翅尖会在屏幕边缘突然消失。—— `WhiteDragonEntity.java`（缺 `getBoundingBoxForCulling`，对照 `MoEntity.java:190-192`）
   修法：照末的做法 `inflate(1.0)`。
9. 白龙 10 根道具骨在六条动画里全程缩放为 0（约占 19% 的面），每帧照样提交。—— `white_dragon.animation.json`、`WhiteDragonModel.java`
   修法：在 `setCustomAnimations` 里对这些骨 `setHidden(true)`。
10. 有表情时，动画谓词每帧查表并新建 `RawAnimation`，`sit` 这类 LOOP 表情会一直挂着。—— `NpcEntity.java:1894-1929`
    修法：按表情播放序号缓存 `RawAnimation`。
11. 会话过期或超距时回复被静默丢弃，客户端却已先关界面，玩家点「打开商店」没有任何反馈。—— `NpcDialogueReplyPayload.java:71-74`、`NpcDialogueScreen.java:319-326`
    修法：这两种情况发一条 actionbar 提示（中英键同步）。
12. 商店 ID 规范化没防 null 和非 `IllegalArgumentException` 的异常，`ShopWorldReload` 的规范化循环还在逐店 try 之外。—— `ShopWorldReload.java:69-76`、`:296`、`NpcDialogueEntry.java:133`
    修法：照 `ShopRefresh.java:107-112`，统一捕获 `RuntimeException` 并判 null。
13. 序章准备只等落点区块；锚点在未加载的相邻区块时会走兜底，先全维度 `getAllEntities()` 再把分身生成在玩家身前。—— `NpcPrologueHandler.java:263`、`NpcStoryHandler.java:880`
    修法：等锚点所在区块（或落点周围 3×3 区块）加载完。

## 已知取舍

- 恶意客户端可以伪造开场信号或提前报 CG 结束来跳过演出：只影响自己，进度终会补授，`npc/*` 进度也没有奖励。
- 公共 NPC 上，作弊客户端可以给 LOOP 表情报短时长让姿势提前清掉：这是已裁定「客户端上报时长」的必然后果。
- 补货用系统时钟，时钟回拨会暂停补货直到追上记录值：设计 §3.2 写明保留旧值。
- 自动开场失败后进入 `FAILED_AUTOMATIC_OPENINGS`，重登或换维度前不再重试、也没有提示：防循环的设计。
- **会影响整合包侧**：`state` 指令的 `flying` 改名为 `fly`，命令不再接受旧名（只有读存档兼容），整合包的函数或 ChatBox 脚本需全文搜一次 `state flying`。
- 公共类 `NpcEntity` 引用客户端类 `NpcAttackAnimationController.ENTRY_TICKS`：编译期常量会被内联，构造调用有端侧守卫，专用服务端不会崩；想更贴合 §七 可把常量挪到公共类。

## 性能总览（服务端，每只 NPC 每 tick；N 只 NPC，M 名玩家）

| 路径 | 频率与复杂度 |
| --- | --- |
| goal 仲裁 / 路线 / 攻击 | 每 2 tick 完整仲裁；路线运行中每 tick 约 3 次 Map 查找 |
| 注视 goal | 无主 NPC 每 2 tick O(M)；私有分身按 UUID 查主人，O(1) |
| A* 寻路 | 只在下目标、切路点、部分路径走完时调；失败间隔 ≥20 tick；节点预算 256 |
| 同步数据 | 全部由事件驱动，没有每 tick 无条件写入 |
| 对账 / CG / 表情到期 | 每 100 tick O(剧情数 × N) |
| 序章检查 / 离线结算 | 每 tick O(M_龙宫)（第 3 条）；每 20 tick O(M × R)（第 4 条） |
| 客户端每帧 | 白龙 235 骨 / 4535 面，末 266 骨 / 4873 面，单只约等于 60 多个玩家模型 |

## 未能验证

- 没有 spark 或 MSPT 数据：第 1、4、5、7 条的耗时与第 7 条「M=50 时低于 1 ms/tick」都是估算。
- 没有跑 `runClient` 或实机：第 6 条的顿挫观感、第 8 条的翼展（按骨骼近似）待实机确认。
- 原版行为中仍未取证的：地面寻路逐格扫描（第 5 条）、goal 每 2 tick 仲裁（性能表）、可见性判定的调用频率（第 7 条）。推挤查询与追踪距离已在 rev 1 取证。
- 未对照 GeckoLib 与 ViScriptShop 的字节码：GeckoLib 是否跳过零缩放骨（第 9 条）、上游是否会返回 null（第 12 条）。
- 第 13 条锚点在 Lockdown 地图里的实际坐标未取证。

## 修订 rev 1（2026-12-06）：裁定与处理

- **第 1 条**：用户裁定方案 A+，要求不影响剧情推进。已实施为「通关分身休眠」：只冻结已通关、已停下、主人看不见的分身，整段跳过 `aiStep`。正文第 1 条依赖的原版行为现已用原版源码取证：推挤查询在 `aiStep` 中无条件调用（`LivingEntity.java:2848`），不随 AI 关闭而停；耗时仍待 spark。 [设计](../plans/2026-12-06-npc-dormant-double-design.md)
- **第 2 条**：已修复，缓存只在完成状态变化时失效。
- **第 3 条**：已修复，恢复每 20 tick 一次。
- 「未能验证」中的构建一项已解除：新建了放行 Maven 仓库的环境后，基线与改动后的 `compileJava` 都通过，javac 警告 0。实机与 spark 验收仍待完成，清单见 [实施计划](../plans/2026-12-06-npc-dormant-double-plan.md#三实机验收清单)。

## 修订 rev 2（2026-12-06）：按 AGENTS §八 压缩格式

用户要求按 §八 改写。每条压缩成「问题 —— `文件:行号`」加一句修法；原先各条末尾的「已复核 / 存疑」标注并入「未能验证」；「未能验证」改为现状，删掉已在 rev 1 解除的构建一项和已取证的原版行为。各条结论、编号与修法方向不变。
