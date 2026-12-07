# 末的登场 CG 黑场淡入淡出与龙之生存过场“无头”修复设计

> **现行状态**：开场黑场与视角编排以文末 **§5 修订 rev 1（2026-12-07）** 为准（§3.1 的 166 tick 时间轴与 0 tick 纯黑淡入已被取代）；其余章节（任务 1 隐身派生与隐藏机制、任务 2 Mixin）继续有效。
> 状态：**已实施（含审查修复与 rev 1 修订），待实机验收**
> 配套实施计划：[2026-12-06-cg-fade-and-ds-cutscene-head-plan.md](2026-12-06-cg-fade-and-ds-cutscene-head-plan.md)
> 适用分支：`NPC`（工作目录 `D:\Minecraft\BeLoong-Core-NPC`，仅改模组侧，不改整合包侧与第三方参考源码）

---

## 1. 目标与范围

本次包含两个独立改动，合写在同一对设计/计划中，按模块分步实施与验收：

| 编号 | 需求 | 最终裁定 |
| --- | --- | --- |
| 任务 1 | 末的登场 CG（`mo_entrance`）黑场淡入/淡出 + 隐身时长随 CG 长度自动计算 | **CG 0 tick 纯黑淡入**，淡入期间隐藏 NPC 末；**淡入结束后**末才出现并开始无损播放 `descend`（全程 120 tick 严禁叠加任何黑场）；**`descend` 播完后**再开始黑场淡出并在纯黑遮罩下归还玩家镜头、随后渐亮恢复实机；玩家隐身时长由 `CgAnimation` 按实际 `CutsceneData` 总时长 + 余量统一派生，**不手动移除效果**。 |
| 任务 2 | 龙之生存（Dragon Survival）与 FDLib 过场第一人称“无头龙”兼容 | 已确认 CurseForge / Modrinth 无现成修复模组，由本模组自修。新增客户端 Mixin 注入 `Compat#displayNeck()`，在 FDLib 过场激活期间返回 `true`，确保所有 FDLib 过场（含 FDBosses 与本模组 CG）中龙模型保留头部与颈部。 |

