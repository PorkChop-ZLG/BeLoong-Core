# 序章开场等待玩家操作与旁路统一回流设计

> 状态：**设计稿，待确认**
> 适用分支：`NPC`（工作目录 `D:\Minecraft\BeLoong-Core-NPC`，仅改模组侧，不改整合包侧与第三方参考源码）
> 裁定摘要：用户确认 **1A + 2A + 3B**（不新增网络包、不新增配置项、保持超时锚点重开不变）

---

## 1. 目标与核心决策

| 编号 | 决策项 | 最终方案 |
| --- | --- | --- |
| D1 | 触发动作范围（**1A**） | 在实机游玩态下，检测到玩家发生**任一主动操作**即刻开场：视角转动（`yaw` 或 `pitch` 变化 `> 3°`）、水平移动（`> 0.1` 格）、主动上升/跳跃（`> 0.1` 格，忽略重力自然微降）、潜行键状态变化。 |
| D2 | `prologueDelaySeconds` 定位（**2A**） | 保留在**开始监听玩家操作之前**作为就绪后缓冲期；进入监听态并记录静止基线后，一旦玩家产生 1A 操作，**0 秒立即**触发开场 CG，避免走出多格后再被拉回入口的割裂感。 |
| D3 | 旁路模式统一回流（**3B**） | 无论是通过指令/数据包**授予** `beloong:npc/root`（在无有效轮次且未获 `1_0`/`2_1` 时），还是手动**撤回** `beloong:npc/root`，均**不再跳过开场 CG**，而是统一回归主开场流程（短防抖缓冲 → 记录静止基线 → 等待玩家操作 → 传送入口 → 生成分身 → 播放 `mo_entrance` CG → 授予 `beloong:npc/1_0`）。 |
| D4 | 超时撤回锚点重开 | **保持不变**：租约到期撤回后写入 `PendingStoryRevoke.waiting`，不自动触发开场；龙宫公共锚点“末”对玩家可见，主手右键即视为明确操作，**立即**重开序章 CG（无需再等移动/转头）。 |
| D5 | 协议与配置约束 | **不新增网络包、不新增配置项、不挂底层 GLFW 键鼠钩子**；复用现有 `NpcClientReadyPayload` 并升级客户端就绪判据（无加载界面 + 无任何 UI `screen == null` + 窗口聚焦），兼容切维度、输入法与手柄。 |

---

## 2. 修改后的完整开场流程图

```mermaid
flowchart TD
    E1["入口 1：首次进入 / 跨维进入龙宫（无 root 与 2_1，非 waiting）"]
    E2["入口 2：指令或数据包授予 beloong:npc/root（无轮次且未获 1_0/2_1）"]
    E3["入口 3：手动撤回 beloong:npc/root（清除旧轮次与残留旧分身）"]
    E4["入口 4：租约超时撤回后（PendingStoryRevoke.waiting = true）"]

    E1 --> C1["客户端就绪门禁：无加载界面 + screen==null + 窗口聚焦，连续 20 tick 上报就绪"]
    C1 -->|"已上报就绪"| W1["服务端就绪缓冲：等待 prologueDelaySeconds（默认 3s）"]
    C1 -->|"始终未上报（兜底）"| W2["服务端兜底宽限：等待 delay + readyFallbackGraceSeconds（默认 63s，绝不趁挂机强播）"]

    E2 -->|"不提前建分身，清 waiting 并重设监听"| M1{"玩家当前是否在龙宫？"}
    E3 -->|"清旧轮次/旧分身/失败标记，重设监听"| M1
    M1 -->|"在龙宫"| W3["指令后防抖缓冲：等待 max(10 tick, prologueDelaySeconds)，避开关聊天栏瞬间"]
    M1 -->|"在龙宫外"| E1

    W1 --> B["记录静止基线 InputBaseline（pos / minY / yRot / xRot / shifting），进入等待玩家操作"]
    W2 --> B
    W3 --> B

    B --> D{"每 tick 检测 1A 实机操作：水平位移 > 0.1 格 / 向上跃升 > 0.1 格 / 潜行变化 / 视角变化 > 3°？"}
    D -->|"否（含 ESC、聊天、背包、切屏挂机；重力微降同步下调 minY）"| D
    D -->|"是（0 秒立即触发）"| O["beginOpening：传送至龙宫入口（朝北 180°）"]

    E4 --> R1["龙宫公共锚点「末」对玩家可见（不自动开场）"]
    R1 -->|"玩家主手右键锚点"| O

    O --> P1["tickOpening：区块实体加载后生成隐藏私有分身，发 NpcOpeningPreparePayload"]
    P1 --> P2["客户端确认分身加载 → 服务端下发 mo_entrance CG"]
    P2 --> P3["客户端确认 FDLib 接管镜头 → 登记本轮分身 + 幂等授予 root + 清 waiting"]
    P3 --> P4["mo_entrance CG 播完（或断线兜底）→ 授予 beloong:npc/1_0，解锁第一段对话"]
```

