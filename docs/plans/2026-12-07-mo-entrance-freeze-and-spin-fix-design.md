# 末的登场 CG 静帧开场、黑场收尾切换与多圈旋转抽搐修复设计

> 状态：**设计稿，待确认**
> 适用分支：`NPC`（工作目录 `D:\Minecraft\BeLoong-Core-NPC`，仅改模组侧，不改整合包侧与第三方参考源码）
> 关系说明：本设计取代 [2026-12-06-cg-fade-and-ds-cutscene-head-design.md](2026-12-06-cg-fade-and-ds-cutscene-head-design.md) 中关于 `MoEntrance` 镜头/黑场/动画触发编排的全部章节（§3.1–§3.2 与 §5.1）；该文档中任务 1 的隐身总时长自动派生（§3.3）与任务 2 的 `CompatDisplayNeckMixin`（§4）保持不变。

---

## 1. 目标与核心诉求

本次设计同时解决三个问题：

| 编号 | 问题 / 需求 | 最终目标 |
| --- | --- | --- |
| G1 | 开场割裂与 5 tick 弹射错位 | 0 tick 起直接全黑 1.0 秒；全黑中末以 `descend` **第 0 帧静止姿态**现身（`transitionLength = 0`，不再露出 `idle`）；黑场用 1.0 秒变透明，期间末持续定格在第 0 帧、机位极轻慢推（`8.6 → 8.0` 格）；过渡结束后零过渡直接开播 `descend`，彻底消除“地面弹射上天”与下坠推近段 5 tick 滞后出画。 |
| G2 | 结尾切回 `idle`“露馅” | `descend` 120 tick 完整播完后，**保持最后一帧静止进入结尾黑场**（渐黑 1.0 秒）；等画面达到 100% 全黑后，在黑场遮罩内将 `descend` 切回 `idle` 并归还玩家镜头，再保持片刻纯黑后渐亮回实机，确保玩家完全看不到姿态切换。 |
| G3 | 历史遗留：结束回 `idle` 疯狂转圈 | 从根因修复 GeckoLib 骨骼多圈旋转插值问题：无论在 CG 还是手动 `/beloong npc play descend` 下，从 `descend` 切回 `idle`（以及未来任意 NPC 多圈动画切姿态）均沿最短角度平滑过渡，不再倒转多圈。 |

**明确不在本次范围**：
- 不修改 2.2 MB 动画资产 `mo.extra.animation.json`。
- 不新增配置项、语言键、网络包或 NBT 持久化字段。
- 不修改 FDLib / GeckoLib 第三方源码，不新增 GeckoLib / FDLib Mixin。

---

## 2. 源码与数据级根因核验

### 2.1 为什么 `descend` 结束后切回 `idle` 会疯狂转圈

实测 `src/main/resources/assets/beloong/animations/mo.extra.animation.json` 中 `descend` 末帧（`t = 5.6267s`），共有 **12 根骨骼**累积了超过 `180°` 的多圈欧拉角：

| 骨骼 | 末帧旋转（度） | 相对 `idle`（`0°`）的多余整圈 |
| --- | --- | --- |
| `AllBody` | `[-1080.81, -18.36, -709.94]` | X 轴 **-3 圈**、Z 轴 **-2 圈** |
| `Weapen` | `[-539.15, -132.26, 178.72]` | X 轴 **-1.5 圈** |
| `RightHand` | `[359.41, 372.01, 362.89]` | X/Y/Z 各 **+1 圈** |
| `LeftHand` | `[538.39, 159.02, -131.47]` | X 轴 **+1.5 圈** |
| `LeftArm` | `[-16.53, 7.05, -374.72]` | Z 轴 **-1 圈** |
| `RightLeg` | `[7.87, 387.72, -5.86]` | Y 轴 **+1 圈** |
| 其余 6 根（头发/披风/裙甲/左腿） | `±175° ~ ±362°` | `±1 圈` 或跨 `±180°` 边界 |