**明确不在本次范围**：
- 不新增任何配置项（`Config.java` 不动）与语言键（`lang/*.json` 不动）。
- 不修改网络包协议版本，不新增自定义网络包。
- 不修改 `ClientDragonRenderer`（滑翔中进过场）与 `DragonItemRenderLayer`（过场手持物）；任务 2 只解决过场“无头”问题。
- 不修改 `D:\Minecraft\开源模组参考文件\` 下的任何第三方源码与整合包侧文件。

---

## 2. 源码与字节码基线核验

以下结论均已对照本地参考源码与 Gradle 缓存锁定 JAR 字节码核实（`build.gradle` 锁定：`fdlib` CF 文件 `7844741`，`dragons-survival` CF 文件 `10073669`；两者在 `src/main/templates/META-INF/neoforge.mods.toml` 中均为 `type="required"`）：

### 2.1 FDLib 过场与黑场机制

参考源码：`D:\Minecraft\开源模组参考文件\FDLib\src\main\java\com\finderfeed\fdlib\`

| 文件与行号 | 已核实的行为 | 对本设计的约束 |
| --- | --- | --- |
| `systems/cutscenes/CutsceneCameraHandler.java:171-174` | `startCutscene(data)` 立即调用 `CutsceneExecutor.useScreenEffectsOnTick(data.getScreenEffectData(), 0)` | 绑定在 `tick = 0` 的 `ScreenEffect` 在进入 CG 第 0 帧即生效 |
| `systems/cutscenes/CutsceneExecutor.java:44-54` | `tick()` 仅在 `currentTime != 0` 时调用 `useScreenEffectsOnTick(..., currentTime)`，之后将 `currentTime` 自增至 `cutsceneTime`；`hasEnded()` 为 `currentTime >= cutsceneTime` | 有效触发刻度为 `0` 及 `1 .. cutsceneTime - 1`；**`tick == cutsceneTime` 永不触发** |
| `systems/cutscenes/CutsceneCameraHandler.java:113-117` | 过场期间取消所有 HUD 层，**唯一放行 `FDHuds.SCREEN_EFFECT_OVERLAY`** | 直接复用 `FDScreenEffects.SCREEN_COLOR` + `new ScreenColorData(0f, 0f, 0f, 1f)` 即可在过场内外无缝渲染纯黑遮罩 |
| `systems/screen/screen_effect/ScreenEffectOverlay.java` | 屏幕效果由独立客户端列表在 `ClientTickEvent.Post` 推进，**不随 `stopCutscene()` 清空** | 结尾淡出触发后，CG 在纯黑阶段结束归还镜头，黑场仍会继续走完 `stayTime` 和 `outTime`（FDBosses `GeburahBossInitializer.java:73` 同款机制） |
| `systems/screen/screen_effect/ScreenEffect.java:36-44` | **上游缺陷**：`isStayTime(currentTick)` 在 `inTime == 0` 分支写成了 `time > 0 && time <= stayTime`（与 `else` 完全相同） | **`inTime == 0 && stayTime > 0` 会导致 `currentTick == 0` 整 1 tick（50 ms）`alpha = 0` 漏闪未黑画面**；而 `inTime == 0 && stayTime == 0 && outTime > 0` 走 `isOutTime(0)` 的 `time >= 0`（`:49-50`），第 0 帧直接 `alpha = 1.0` 纯黑起步、**零闪烁** |
| `systems/screen/screen_effect/ScreenEffect.java:31-34` | `isInTime(currentTick)` 判断 `currentTick <= inTime` | `inTime = 20` 时，`currentTick == 19` 渲染 `0.95 → 1.00`，`currentTick == 20` 渲染 `1.00`（纯黑）；若 CG 在 `fadeOutStart + inTime` 就结束，结束那一 tick（`currentTick == 19`）尚有 5% 透明残影 ⇒ **CG 结束时刻必须比 `fadeOutStart + FADE_OUT_IN_TICKS` 至少多留 2 tick**，保证 `stopCutscene()` 在 `alpha == 1.0` 纯黑下执行 |

### 2.2 本项目既有 CG 与 NPC 机制

| 文件 | 关键不变量 |
| --- | --- |
| `client/NpcClientSyncHandler.java:121-136` | 仅凭单个 `CutsceneExecutor` 引用与 `executor.getData().getCutsceneTime() == waitingCg.durationTicks()` 跟踪过场起止；**严禁使用 `CutsceneData#nextCutscene`**（切换会新建 `CutsceneExecutor`，导致提前发送 `CgFinishedPayload`） |
| `npcstory/NpcPrologueHandler.java:266-297` | 序章准备阶段先生成私有分身 `opening.actor` 并同步到客户端，等客户端 `level.getEntity(npcId)` 见到实体后回传 `NpcOpeningSignalPayload(id, false)` 才调用 `playOpening` |
| `entity/NpcEntity.java:1886-1930` | 一次性表情按 `this.tickCount - this.emoteStartTick >= animation.length()` 在客户端结束，随后 `main` 控制器同帧平滑过渡回 `idle`；服务端到期由 `NpcEmoteExpiryHandler` 在 `CgCompletionHandler.ownsEmote(npc)` 解除后清理 |
| `client/NpcRenderer.java` | 继承 `GeoEntityRenderer<T>`；覆写 `EntityRenderer#shouldRender` 返回 `false` 可在同一处跳过模型、阴影、名牌与碰撞箱渲染，**同时保留实体在客户端世界中的存在**（不破坏 `NpcClientSyncHandler` 的 `level.getEntity(npcId)` 检测） |

### 2.3 龙之生存 + FDLib “无头龙”根因

参考源码：`D:\Minecraft\开源模组参考文件\DragonSurvival\src\main\java\by\dragonsurvivalteam\dragonsurvival\`

1. **FDLib 侧**（`CutsceneCameraHandler.java:74-77`）：过场激活时每 tick 强制将 `Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON)`，同时 `setCameraEntity(clientCameraEntity)` 将相机切至离体实体。
2. **NeoForge 侧**（`LevelRenderer` 补丁）：当 `camera.getEntity() != minecraft.player` 时仍渲染本地玩家实体。
3. **龙之生存侧**（`client/render/entity/dragon/DragonRenderer.java:273-289`）：
   ```java
   resetNeckVisibility = model.getBone("Neck").map(bone -> {
       if (bone.isHidden()) return false;
       if (animatable.isInInventory || calculatingBonesOnly || Compat.displayNeck()) return false;
       if (RenderingUtils.isFirstPerson(player)) {
           bone.setHidden(true);
       } else {
           return false;
       }
       return true;
   }).orElse(false);
   ```
   - `RenderingUtils#isFirstPerson(Player)`（`client/util/RenderingUtils.java:311-312`）只判断 `player == mc.player && mc.options.getCameraType().isFirstPerson()`，未判断相机实体是否为玩家本人。
   - `Compat#displayNeck()`（`compat/Compat.java:35-54`）本身就是龙之生存专为“第一人称下需要显示颈部+头部”预留的统一出口（已内置 Iris 阴影、Freecam、Vista、Create Aeronautics 四个特判），唯独缺 FDLib。

