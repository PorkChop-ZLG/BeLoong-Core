# 最近新增部分审计（NPC 与商店）

> **现行状态**：第 1–3 条已按文末修订 rev 1 处理，其余各条待裁定。

2026-12-06 · 范围 `d4d5d5b..ffdcf24`（上游 34 个提交，53 个 Java 文件 +3778/−2234）· 以 HEAD `ffdcf24` 为准

**结论**　没有严重问题。安全上没有找到普通玩家或恶意客户端能利用的入口。性能上，每只 NPC 每 tick 的自身开销是常数级；真正会放大的是第 1 条：通关分身只增不减、全是完整 AI 生物。其余都是可选项。以下只是审查建议，源码未改，待逐条裁定。

**方法**　按 AGENTS §八，派了三名独立审查员，切片互不重叠：剧情与 CG 服务端、实体 AI 与命令、对话客户端与商店。用户追加要求后，三人都把 NPC 性能提到与安全同等优先。主审逐条复核了源码和资源，并用 `neoforge-21.1.236-userdev.jar` 的补丁核对了事件语义。三份报告都正常返回，没有静默失败。各条末尾标注：「已复核」= 主审核实过代码证据，「存疑」= 依赖本机没有的原版或第三方源码。

**安全**　三类入口逐项核对过。
- **客户端→服务端载荷**：包括对话回复与取消、表情时长、CG 结束、开场信号和就绪。这些都在主线程处理（`PayloadRegistrar` 默认 `HandlerThread.MAIN`），字段都是定长或有上限。服务端都校验了发送者自己的会话或序号，对话会话只能消费一次。商店 ID 只取自服务端数据，客户端无法开任意店或绕过对白开店。
- **命令**：`/beloong` 整棵树要求 OP2，`mynpc` 只能操作执行者自己的分身。
- **启动重载**：先 `toRealPath`，再校验目录边界和真实拼写，NBT 有 16 MiB 配额，校验失败不会覆盖旧定义。

## 重要

1. **通关分身永久保留，全部叠在同一路线终点，只要附近有人就照跑 AI。** 末的剧情 `keep_after_finish: true`，对账器在线（`NpcStoryHandler.java:511-517`）和离线（`:444-447`）两条分支都保留通关分身。本区间修好了离线误删，所以这条现在真正生效。路线终点固定在 `[0,78,-108]`（`npc_route/mo_route_2.json`），分身数等于通关玩家数，单调增长。每只都是完整的 `PathfinderMob`：有 goal 仲裁，每 tick 还有原版推挤查询，叠在一处时总代价是 O(N²)。这个累积源于设计 D6，需要裁定。修法：分身主人离线或远离时冻结通关分身的 AI，或改成只在主人在线时保留。（已复核；推挤耗时没有 spark 数据，存疑）

## 可选