对照 GeckoLib 源码（`D:\Minecraft\开源模组参考文件\Geckolib`）：
- `AnimationController.java:540-545` 与 `BoneAnimationQueue.java:185-189`：动画切换进入 `State.TRANSITIONING` 时，直接以 `startValue = startSnapshot.getRot*() - initialSnapshot.getRot*()`、`endValue = nextPoint.animationStartValue()` 构造 `AnimationPoint`（`keyFrame == null`），**不做 `2π` 模归一化**。
- `NpcEntity` 的 `"main"` 控制器过渡时长为 5 tick（0.25 秒）⇒ GeckoLib 将 `-1080.8° → 0°` 与 `-709.9° → 0°` 在 0.25 秒内硬插值拧回，表现为人物和武器高速自转数圈。

### 2.2 为什么此前开场会出现“地面弹射上天 + 推近段出画 70°”

- `AnimationController.java:466-470, 504-561`：`transitionLength = 5` 时，切到 `descend` 的前 5 tick 处于 `State.TRANSITIONING`（`ANIM_TIME` 恒为 0），先用 5 tick 把骨骼从 `idle` 地面快照线性插值到 `descend[0]`（高空 `9.43m`），第 5 tick 才 `shouldResetTick = true` 进入 `State.RUNNING` 从 `0.00s` 开播。
- 结果：`descend` 整体滞后相机 5 tick；相机在 `animTick = 44 → 50` 提前推近拉平时，末实际还在 `14.7m → 10.1m` 高空，偏移达 `+54° ~ +70°`（超出默认 FOV 70 半角 `35°`）。
- 对照 `EasingType.java:84-86`：`if (animationPoint.currentTick() >= animationPoint.transitionLength()) return (float) animationPoint.animationEndValue();` ⇒ **`transitionLength == 0` 不会触发 `0/0` NaN，首帧即直接落到目标帧 `0.00s`**。

### 2.3 为什么此前无法把 `descend` 最后一帧保持到结尾黑场

- [NpcEntity.java:1924-1929](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1924-L1929) 已返回 `RawAnimation.begin().thenPlayAndHold(name)`，但第 1924 行在 `this.tickCount - this.emoteStartTick >= playbackTicks` 时立即设 `emoteDone = true` 返回 `null`，强行在 120 tick 结束时切回了 `idle`。
- 若 CG 播放期间跳过客户端本地超时切回，GeckoLib 的 `thenPlayAndHold` 会天然把末定格在 `descend` 最后一帧，直到服务端在结尾全黑期间显式 `clearEmote()`。

### 2.4 FDLib 0 tick 全黑 1 秒 + 消退 1 秒的防闪烁机制

- 已核实 `FDLib` `ScreenEffect.java:36-54`：`inTime == 0 && stayTime > 0` 时，`isStayTime(0)` 写了 `time > 0`（上游缺陷），会导致第 0 tick（50 ms）`alpha = 0` 漏闪未黑画面；而 `inTime == 0 && stayTime == 0 && outTime > 0` 走 `isOutTime(0)` 的 `time >= 0`，第 0 帧即 `alpha = 1.0`。
- **零侵入补丁**：在 `tick = 0` 同时挂载：
  1. 主黑场：`addScreenEffect(0, SCREEN_COLOR, BLACK, 0, 20, 20)`（tick 1..20 纯黑 `1.0`，tick 21..40 用 1.0 秒平滑消退至 `0.0`）；
  2. 首帧遮蔽补丁：2 条 `addScreenEffect(0, SCREEN_COLOR, BLACK, 0, 0, 20)`（tick 0 合并遮蔽率 `1 - 0.05² = 99.75%` 彻底消除白闪；tick 1..19 被主黑场 `1.0` 完全盖住；tick 20 结束自动移除，**不影响 tick 21..40 主黑场的线性消退**）。