---

## 3. 逐模块详细设计

### 3.1 客户端就绪门禁升级：`NpcClientSyncHandler`

改动文件：[NpcClientSyncHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/client/NpcClientSyncHandler.java)

1. **新增无界面 + 窗口聚焦判定**（仅用于首次/切维就绪上报，不收紧 `Opening#reportIfReady`）：
   ```java
   private static boolean isReadyForPrologue(Minecraft minecraft) {
       return !isLoadingLevel(minecraft)
               && minecraft.screen == null
               && minecraft.isWindowActive()
               && minecraft.player != null
               && minecraft.player.isAlive();
   }
   ```
   - 玩家在选龙界面、ESC 暂停、背包、聊天栏、或切出窗口（`!isWindowActive()`）期间，`readyStreak` 归零，不会提前上报就绪。
2. **切维度时重置就绪上报状态**：
   - 新增字段 `private static ClientLevel lastReportedLevel;`（在 `clearConnection()` 中置 `null`）。
   - 在 `onClientTick` 中检测 `minecraft.level != lastReportedLevel` 时，重置 `lastReportedLevel = minecraft.level; readyStreak = 0; readyReported = false;`。
   - 原因：如果玩家先在主世界游玩数分钟再经传送门进入龙宫，主世界曾上报过 `NpcClientReadyPayload`；重置后进入龙宫也会重新等龙宫区块与界面稳定 20 tick，避免在跨维加载黑屏期间提前录基线或误判。

---

### 3.2 服务端静止基线与输入检测：`NpcPrologueHandler`

改动文件：[NpcPrologueHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java)

1. **客户端就绪时刻与入维时刻**：
   - `CLIENT_READY_AT`（`Map<UUID, Long>`）：记录本维度内收到 `NpcClientReadyPayload` 的时刻；`markClientReady(player)` 改为写入当前 `clock(player)`（不再受旧维度残留阻止，通过 `onPlayerChangedDimension` 清理后 `putIfAbsent` 即可）。
   - `DIMENSION_ENTERED_AT`（`Map<UUID, Long>`）：在 `onPlayerLoggedIn` 和 `onPlayerChangedDimension` 中记录 `clock(player)`，用于计算兜底宽限 `clock(player) - enteredAt >= delay + fallbackGrace`——修复旧代码用 `player.tickCount` 导致“主世界玩了 10 分钟再进龙宫时兜底宽限立即可用”的隐患。
2. **指令后防抖重装时刻 `MANUAL_REARM_AT`**（`Map<UUID, Long>`）：
   - 对外（包级可见）提供 `static void armAfterManualRootChange(ServerPlayer player)`：
     - 从 `FAILED_AUTOMATIC_OPENINGS`、`INPUT_BASELINES` 中移除该玩家；
     - 计算 `int delayTicks = Math.max(MANUAL_REARM_MIN_TICKS, Config.NpcStory.prologueDelaySeconds.get() * 20);`（`MANUAL_REARM_MIN_TICKS = 10` = 0.5 秒，即使配置把 `prologueDelaySeconds` 调成 `0`，也保证避开关闭聊天栏的那几 tick）；
     - 若玩家当前已在龙宫，写入 `MANUAL_REARM_AT.put(player.getUUID(), clock(player) + delayTicks)`；若在龙宫外则清掉 `MANUAL_REARM_AT`（待进入龙宫后自然走常规切维就绪流程）。