---

## 3. 任务 1 设计：末的登场 CG 黑场淡入淡出与隐身时长联动

### 3.1 单段完整时间轴（总长 `166 tick = 8.3 秒`）

采用**单段 `CutsceneData`**（零协议变动、与 `NpcClientSyncHandler` 完全兼容），时间轴全部由具名常量派生，便于实机调参：

```text
tick:  0           20   22                                    142  144         164  166       174       194
       |<--淡入20-->|<2>|<---------- descend 无损 120 --------->|<2>|<--淡出20-->|<2>|<黑保持8>|<--渐亮20-->|
黑场:  1.0 ──────> 0.0   0.0 ───────────────────────────────> 0.0    0.0 ────> 1.0  1.0 ────> 1.0 ────> 0.0
末NPC: [隐藏不渲染]      [t=22 现身 + 同包起播 descend]        [→idle]              [已归还玩家镜头]
相机:  [远距8格 仰62.25°][原6段运镜整体 +22 偏移]               [近距3格 平视0° 静止] [t=166 结束并切回玩家]
隐身:  |<========================== 166 + 20 = 186 tick（全程覆盖，在归还镜头后自然到期）==================>|
```

**常量定义与数值依据**（位于 `cg/instances/MoEntrance.java`）：

| 常量 | 值（tick） | 秒 | 作用与防坑理由 |
| --- | --- | --- | --- |
| `FADE_IN_TICKS` | `20` | `1.0` | `tick = 0` 挂 `ScreenColorData(0,0,0,1)`，参数 `(in=0, stay=0, out=20)`；`in=0, stay=0` 规避 FDLib `isStayTime(0)` 漏闪 1 帧 bug，第 0 帧即纯黑起步 |
| `POST_FADE_IN_GAP_TICKS` | `2` | `0.1` | 淡入清零（`t=20`）到末现身起播（`t=22`）之间的 2 tick 清晰空镜缓冲，吸收 1–2 tick 网络/tick 抖动，确保 `descend` 第 0 帧绝不叠加淡入黑场 |
| `ANIMATION_START_TICK` | `22` | `1.1` | `FADE_IN_TICKS + POST_FADE_IN_GAP_TICKS`（派生常量） |
| `ANIMATION_DURATION_TICKS` | `120` | `6.0` | 严格等于 `mo.extra.animation.json` 中 `descend` 的 `animation_length × 20` |
| `PRE_FADE_OUT_GAP_TICKS` | `2` | `0.1` | `descend` 结束（`t=142`）到结尾淡出起笔（`t=144`）之间的 2 tick 缓冲，确保客户端 `descend` 完全播完才开始变黑 |
| `FADE_OUT_START_TICK` | `144` | `7.2` | `ANIMATION_START_TICK + ANIMATION_DURATION_TICKS + PRE_FADE_OUT_GAP_TICKS`（派生常量） |
| `FADE_OUT_IN_TICKS` | `20` | `1.0` | 结尾从清晰渐黑至纯黑的时长 |
| `FADE_OUT_BLACK_HOLD_IN_CG_TICKS` | `2` | `0.1` | CG 延伸进纯黑内部 2 tick 后再结束，保证 `stopCutscene()` 发生在 `alpha == 1.0` 纯黑遮罩下，消除 `currentTick == 19` 的 5% 切镜残影 |
| `FADE_OUT_STAY_TICKS` | `10` | `0.5` | 结尾纯黑总停留时长（含归还镜头前 2 tick + 归还镜头后 8 tick，覆盖相机切回） |
| `FADE_OUT_RECOVER_TICKS` | `20` | `1.0` | 镜头归还玩家后，从纯黑平滑渐亮回正常实机画面 |
| `TOTAL_DURATION_TICKS` | `166` | `8.3` | `FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + FADE_OUT_BLACK_HOLD_IN_CG_TICKS`（派生常量） |
| `INVISIBILITY_MARGIN_TICKS` | `20` | `1.0` | 观察者隐身相对实际 CG 总时长的安全余量（实得 `166 + 20 = 186 tick`） |