---

## 3. 详细设计

### 3.1 完整时间轴（单段 `186 tick = 9.3 秒`，玩家隐身 `206 tick = 10.3 秒`）

```text
tick:   0          18 20                    40  42                                      162 164         184 185 186       194       214
        |<---全黑20--->|<----黑场消退20----->|<2>|<------------ descend 120 ------------>|<2>|<--淡出20-->|<黑2>|<黑保持8>|<--渐亮20-->|
黑场:   1.0 ──────> 1.0 0.95 ──────────> 0.0 0.0 ───────────────────────────────────> 0.0    0.0 ────> 1.0  1.0  1.0 ────> 1.0 ────> 0.0
末姿态: [隐藏]      [t=18现身+定格descend[0]]     [t=42解冻零过渡起播 descend 0→6s]      [保持descend末帧]  [t=185黑场切idle]
相机:   [8.6格 24.75°] [8.6→8.0格 24.75°]   [8.0][0-16:24.75°|16-24:→46°|24-44:46°|44-50:→0°&8→3.5格|50-120:0°&3.5→2.8格][2.8格0°][归还玩家]
隐身:   |<========================================== 186 + 20 = 206 tick ==================================================>|
```

**关键参数表（位于 `MoEntrance.java`）**：

| 常量 | 值（tick） | 秒 | 说明 |
| --- | --- | --- | --- |
| `OPENING_BLACK_STAY_TICKS` | `20` | `1.0` | 0 tick 起屏幕全黑时长 |
| `ACTOR_REVEAL_TICK` | `18` | `0.9` | 纯黑结束前 2 tick：末解除隐藏并同步进入 `descend` 第 0 帧静止定格（预留 2 tick 确保客户端在黑场开始消退前已稳定渲染到第 0 帧） |
| `OPENING_FADE_OUT_TICKS` | `20` | `1.0` | 黑场从纯黑变透明的时长（`20 → 40 tick`）；期间末保持 `descend[0]` 静止 |
| `POST_OPENING_GAP_TICKS` | `2` | `0.1` | 透明后留 2 tick 缓冲，确保黑场完全清零再破冻起播 |
| `ANIMATION_START_TICK` | `42` | `2.1` | `20 + 20 + 2`：解冻并正式开播 `descend` |
| `ANIMATION_DURATION_TICKS` | `120` | `6.0` | `descend` 原长（`42 → 162 tick`），零过渡、零滞后、零黑场 |
| `PRE_FADE_OUT_GAP_TICKS` | `2` | `0.1` | 动画播完后留 2 tick 缓冲（末保持 `descend` 末帧） |
| `FADE_OUT_START_TICK` | `164` | `8.2` | 结尾黑场渐黑起点（`in=20, stay=10, out=20`） |
| `FADE_OUT_IN_TICKS` | `20` | `1.0` | 渐黑时长（`164 → 184 tick`，全程保持 `descend` 末帧） |
| `EMOTE_CLEAR_TICK` | `185` | `9.25` | `164 + 20 + 1`：画面已 100% 纯黑后，服务端清除 `descend` 切回 `idle`（RTT/2 对称抵消，保证在纯黑内完成切换） |
| `FADE_OUT_BLACK_HOLD_IN_CG_TICKS` | `2` | `0.1` | CG 延伸至 `186 tick` 在纯黑内部结束并归还镜头 |
| `FADE_OUT_STAY_TICKS` | `10` | `0.5` | 结尾纯黑总停留（归还镜头后仍有约 8 tick 纯黑，足以盖住 5 tick `descend → idle` 过渡） |
| `FADE_OUT_RECOVER_TICKS` | `20` | `1.0` | 切回玩家镜头后平滑渐亮回实机 |
| `TOTAL_DURATION_TICKS` | `186` | `9.3` | `FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + FADE_OUT_BLACK_HOLD_IN_CG_TICKS` |
| `INVISIBILITY_MARGIN_TICKS` | `20` | `1.0` | 隐身时长由 `totalTicks + 20 = 206 tick` 动态算出 |

