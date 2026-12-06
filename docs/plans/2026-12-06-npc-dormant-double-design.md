# NPC 通关分身休眠与剧情热路径节流设计

状态：已实施，待作者实机验收。对应审计第 1、2、3 条，其余审计项未裁定，不在本轮范围。 [审计报告](../reviews/2026-12-06-recent-npc-shop-audit.md) · [实施计划](2026-12-06-npc-dormant-double-plan.md)

## 决定

2026-12-06 用户裁定：第 1 条用方案 A+（冻结 AI 并跳过推挤查询），并要求不影响剧情推进；第 2 条修复；第 3 条恢复为每 20 tick 一次。被否的替代方案：只冻结 AI（A，留下 O(N²) 推挤查询）、只在主人在线时保留分身（B，主人上线需要重建分身，改动大）、维持现状（C）。冻结范围和判定按主审推荐：只冻结已通关且已停下的分身，判定沿用原版追踪距离，不新增配置项。

## 一、通关分身休眠（第 1 条）

**问题**。末的剧情 `keep_after_finish: true`，通关分身永久保留并停在 `mo_route_2` 终点 `[0,78,-108]`，数量等于通关玩家数。私有分身对非主人不可见（`NpcEntity#visibleTo`），但服务端照常运算：只要有玩家在模拟距离内，每只每 tick 都跑一遍 `LivingEntity#aiStep`。

**原版取证**（`build/review-src/neoforge-21.1.236`）：
- `LivingEntity.java:2767` 的 `serverAiStep` 与 `:2848` 的 `pushEntities()` 都在 `aiStep` 里。推挤查询不受 AI 开关影响。
- `pushEntities` 先按碰撞箱查询实体（`:2895`），过滤条件 `EntitySelector.pushableBy` 在 `:57` 才用 `isPushable()` 排除候选。所以 `isPushable() = false` 只让结果为空，区域扫描照做；N 只叠在一处时合计 O(N²)。
- 追踪：`ChunkMap.java:1331-1335` 按水平距离判断，阈值不超过 `getScaledTrackingDistance(clientTrackingRange × 16)`（`:1348`、`DedicatedServer.java:585` 按 `entity-broadcast-range-percentage` 缩放）。

**做法**。`NpcEntity` 覆写 `aiStep`，休眠时整段跳过；`baseTick` 里的火、虚空、流体状态照常。每 tick 重判，以下三组全部满足才休眠：
1. **剧情已结束**：私有分身且带「通关保留」标记。该标记只由对账器在确认终点进度后写入（`NpcStoryHandler` 在线分支）。
2. **已经停下**：没有移动目标、攻击指令、骑乘关系；路线不存在或已走完（路线名在走完后保留、下标停在终点）；站在地上或处于飞行悬停；不在任何流体中（`isInFluidType()`）。流体推动在 `baseTick` 里每 tick 累加速度（`Entity.java:455`、`:3391`），阻尼与位移却在被跳过的 `travel` 里，休眠会让速度无限累积，主人回来时分身高速滑走（PR #7 Codex 评审发现）；留在流体中照常运算，也保住了「被水流冲走是设计目的」的既有裁定。路线数据缺失属于「挂起」，按保守处理不休眠。必须有这一组，因为通关进度 `npc/2_1` 与第二段路线由同一条 ChatBox 命令下发（`chatbox/dialogues/mo.json:88`），刚通关时分身往往还在路上。
3. **主人看不见**：离线、不在同一维度，或水平距离超出 `getScaledTrackingDistance(clientTrackingRange × 16)`。不再与玩家视距取较小值，所以只会比原版追踪判定更晚休眠。

**不影响剧情的依据**：进行中的分身没有通关标记，永不休眠；走路线中的通关分身不满足第 2 组；对话需要主人在旁，主人在旁时第 3 组不满足；租约、撤回、表情到期由服务端定时处理器执行，不经过 `aiStep`。

**代价**：休眠期间不受重力影响，脚下方块被拆后要等主人回来才下落；判定本身每 tick 一次按 UUID 查表加一次距离比较。仍保留的线性成本是每个移动玩家对它做一次可见性判定（实体还在追踪表里）。

## 二、进度缓存只在完成状态变化时失效（第 2 条）

`NpcStoryHandler#onAdvancementProgress` 原先对每个进度事件都调 `NpcDialogueStage.invalidate`，后者对整张缓存做前缀扫描；该事件对每个判据授予都会发（`PlayerAdvancements.java:178`，含配方进度）。缓存只存「是否完成」，因此改为只在两种情况下失效：授予后刚好完成（复用已有的 `wasJustCompleted`），或撤回后不再完成。我们主动发放或撤回进度后的显式 `invalidate` 调用保持不变。

## 三、自动开场检查恢复 20 tick 节流（第 3 条）

`NpcPrologueHandler#onServerTick` 对未在开场中的玩家，改为每 20 tick（按主世界时间）做一次「离线结算 → 自动开场检查」，两者同一 tick、顺序不变。进行中的开场仍每 tick 推进。这一节流在 `c62f953` 重写开场状态机时被去掉，设计文档中没有需要逐 tick 检查的理由（`docs/NPC系统总设计.md` §十二仍写着每 20 tick 扫一次）。代价：自动开场最多推迟 19 tick。

## 升级必查项

- `LivingEntity#aiStep` 仍包含 `serverAiStep` 与 `pushEntities`，且休眠跳过它不会漏掉新增的必要逻辑。
- `ChunkMap.TrackedEntity#updatePlayer` 的距离口径与 `MinecraftServer#getScaledTrackingDistance` 签名。
- `PlayerAdvancements#award` / `revoke` 中 `AdvancementProgressEvent` 的发出位置。