**相机曲线偏移规则**：
- `distanceAt(tick)` 与 `elevationAt(tick)` 将传入的全局 `tick` 转为 `double animTick = tick - ANIMATION_START_TICK`。
- **`elevationAt` 必须先守 `if (animTick <= 0.0D) { return PITCH_START_DEG; }`**（否则 `tick < 22` 时 `animTick < 0` 会把负数喂进 `FDEasings.easeOut`，导致仰角异常外推）。
- `animTick ∈ [0, 120]` 内与原有六段运镜逐 tick 完全一致；`animTick >= 50`（含 `[142, 166]` 淡出段）恒为平视 `0°`、近距 `3.0` 格。

### 3.2 淡入期间隐藏 NPC 末 + 淡入结束后同包现身起播

**核心机制：实体运行时同步标记 `DATA_CG_HIDDEN` + 服务端延迟触发**

1. **隐藏载具（`entity/NpcEntity.java` + `client/NpcRenderer.java`）**：
   - 在 `NpcEntity` 新增 `EntityDataAccessor<Boolean> DATA_CG_HIDDEN`（使用原版 `EntityDataSerializers.BOOLEAN`，默认值 `false`，**绝不写入 NBT**）。
   - 提供 `public boolean isCutsceneHidden()`（双端可读）与 `public void setCutsceneHidden(boolean hidden)`（仅服务端写）。
   - `NpcEntity#isTalkableBy` 开头增加 `if (this.isCutsceneHidden()) return false;`（防止隐藏期间被交互）。
   - `NpcEntity#resetToDefault()` 增加 `this.setCutsceneHidden(false);`（作为管理员兜底逃生口）。
   - `NpcRenderer#shouldRender(T entity, Frustum frustum, double camX, double camY, double camZ)`：若 `entity.isCutsceneHidden()` 返回 `false`，否则调用 `super.shouldRender(...)`。
   - **为什么选 `shouldRender` 而不是原版 `setInvisible(true)` / `broadcastToPlayer`**：
     - `shouldRender` 返回 `false` 会让原版 `EntityRenderDispatcher` 同时跳过模型、阴影、名牌与碰撞箱，彻底不可见；
     - 实体本身仍在 `ClientLevel` 中，不破坏 `NpcPrologueHandler` / `NpcClientSyncHandler` 依赖的 `level.getEntity(npcId)` 就绪探测；
     - 不会与原版隐身药水、队伍 `seeFriendlyInvisibles`（15% 半透明鬼影）产生冲突；
     - 不落盘，崩溃或重启后永不残留“隐形 NPC”。

2. **序章准备期防闪现（`npcstory/NpcPrologueHandler.java`）**：
   - 在 `tickOpening` 调用 `NpcStoryHandler.prepareOpeningActor(...)` 拿到 `opening.actor` 后，若 `opening.cutscene.hidesActorBeforeAnimation()` 为 `true`，**立刻**调用 `opening.actor.setCutsceneHidden(true)` 再发送 `NpcOpeningPreparePayload`。
   - 避免在客户端确认实体就绪到开播 CG 之间的 1–3 tick RTT 内，末在地面原位先闪现一瞬。