### 3.2 相机构图与运镜曲线

| 阶段（CG tick） | 距离曲线（格） | 仰角曲线（度） | 审美意图与构图校验 |
| --- | --- | --- | --- |
| `0 → 20`（全黑 1.0s） | `8.6`（`VIEW_DISTANCE_INTRO`） | `24.75°`（`PITCH_LOW_DEG`） | 机位与仰角在全黑内直接就位，避免开场抬头跳变 |
| `20 → 40`（定格亮入 1.0s） | `8.6 → 8.0`（`easeOut`） | `24.75°` | **选项 A**：随着黑场消退，镜头极轻逼近高空 `9.43m` 俯冲定格的末（偏移 `+18° ~ +19.6°`，位于画框上三分之一黄金位） |
| `40 → 42`（缓冲 0.1s） | `8.0` | `24.75°` | 稳住一瞬间蓄力 |
| `42 → 58`（`anim 0–16`） | `8.0` | `24.75°` | 破冻俯冲掠过，全程在 FOV 70 画面内 |
| `58 → 66`（`anim 16–24`） | `8.0` | `24.75° → 46.0°`（`easeInOut`） | 追随末拉升 |
| `66 → 86`（`anim 24–44`） | `8.0` | `46.0°` | 接住 `15.35m` 最高点（峰值偏移 `+13.8°`） |
| `86 → 92`（`anim 44–50`） | `8.0 → 3.5`（`easeInOut`） | `46.0° → 0°`（`linear`） | 消除 5 tick 滞后后与真实下坠精准同向收敛，**最大偏移 `+27.5° < 35°`，全程零出画** |
| `92 → 162`（`anim 50–120`） | `3.5 → 2.8`（`easeOut`） | `0°` | 后 3.5 秒极缓推近 `0.7` 格，消除监控机位呆板感，增强落地定场气势 |
| `162 → 186`（末帧淡出） | `2.8`（`VIEW_DISTANCE_FINAL`） | `0°` | 保持末帧近景静止进入黑场，纯黑内切回 `idle` 与归还镜头 |

### 3.3 实体同步态：`EmotePlaybackMode`（运行时同步，不落盘）

在 [NpcEntity.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/entity/NpcEntity.java) 新增枚举/常量与同步数据 `DATA_EMOTE_PLAYBACK_MODE`（`EntityDataSerializers.INT`，默认 `0`，**不写入 NBT**）：

| 值 | 语义 | 客户端动画行为 |
| --- | --- | --- |
| `0` (`NORMAL`) | 常规表情（`/beloong npc play` 等） | 保持现有行为：`transitionLength = animationTransitionTicks()`、`speed = 1.0`、按 `playbackTicks` 申报时长并本地到期 |
| `1` (`FROZEN_FIRST_FRAME`) | CG 开场第 0 帧定格 | `transitionLength = 0`（零过渡直接跳到 `descend[0]`）、`speed = 0.0`（时钟钉死在 `0.00s`）、返回 `thenPlayAndHold`、**不上报时长、不推进本地到期** |
| `2` (`CG_PLAY_AND_HOLD`) | CG 正式播放并保持末帧 | 零过渡起播（若从 `FROZEN_FIRST_FRAME` 切换而来，仅设 `shouldResetTick = true` 且 `speed = 1.0`，**不重进 `TRANSITIONING`**）；返回 `thenPlayAndHold`、**跳过客户端本地 120 tick 到期切回**，播放完后自然保持末帧直至服务端 `clearEmote()` |