2. **每次进度判据变化都会扫一遍整张进度缓存。** `NpcStoryHandler.java:120-126` 换成 `AdvancementProgressEvent` 后，入口无条件调用 `NpcDialogueStage.invalidate`，后者在 `NpcDialogueStage.java:130-133` 对整张缓存做 `removeIf(startsWith)`。按补丁 `PlayerAdvancements.java.patch:16`，每次判据授予都会触发这个事件，配方进度也算；大整合包里捡到一种常见材料会一次授予几百个判据。修法：只在进度刚完成或被撤回时失效；或者把缓存改成 `Map<UUID, Map<RL, Cached>>`，失效变成 O(1) 删除。（已复核）
3. **序章自动开场检查从每 20 tick 改成了每 tick。** 在 `NpcPrologueHandler.java:145-158`、`:178-199`，龙宫里每个玩家每 tick 都要做 3 次进度表查询和 1–3 次 `isEarned`。每次 `isEarned` 都要拼一个约 70 字符的字符串缓存键（`NpcDialogueStage.java:90`）。旧版有 `SCAN_INTERVAL_TICKS = 20`，开场延迟本来就以秒计。修法：恢复 20 tick 节流，并按 UUID 错开相位。（已复核）
4. **离线结算每秒对全服待结算表全扫，表只增不减，失败时还会刷日志。** `NpcPrologueHandler.java:153-155` 让所有玩家在同一 tick 调 `settleOfflineExpiry`，它通过 `PendingStoryRevoke.java:282` 的 `entriesFor` 遍历全服 removals。不再上线的玩家的条目永不删除。`revokeStory` 失败时，`NpcStoryHandler.java:802`、`:832` 会每秒对每人打一条 WARN。修法：按玩家 UUID 建索引，只在登录时结算，失败按退避重试。（已复核）
5. **`move` / `tp` 坐标和路线路点都没有范围校验。** 涉及 `NpcCommand.java:70-72`、`:342-355`、`NpcRoute.java:67-72`。`Vec3Argument` 和路点 Codec 接受 `1e400`（解析成 Infinity）或 `y=2e9`。原版地面寻路找落脚点时会逐格扫描，可能让主线程长时间卡住。`tp` 还调了 `npc.getNavigation().stop()`（`:348`），NPC 在乘坐时这会停掉载具的导航（`NpcEntity.java:1672` 的注释自己也写了）。只有 OP 或数据包作者能触发。修法：命令层用 `isInSpawnableBounds` 加世界边界校验，路点拒绝非有限值和超出建筑高度的 Y，删掉多余的 `getNavigation().stop()`。（缺校验已复核；扫描耗时存疑）
6. **每到一个中间路点，NPC 都有 1 tick 没有移动输入。** `NpcEntity.java:1289-1301` 的 `startMove` 先调 `stopOwnMotion`，清掉导航和 `xxa/yya/speed`。新路径要等下一 tick 才下发，所以每个路点处速度骤降到约 55%，2–3 tick 后才恢复。路点密时观感像一顿一顿的。修法：路线续点时不清输入，而是在同一 tick 直接 `navigation.moveTo` 新目标。（代码已复核；观感需实机验收）
7. **`visibleTo` 热路径上有零碎分配。** `NpcEntity.java:1424` 在归属判断之前先查 `NpcStoryLoader`，主人分支每次调用还要拼字符串键。调用量约等于正在移动的玩家数 × 范围内 NPC 数，私有分身让 NPC 数随玩家数增长，玩家聚集时是 O(M²)。M=50 时粗估低于 1 ms/tick。修法：把查表挪到归属判断之后；与第 2、3 条一起改用 record 或两级 Map 作缓存键。（已复核；调用频率按原版行为推断）
8. **白龙没有扩大视锥剔除盒，翅尖会在屏幕边缘突然消失。** `WhiteDragonEntity.java` 没有像 `MoEntity.java:190-192` 那样覆写 `getBoundingBoxForCulling`。按骨骼估算，翅膀横向约 ±1.5 格，而剔除盒只有 ±0.8 格。修法：照末的做法 `inflate(1.0)`。（缺覆写已复核；翼展是近似计算）
9. **白龙 10 根道具骨全程缩放为 0，但每帧照样提交。** idle、walk、run、fly、sit、attack 六条动画都把 Card3、Card4、Cup、Lipstick、Mirror、Plate2、Weapen 系列缩放为 0，约占全模型 19% 的面。修法：在 `WhiteDragonModel.setCustomAnimations` 里对这些骨 `setHidden(true)`。（资源已复核；GeckoLib 是否跳过零缩放骨存疑）
10. **有表情时，动画谓词每帧都在分配对象和查表。** `NpcEntity.java:1894-1929` 每帧调 `EmoteAnimationLookup.find`，再新建 `RawAnimation`；`sit` 这类 LOOP 表情会一直挂着。每只每帧约 3–4 次分配，影响很小。修法：按表情播放序号缓存 `RawAnimation`。（已复核）
11. **会话过期或超出距离时，回复被静默丢弃。** `NpcDialogueReplyPayload.java:71-74` 在 `match` 返回 null 时直接 return，而客户端已经先关了界面（`NpcDialogueScreen.java:319-326`）。挂机超过 60 秒，或 NPC 沿路线走远后再点「打开商店」，玩家什么也看不到。修法：这两种情况也发一条 actionbar 提示（中英键同步）。（已复核）
12. **商店 ID 规范化没有防 null 或非 `IllegalArgumentException` 的异常。** `ShopWorldReload.java:296` 和 `NpcDialogueEntry.java:133` 直接对上游返回值调方法，`ShopWorldReload` 的规范化循环（`:69-76`）还在逐店 try 之外。只有 `ShopRefresh.java:107-112` 防了 null。若上游真会返回 null，前者会让开服事件抛异常，后者会让整轮对话数据重载失败。修法：三处统一捕获 `RuntimeException` 并判 null。（存疑：取决于 ViScriptShop 的实际契约）
13. **序章准备只等落点区块，没等锚点区块。** `NpcPrologueHandler.java:263` 只检查 `landing` 所在区块的实体是否加载。锚点如果在相邻区块且还没加载，就会走兜底：先全维度 `getAllEntities()` 扫一遍（`NpcStoryHandler.java:880`），再把分身生成在玩家身前。修法：等待锚点所在区块，或等落点周围 3×3 区块都加载完。（存疑：锚点在 Lockdown 地图里的实际坐标未取证）