3. **延迟现身与起播同步（`cg/CgAnimation.java` + `cg/CgCompletionHandler.java`）**：
   - `CgAnimation` 新增两个可覆写钩子：
     - `protected int animationDelayTicks()`（默认 `0`；`MoEntrance` 覆写返回 `ANIMATION_START_TICK` = `22`）
     - `public boolean hidesActorBeforeAnimation()`（默认 `false`；`MoEntrance` 覆写返回 `true`）
   - `CgAnimation#play()` 新增防呆预检：
     - `animationDelay < 0` ⇒ 拒绝播放；
     - `!animation.isEmpty() && animationDelay >= totalTicks` ⇒ 拒绝播放；
     - `this.hidesActorBeforeAnimation() && actor == null` ⇒ 拒绝播放。
   - **RTT 对称抵消**：`animationTriggerAt = viewer.serverLevel().getGameTime() + animationDelay` 锚定在 `CgAnimation#play` 发包的那一 tick（`T0`），**不在 `confirmOpeningStarted` 时重设**。原因：`StartCutscenePacket` 到达客户端在 `T0 + RTT/2`，`T0 + delay` 发出的 `SetEntityDataPacket` 到达客户端在 `T0 + delay + RTT/2`，两者单程延迟相互抵消，且序章与 `/beloong cg` 命令走完全同一套时钟。
   - `CgCompletionHandler.Playback` 新增三个字段：
     - `@Nullable private String pendingAnimation;`
     - `private long animationTriggerAt;`
     - `private boolean hidActor;`
   - 若 `delay > 0`：`begin(...)` 内当场设 `actor.setCutsceneHidden(true)`（若 `hideActor` 为 `true`），暂不调 `actor.setEmote`；到 `CgCompletionHandler#onServerTick` 满足 `gameTime >= animationTriggerAt` 时，**在同一服务端 tick 内依次调用 `actor.setCutsceneHidden(false)` 与 `actor.setEmote(anim)`** 并记录 `playback.emoteRevision`。Minecraft 的 `ServerEntity#sendDirtyEntityData` 会将两项脏同步数据打入**同一个 `ClientboundSetEntityDataPacket`**，客户端在末现身的同一帧直接起播 `descend`，不会漏出任何 `idle` 帧。
   - **所有异常/中止出口必恢复可见**：`CgCompletionHandler#release` 无论因正常结束、被新 CG 替换、玩家 `/fdlib fix cutscene` 提前中断、超时、掉线、剧情撤回还是发包异常退出，一律清空 `pendingAnimation` 并在 `playback.hidActor && !actor.isRemoved()` 时调用 `actor.setCutsceneHidden(false)`。

### 3.3 玩家隐身时长按实际 CG 总时长自动派生

- `CgAnimation` 提供静态工具 `totalCutsceneTicks(CutsceneData head)`：遍历 `head` 及潜在 `nextCutscene` 链（带 `IdentityHashMap` 环路保护），若任一段 `getCutsceneTime() <= 0` 返回 `0`，否则返回总 tick 数。
- `CgAnimation` 将原 `protected int viewerInvisibilityTicks()` 改为 **`protected int viewerInvisibilityTicks(int totalCutsceneTicks)`**（默认返回 `0`），`applyViewerInvisibility(ServerPlayer viewer, int totalCutsceneTicks)` 传入 `totalTicks`。
- `MoEntrance` 覆写 `viewerInvisibilityTicks(int totalCutsceneTicks)` 返回 `totalCutsceneTicks + INVISIBILITY_MARGIN_TICKS`（`166 + 20 = 186 tick`）。
- **保持零状态污染**：不手动移除 `MobEffects.INVISIBILITY`，避免误删玩家原本自带的隐身药水；186 tick 完整覆盖 166 tick 过场 + 1 秒网络/时钟余量，且镜头在 166 tick 已于纯黑下切回第一人称，隐身到期对玩家无感。

---

## 4. 任务 2 设计：龙之生存 + FDLib 过场“无头”修复

### 4.1 方案

在 `src/main/java/com/zonlong/beloong/mixin/dragonsurvival/` 下新增客户端 Mixin `CompatDisplayNeckMixin`，并在 `src/main/resources/beloong.mixins.json` 的 **`"client"`** 数组中注册 `"dragonsurvival.CompatDisplayNeckMixin"`：

- 目标类：`by.dragonsurvivalteam.dragonsurvival.compat.Compat`（`remap = false`）
- 目标方法：`public static boolean displayNeck()`（`@Inject(method = "displayNeck", at = @At("HEAD"), cancellable = true, remap = false)`）
- 逻辑：当 `CutsceneCameraHandler.isCutsceneActive()` 为 `true` 时，`cir.setReturnValue(true)`。

### 4.2 约束与边界

- **只注册到 `client` 数组**：`Compat#displayNeck()` 与 `CutsceneCameraHandler` 均为客户端类，不可进入公共 `mixins` 数组，防止专用服务端加载失败。
- **不加 `@Pseudo`、不设 `require = 0`**：`dragonsurvival` 与 `fdlib` 均为 `neoforge.mods.toml` 中的 `required` 依赖，沿用全局 `defaultRequire = 1`，未来任一上游改签名时在启动期响亮暴露。
- **不改变正常第一人称行为**：非过场时 `CutsceneCameraHandler.isCutsceneActive()` 为 `false`，原方法逻辑原样执行，第一人称正常隐藏龙颈与龙首不挡视野。
- **覆盖面**：凡调用 FDLib 过场系统的模组（FDBosses / Qliphoth Awakening、本模组 CG、其他 FDLib 附属）均自动受益。
- **升级必查项**：升级 `dragonsurvival` 或 `fdlib` 时，需用 `javap -p` 复核 `Compat#displayNeck()Z` 与 `CutsceneCameraHandler#isCutsceneActive()Z` 签名是否变更。