- **清理不变量**：
  - `NpcEntity#setEmote(String)`（原有单参方法）自动将 `DATA_EMOTE_PLAYBACK_MODE` 设为 `NORMAL (0)`，保持所有既有调用方行为零变化。
  - 新增 `NpcEntity#setEmote(String name, int playbackMode)`（服务端权威）及 `NpcEntity#setEmotePlaybackMode(int mode)`（解冻专用，不递增 `DATA_EMOTE_REVISION`，避免触发 `forceAnimationReset()`）。
  - `NpcEntity#clearEmote()` 与 `resetToDefault()` 自动复位 `DATA_EMOTE_PLAYBACK_MODE` 为 `NORMAL (0)`。
- **不走 `NpcEmoteExpiryHandler`**：`FROZEN_FIRST_FRAME` 与 `CG_PLAY_AND_HOLD` 均不上报 `NpcEmoteDurationPayload`，其生命周期完全由 `CgCompletionHandler` 托管（到 `EMOTE_CLEAR_TICK` 或任意 `release` 出口必然 `clearEmote()`），不会出现两套时钟打架。

### 3.4 根治多圈转圈抽搐：`NpcMainAnimationController`

在 `client/animation/` 下新增 `NpcMainAnimationController extends AnimationController<NpcEntity>`（与同目录的 [NpcAttackAnimationController.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/client/animation/NpcAttackAnimationController.java) 同构），替换 [NpcEntity.java:1849](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1849) 中匿名的 `"main"` `AnimationController`（客户端侧构造，专用服务端回退普通匿名 `AnimationController`，遵守 `AGENTS.md` §七 `@OnlyIn(Dist.CLIENT)` 边界）：

1. **动态播速与无缝解冻**：
   - 注册 `setAnimationSpeedHandler(npc -> npc.isEmoteFrozen() ? 0.0D : 1.0D)`。
   - 在覆写的 `process(...)` 入口检测上一帧为冻结态、当前帧变为播放态（`wasFrozen && !nowFrozen`）且仍处于 `State.RUNNING` 时，设置 `this.shouldResetTick = true`——`super.process(...)` 会直接把 `tickOffset` 对齐当前 `seekTime` 并从 `0.00s` 无缝起播，**0 tick 过渡延迟、0 帧丢失**。
2. **最短角旋转归一化（修复多圈抽搐的核心）**：
   - 在 `super.process(...)` 结束后，若 `this.getAnimationState() == State.TRANSITIONING` 且 `this.transitionLength > 0`：
   - 遍历 `this.getBoneAnimationQueues().values()`，对每根骨骼的 `rotationXQueue` / `rotationYQueue` / `rotationZQueue`：
     - 取出队首 `AnimationPoint`（仅当 `point.keyFrame() == null`，即切换过渡点时处理）；
     - 计算最短角差 `double delta = wrapRadians(point.animationStartValue() - point.animationEndValue())`，其中 `wrapRadians(a) = a - TWO_PI * Math.rint(a / TWO_PI)`（落在 `[-π, +π]`）；
     - 将起点替换为 `point.animationEndValue() + delta`，写回新 `AnimationPoint(null, point.currentTick(), point.transitionLength(), wrappedStart, point.animationEndValue())`。
   - **效果验证**：
     - `AllBody` `-1080.81° → 0°` 归一化为 `-0.81° → 0°`；`-709.94° → 0°` 归一化为 `+10.06° → 0°`；
     - `Weapen` `-539.15° → 180°` 归一化为 `+180.85° → +180°`；
     - 全部 12 根多圈骨骼均按最短路径（≤ 180°）在 5 tick 内平滑归位，**彻底消除高速旋转抽搐**。

### 3.5 `CgAnimation` 与 `CgCompletionHandler` 调度扩展

在 [CgAnimation.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/cg/CgAnimation.java) 扩展两个简洁钩子（默认值保持对其他 CG 零侵入）：
- `public boolean freezesFirstFrameBeforeAnimation()`（默认 `false`；`MoEntrance` 覆写返回 `true`）：
  - 为 `true` 时，在 `revealAt`（`T0 + 18`）解除隐藏的**同一 tick** 设置 `actor.setEmote(anim, FROZEN_FIRST_FRAME)` 并记录 `emoteRevision`；
  - 到 `animationTriggerAt`（`T0 + 42`）时调用 `actor.setEmotePlaybackMode(CG_PLAY_AND_HOLD)` 解冻起播。