## 已知取舍

- 恶意客户端可以伪造开场信号或提前报告 CG 结束来跳过演出。只影响自己，进度终究会补授，`npc/*` 进度也没有奖励。
- 公共 NPC 上，作弊客户端可以给 LOOP 表情（如终点 `sit`）报一个时长，让姿势被提前清掉。这是已裁定「客户端上报时长」的必然后果，服务端没有动画资源，分不出 LOOP 和一次性表情。
- 补货用系统时钟，时钟回拨会让补货暂停，直到时钟追上记录值。设计 §3.2 写明保留旧值。
- 自动开场失败后会进入 `FAILED_AUTOMATIC_OPENINGS`，直到重登或换维度才会再试，期间没有提示。这是防循环的设计。
- **会影响整合包侧**：`state` 指令把 `flying` 改名为 `fly`，命令解析不再接受旧名，只有读存档时还兼容。整合包的函数或 ChatBox 脚本如果还写着 `state flying`，现在会报错，建议整合包侧全文搜一次。另外，`mynpc` 与 `npc` 共用一套动作，暴露面取决于 ChatBox 配了哪些命令。
- 公共类 `NpcEntity` 引用了客户端类 `NpcAttackAnimationController` 的 `ENTRY_TICKS`。它是编译期常量会被内联，构造调用也有端侧守卫，专用服务端不会崩。如果想更贴合 §七，可以把常量挪到公共类。

## 性能总览（服务端，每只 NPC 每 tick；N 只 NPC，M 名玩家）

| 路径 | 频率与复杂度 |
| --- | --- |
| goal 仲裁 / 路线 goal / 攻击 goal | 每 2 tick 完整仲裁一次；路线运行中每 tick 约 3 次 Map 查找 |
| 注视 goal | 无主 NPC：每 2 tick O(M)；私有分身改成按 UUID 查主人，是 O(1)，比旧版好 |
| A* 寻路 | 不会每 tick 调；只在下目标、切路点、部分路径走完时调；失败间隔 ≥20 tick；节点预算 256 |
| 同步数据 | 没有每 tick 的无条件写入，全部由事件驱动 |
| 对账 / CG / 表情到期 | 每 100 tick O(剧情数 × N)；CG 和表情到期只随活动实例数增长 |
| 序章检查 / 离线结算 | 每 tick O(M_龙宫)（第 3 条）；每 20 tick O(M × R)（第 4 条） |
| 客户端每帧 | 白龙 235 骨 / 4535 面，末 266 骨 / 4873 面，单只约等于 60 多个玩家模型；主导成本是 GeckoLib 的几何提交 |

## 未能验证

- **没有构建证据。** `compileJava --rerun-tasks --no-build-cache` 在依赖解析阶段失败：本云端环境的网络策略拒绝了 cursemaven.com、jitpack.io、maven.ftb.dev、maven.architectury.dev、code.redspace.io（403），不是代码问题。没有跑 `runClient`，也没有 spark 数据，所有耗时都是估算。
- 本机没有原版源码，只有 NeoForge 的 `-sources.jar` 和 userdev 补丁。以下几点按原版行为推断，没有取证：推挤查询、`ChunkMap` 每个移动包都调可见性判定、地面寻路逐格扫描、goal 每 2 tick 仲裁一次。
- GeckoLib、ViScriptShop、LDLib2、FDLib 的 jar 本机都没有：第 9、12 条以及 GeckoLib 每帧分配的估算都没有对照实际字节码。
- 第 1 条在多少通关玩家数时开始明显影响 TPS，需要用 spark 对照，判据是帧时间或 MSPT。

## 修订 rev 1（2026-12-06）：裁定与处理

- **第 1 条**：用户裁定方案 A+，要求不影响剧情推进。已实施为「通关分身休眠」：只冻结已通关、已停下、主人看不见的分身，整段跳过 `aiStep`。正文第 1 条依赖的原版行为现已用原版源码取证：推挤查询在 `aiStep` 中无条件调用（`LivingEntity.java:2848`），不随 AI 关闭而停；耗时仍待 spark。 [设计](../plans/2026-12-06-npc-dormant-double-design.md)
- **第 2 条**：已修复，缓存只在完成状态变化时失效。
- **第 3 条**：已修复，恢复每 20 tick 一次。
- 「未能验证」中的构建一项已解除：新建了放行 Maven 仓库的环境后，基线与改动后的 `compileJava` 都通过，javac 警告 0。实机与 spark 验收仍待完成，清单见 [实施计划](../plans/2026-12-06-npc-dormant-double-plan.md#三实机验收清单)。