3. **静止基线类 `InputBaseline`**（静态内部类，单次操作检测 O(1)）：
   - 常量：
     - `HORIZONTAL_MOVE_THRESHOLD_SQR = 0.1D * 0.1D`（水平位移 `> 0.1` 格）
     - `VERTICAL_JUMP_THRESHOLD = 0.1D`（向上位移 `> 0.1` 格）
     - `LOOK_THRESHOLD_DEG = 3.0F`（偏航或俯仰变化 `> 3°`，`yaw` 用 `Mth.wrapDegrees` 处理 `±180°` 接缝）
   - 字段：`ServerLevel level; double x; double minY; double z; float yRot; float xRot; boolean shifting;`
   - `boolean hasPlayerInput(ServerPlayer player)`：
     - 若 `player.getY() < this.minY`，同步下调 `this.minY = player.getY()`（**过滤重力自然下落/贴地微降**，同时保证落地后真跳跃一定触发 `player.getY() - this.minY > 0.1`）；
     - 任一满足即返回 `true`：
       1. `(player.getX() - x)² + (player.getZ() - z)² > HORIZONTAL_MOVE_THRESHOLD_SQR`
       2. `player.getY() - this.minY > VERTICAL_JUMP_THRESHOLD`
       3. `player.isShiftKeyDown() != this.shifting`
       4. `Math.abs(Mth.wrapDegrees(player.getYRot() - this.yRot)) > LOOK_THRESHOLD_DEG`
       5. `Math.abs(player.getXRot() - this.xRot) > LOOK_THRESHOLD_DEG`
4. **`checkAutomaticOpening(ServerPlayer player)` 状态转移**：
   - 步骤 1（资格与早退）：
     - 若 `story == null || !isInStoryDimension(player, story) || !canOpen(player)`：清 `INPUT_BASELINES` 后返回（例如玩家死亡/切旁观/骑乘时不保留过期基线）。
     - 若 `!hasAdvancements(player, story)`：返回。
     - 若 `isEarned(story.endAdvancement())`：清 `INPUT_BASELINES` 与 `MANUAL_REARM_AT` 后返回（整条剧情已通关）。
     - 若 `isEarned(story.startAdvancement())`：
       - 若 `isEarned(ENTRANCE_DONE)`：清 `INPUT_BASELINES` 与 `MANUAL_REARM_AT` 后返回（开场已完成，含 `/advancement grant everything` 情形，绝不重播）。
       - 若 `PendingStoryRevoke.current(player.server, player.getUUID(), ModEntities.MO.get()) != null`：
         - **强杀崩溃恢复路径**（本轮已正式提交、分身已在世界中，仅缺 `1_0`）：若 `!CgCompletionHandler.hasPending(player, ENTRANCE_DONE)` 则自动补授 `ENTRANCE_DONE`；清 `INPUT_BASELINES` 后返回。
       - 否则（`isEarned(root) && !isEarned(1_0) && round == null`，即指令/数据包外部授予 `root`）：**不提前返回，继续走下方步骤 2–3（回归主开场流程）**。
     - 若 `!isEarned(story.startAdvancement())`（新玩家，或手动 `revoke only/from beloong:npc/root`）：继续走下方步骤 2–3。
     - 若 `FAILED_AUTOMATIC_OPENINGS.contains(uuid) || PendingStoryRevoke.isWaiting(player, MO) || CgCompletionHandler.isPlaying(player)`：清 `INPUT_BASELINES` 后返回。
   - 步骤 2（就绪 + 缓冲门禁，**2A**）：
     - `Long manualRearmAt = MANUAL_REARM_AT.get(uuid);`
     - 若 `manualRearmAt != null`：未到 `clock(player) >= manualRearmAt` 直接返回。
     - 否则：
       - `Long readyAt = CLIENT_READY_AT.get(uuid);`
       - `long enteredAt = DIMENSION_ENTERED_AT.computeIfAbsent(uuid, k -> clock(player));`
       - 若 `readyAt == null`：未到 `clock(player) - enteredAt >= delay + fallbackGrace` 返回。
       - 否则：未到 `clock(player) - readyAt >= delay` 返回。
   - 步骤 3（静止基线与操作监听，**1A**）：
     - 取 `InputBaseline baseline = INPUT_BASELINES.get(uuid);`
     - 若 `baseline == null || baseline.level != player.serverLevel()`：
       - 采集 `INPUT_BASELINES.put(uuid, InputBaseline.capture(player))`；
       - 若 `manualRearmAt == null && readyAt == null`，记录一次性英文 WARN（与原有兜底日志口径一致，并说明进入等待玩家操作态）；
       - 返回（下一 tick 起开始比对）。
     - 若 `!baseline.hasPlayerInput(player)`：返回（继续等待，不阻塞任何游戏逻辑）。
     - **检测到玩家操作**：
       - 清除 `INPUT_BASELINES.remove(uuid)` 与 `MANUAL_REARM_AT.remove(uuid)`；
       - **立即**调用 `beginOpening(player, story, false)`；失败则加入 `FAILED_AUTOMATIC_OPENINGS`。