- `public int emoteClearDelayTicks()`（默认 `0`，表示不主动延后保持末帧，走既有逻辑；`MoEntrance` 覆写返回 `EMOTE_CLEAR_TICK = 185`）：
  - 正值时要求 `emoteClearDelayTicks > animationDelayTicks && emoteClearDelayTicks < totalTicks`（预检 fail-closed）；
  - 在 `T0 + 185`（客户端 100% 纯黑遮罩下），`CgCompletionHandler#onServerTick` 主动调用 `actor.clearEmote()` 切回 `idle`；
  - 任意早退路径（`release`：中止、掉线、替换、`/fdlib fix cutscene`、超时）若 `playback.managesEmoteLifecycle` 为 `true`，无条件 `actor.clearEmote()` 并重置 `hidActor`，绝不留下永久定格或永久隐形 NPC。

---

## 4. 风险与边界核对

| 风险点 | 处理方式 |
| --- | --- |
| 专用服务端加载客户端类 `NpcMainAnimationController` | 按 `AGENTS.md` §七，与 `createBlendedAttackController()` 完全同款：在 `NpcEntity#registerControllers` 判断 `this.level().isClientSide()` 后再调用 `@OnlyIn(Dist.CLIENT)` 的 `createMainController(...)`。 |
| 玩家在开场全黑/定格期间按 `/fdlib fix cutscene` 或掉线 | `NpcClientSyncHandler` 上报 `CgFinishedPayload` 或服务端 `onPlayerLoggedOut` 触发 `CgCompletionHandler#release`，同时清 `DATA_CG_HIDDEN = false`、`DATA_EMOTE = ""`、`DATA_EMOTE_PLAYBACK_MODE = NORMAL`。 |
| 高延迟（高 RTT）联机玩家 | `revealAt`、`animationTriggerAt`、`emoteClearAt` 全部锚定 `CgAnimation#play` 发包时刻 `T0`，与 `StartCutscenePacket` 单程延迟 `RTT/2` 对称抵消；且开场全黑留 2 tick 余量、结尾纯黑留 10 tick 余量，抗抖动充分。 |
| 手动 `/beloong npc @n[type=beloong:mo] play descend` | 走 `NORMAL` 模式 + `NpcMainAnimationController` 最短角归一化：播完后平滑 5 tick 回 `idle`，不再疯狂转圈。 |
| 玩家隐身覆盖全程 | `viewerInvisibilityTicks(totalTicks)` 动态返回 `totalTicks + 20 = 206 tick`，完整覆盖 `186 tick` CG + 归还镜头缓冲，不手动移除玩家原有隐身药水。 |

---

## 5. 预计改动文件清单（实施阶段）

1. 新建：`src/main/java/com/zonlong/beloong/client/animation/NpcMainAnimationController.java`
2. 修改：`src/main/java/com/zonlong/beloong/entity/NpcEntity.java`（新增 `DATA_EMOTE_PLAYBACK_MODE`、接入 `NpcMainAnimationController`）
3. 修改：`src/main/java/com/zonlong/beloong/cg/CgAnimation.java`（新增 `freezesFirstFrameBeforeAnimation()` / `emoteClearDelayTicks()` 及预检）
4. 修改：`src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java`（支持现身定格 → 解冻起播 → 纯黑清表情三段调度与全出口清理）
5. 修改：`src/main/java/com/zonlong/beloong/cg/instances/MoEntrance.java`（落盘新 186 tick 时间轴、双层首帧防闪黑场、定格轻推 `8.6→8.0` 与收尾慢推 `3.5→2.8`）