---

## 5. 修订 rev 1（2026-12-07）｜开场改为先渐黑 1 秒（正视前方）→ 现身并切仰视 → 消退 0.5 秒 → 播 `descend`

> 触发原因：用户实机审查后裁定调整开场节奏与初始视角，同时修复首轮实施审查发现的 5 项偏差。本节取代 §3.1 的开场时间轴与总时长数值。

### 5.1 新时间轴（总长 `178 tick = 8.9 秒`）

```text
tick:  0           20 21 22         32  34                                    154  156         176  178       186       206
       |<--渐黑20-->|<黑2>|<--消退10->|<2>|<---------- descend 无损 120 --------->|<2>|<--淡出20-->|<2>|<黑保持8>|<--渐亮20-->|
黑场:  0.0 ────> 1.0  1.0  0.9 ──> 0.0 0.0 ───────────────────────────────> 0.0    0.0 ────> 1.0  1.0 ────> 1.0 ────> 0.0
视角:  [正视前方 0°] [t=21纯黑切62.25°][仰望 62.25°] [原6段运镜整体 +34 偏移]       [近距3格 平视0°] [t=178 纯黑切回玩家]
末NPC: [隐藏不渲染]  [t=21 现身]       [已现身]     [t=34 起播 descend]       [→idle]
隐身:  |<=============================== 178 + 20 = 198 tick（动态派生自 totalTicks）=================================>|
```

- **开场黑场**：`tick = 0` 挂 `ScreenColorData(0,0,0,1)`，参数 `(in=20, stay=2, out=10)`：
  - `0 → 20` tick（1.0s）：视角正视前方（`PITCH_LEVEL_DEG = 0°`）、远距 8 格、末隐藏，画面平滑渐黑至纯黑。
  - `20 → 22` tick（纯黑遮罩内）：`ACTOR_REVEAL_TICK = 21` 时，服务端解除末隐藏（`CgAnimation#actorRevealDelayTicks()` 独立于 `animationDelayTicks()`），同时相机仰角在纯黑内切至 `62.25°`（不露出抬头跳变）。
  - `23 → 32` tick（0.5s）：黑场从纯黑消退至完全透明；留 `2` tick 透明缓冲（`POST_FADE_IN_GAP_TICKS = 2`），于 `ANIMATION_START_TICK = 34` 起播 `descend`（120 tick 无损，零黑场叠加）。
- **结尾淡出**：`FADE_OUT_START_TICK = 156`（`34 + 120 + 2`），参数 `(in=20, stay=10, out=20)`，`TOTAL_DURATION_TICKS = 178`（纯黑内延伸 2 tick 后结束）。
- **隐身时长**：`MoEntrance#viewerInvisibilityTicks(int totalTicks)` 直接返回 `totalTicks + INVISIBILITY_MARGIN_TICKS`（当前 `198 tick ≈ 9.9 秒`）。

### 5.2 首轮审查修复汇总

1. `MoEntrance#viewerInvisibilityTicks(int totalTicks)` 改为直接使用形参 `totalTicks + INVISIBILITY_MARGIN_TICKS`（删除硬编码 `INVISIBILITY_TICKS`）。
2. `CgAnimation#play` 成功日志补齐 `revealDelay={}`、`animationDelay={}` 占位符，与实参个数严格一致。
3. `CgCompletionHandler.Playback.hidActor` 改为可变状态位，仅在持有隐藏标记（且 `release` 中 `releasedActor == true`）时取消隐藏，避免误清其他演出的隐藏态。
4. `CgCompletionHandler#onServerTick` 将超时 `deadline` 判据提前至延迟现身/动画分支之前，并在 `revealActor` / `triggerPendingAnimation` 补 `!actor.isAlive()` 检查。
5. `CgAnimation#play` 非 NPC 失败提示更新为 `"declared an animation or actor hiding for a target that is not an NPC"`。