5. **事件清理不变量**：
   - `onPlayerLoggedIn`：调用 `resetPlayer(uuid)` 后写入 `DIMENSION_ENTERED_AT.put(uuid, clock(player))`。
   - `onPlayerLoggedOut`：`resetPlayer(uuid)` 清理 `OPENINGS`、`CLIENT_READY_AT`、`DIMENSION_ENTERED_AT`、`MANUAL_REARM_AT`、`INPUT_BASELINES`、`FAILED_AUTOMATIC_OPENINGS`。
   - `onPlayerChangedDimension`：清理 `CLIENT_READY_AT`、`INPUT_BASELINES`、`FAILED_AUTOMATIC_OPENINGS`、`MANUAL_REARM_AT`，写入新的 `DIMENSION_ENTERED_AT.put(uuid, clock(player))`；若有进行中 `Opening` 且维度变更，按原逻辑 `abort`。
   - `onServerStopped`：清空全部 6 个静态容器。
   - `tryRestart`（超时后右键锚点）：清理 `INPUT_BASELINES`、`MANUAL_REARM_AT`，直接调用 `beginOpening(player, story, true)`（保持即点即开）。

---

### 3.3 旁路统一回流：`NpcStoryHandler`

改动文件：[NpcStoryHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java)

在 `onAdvancementProgress(AdvancementEvent.AdvancementProgressEvent event)` 中，针对 `NpcPrologueHandler.requiresOpeningCg(type)`（当前即 `ModEntities.MO`）做两处精确分流，**对其他无开场 CG 的未来 NPC 剧情零影响**：

1. **手动撤回 `startAdvancement`（`REVOKE` 分支，约 129–143 行）**：
   - 当 `!REVOKING.contains(storyOwner(player, type))` 且 `story.startAdvancement().equals(changed)` 且 `!event.getAdvancementProgress().isDone()`：
     - 保留既有 `PendingStoryRevoke.clearRound(player, type)`；
     - 若 `NpcPrologueHandler.requiresOpeningCg(type)`：
       - 若玩家已有未在准备态的旧分身留在宿主维度，立即清理这些无轮次旧分身（避免等 5 秒对账周期时新旧分身并存）；
       - 清除 `PendingStoryRevoke.clearWaiting(player, type)`（若此前处于超时等待状态，手动撤回后回归主流程）；
       - 调用 `NpcPrologueHandler.armAfterManualRootChange(player)`。
   - 注意：系统自身因超时调用 `revokeStory` 时 `REVOKING` 集合含当前 `storyOwner`，不会进入此分支 ⇒ **超时撤回仍正常走 `waiting` 锚点重开，不受影响**。

2. **外部授予 `startAdvancement`（`GRANT` 分支，约 168–180 行）**：
   - 当 `start && !NpcDialogueStage.isEarned(player, story.endAdvancement())`：
     - 若 `NpcPrologueHandler.requiresOpeningCg(type)`：
       - 若 `PendingStoryRevoke.current(player.server, player.getUUID(), type) != null`：这是 `NpcPrologueHandler#onOpeningSignal` 自己提交开场时触发的授予，直接跳过（无需任何操作）。
       - 否则（管理员/数据包外部执行 `/advancement grant ... only beloong:npc/root`）：
         - **不调用 `ensureStartedActor`、也不调用 `deferCreation`**（避免跳过 CG 提前生成分身）；
         - 若 `!NpcDialogueStage.isEarned(player, NpcPrologueHandler.ENTRANCE_DONE)`：
           - 调用 `PendingStoryRevoke.clearWaiting(player, type)` 与 `PendingStoryRevoke.clearDeferred(player, type)`；
           - 调用 `NpcPrologueHandler.armAfterManualRootChange(player)`，回归方式 1 等待玩家操作后播放开场 CG。
     - 若 `!NpcPrologueHandler.requiresOpeningCg(type)`：完全保留原逻辑（宿主持有则 `ensureStartedActor`，宿主外则 `deferCreation`）。

---

## 4. 边界与异常场景核验

| 场景 | 预期行为 |
| --- | --- |
| 新玩家建档进龙宫后离开电脑 / Alt-Tab 切出 5 分钟 | 未上报就绪（或 63 秒兜底后仅记录基线），玩家无位移/无转头，**全程不播 CG**；玩家回到游戏一转视角或一迈步，**0 秒立即黑屏开场**。 |
| 玩家进龙宫后先开 ESC / 背包 / 聊天栏 / 整合包弹窗 | `screen != null` 不上报就绪；即便兜底已过，开 UI 时视角与位置静止，**绝不误触**；关掉 UI 动一下即开场。 |
| 玩家出生点悬空 0.2 格自然下落贴地 | `InputBaseline` 对 `player.getY() < minY` 只下调 `minY` 不触发；落地后不动不触发，真正起跳/走路/转头才触发。 |
| 玩家从主世界玩 10 分钟后通过传送门进龙宫 | `NpcClientSyncHandler` 切维重置就绪态、`NpcPrologueHandler` 切维重置 `CLIENT_READY_AT` 与 `DIMENSION_ENTERED_AT`，不会在跨维加载画面中提前触发。 |
| 管理员在龙宫内执行 `/advancement grant @s only beloong:npc/root` | 不提前建分身、不补 `1_0`，经短防抖后进入等待玩家操作；玩家关聊天栏后转头/移动即播放 `mo_entrance` CG 并在提交时登记分身、播完授 `1_0`。 |
| 管理员在龙宫外执行 `/advancement grant @s only beloong:npc/root` | 不建分身也不延迟建分身；玩家后续进入龙宫后自动走方式 1（就绪 → 等操作 → 播 CG）。 |
| 管理员在龙宫内执行 `/advancement revoke @s from beloong:npc/root` | 清理旧轮次与旧分身，经短防抖后进入等待玩家操作；不会在敲完回车的当帧顶着聊天栏黑屏，玩家关聊天栏后一动即重新播 CG。 |
| 管理员执行 `/advancement grant @s everything`（一次性全授予） | 同 tick 内 `root`、`1_0`、`2_1` 均被授予；下一服务端 tick `checkAutomaticOpening` 见已获 `1_0`/`2_1` 直接清除等待态，不误播 CG。 |
| 租约到期超时撤回后重登/留在龙宫 | `REVOKING` 保护使之不走手动撤回分支；写入 `waiting`，公共锚点可见，右键锚点**立即**重开 CG，不二次等移动。 |
| 服务器在 CG 播放中途硬崩溃重启 | `PendingStoryRevoke.current != null` 区分于外部 `grant root`，重登后按原自愈逻辑直接补授 `beloong:npc/1_0`，不重播 CG、不产生双分身。 |

---

## 5. 预计改动文件清单（实施阶段）

仅需修改以下 **3 个 Java 文件**（无新建类、无新网络包、无新配置项、无资源/Mixin 改动）：

1. 修改：[NpcClientSyncHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/client/NpcClientSyncHandler.java)（就绪判据补 `screen == null && isWindowActive()`、切维重置就绪态）
2. 修改：[NpcPrologueHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java)（新增 `InputBaseline`、`DIMENSION_ENTERED_AT`、`MANUAL_REARM_AT`、`armAfterManualRootChange` 及 1A+2A+3B 状态流转）
3. 修改：[NpcStoryHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java)（`requiresOpeningCg` 的 `root` 外部授予/手动撤回统一回流到 `NpcPrologueHandler`）
