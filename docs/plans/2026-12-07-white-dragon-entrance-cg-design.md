# 《白龙的登场 CG》（`white_dragon_entrance`）设计文档

> 状态：**设计稿，待确认**
> 适用分支：`NPC`（工作目录 `D:\Minecraft\BeLoong-Core-NPC`，仅改模组侧，不改整合包侧与第三方参考源码）
> 指令入口：`/beloong cg @n[type=beloong:white_dragon] play white_dragon_entrance`（独立 CG，本次暂不绑定自动剧情触发）

---

## 1. 目标与核心规格（已确认）

| 维度 | 规格说明 |
| --- | --- |
| 目标 NPC | `beloong:white_dragon`（[WhiteDragonEntity.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/entity/WhiteDragonEntity.java)，渲染缩放 `0.7F`），全程可见、不隐藏、不生成分身。 |
| 动画串联 | 完整无压缩串联 4 段资产动画：`sit`（坐姿自然呼吸）→ `stretch`（`3.0s`，起身展翼伸懒腰）→ `lipstick`（`9.75s`，对镜点绛唇）→ `tea`（`12.0s`，拈牌召茶托、闭目轻啜、慵懒回眸）→ 纯黑内切回 `idle`。 |
| 朝向与防干扰 | 沿用现有 `CgCompletionHandler#suppressesPlayerLook` 屏蔽 `NpcPlayerLookGoal`（旁人靠近绝不转头），并新增瞬态朝向锁 `DATA_CG_LOCKED_YAW`：第 0 tick 在纯黑内将白龙身体与头部（`yRot`/`yHeadRot`/`yBodyRot`/`xRot=0`）瞬时对齐触发玩家，全程锁死直至演出结束，彻底避开原版 `BodyRotationControl` 的 20 tick 缓慢跟转延迟。 |
| 黑场与玩家可见性 | 采用末同款开场防闪纯黑（`1.0s` 纯黑 + `1.0s` 亮入）与收尾黑场（`1.0s` 渐黑 + 纯黑内切回 `idle` 与归还镜头 + `8 tick` 余量纯黑 + `1.0s` 渐亮）；**与末同款隐身观察者**（`viewerInvisibilityTicks(totalTicks) = totalTicks + 20 = 619 tick`，隐身 II，无粒子无图标）。 |
| 镜头美学风格 | **5 镜分镜剪辑（4 次零残影真硬切）+ 核心长镜头留白**：先远后近，前段远景坐姿摇臂升镜展翼，后段以贴脸 3/4 侧颜特写长镜头重点刻画涂口红（`7.25s`）与闭目品茶（`8.6s`），凸显精致而慵懒的气质。 |

**明确不在本次范围**：
- 不修改白龙的模型或动画资产 JSON。
- 不绑定 `npc_story` 自动触发或进度奖励（`completionAdvancement()` 返回 `null`）。
- 不新增网络包、配置项或 Mixin；不改变 `MoEntrance` 任何既有行为。

---

## 2. 资产与引擎级精确核验

### 2.1 白龙几何与左右手世界方向（源码实测）
- 模型渲染缩放 `MODEL_SCALE = 0.7F`（[WhiteDragonRenderer.java:9](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/client/WhiteDragonRenderer.java#L9)）⇒ `1 geo 单位 = 0.7 / 16 = 0.04375 格`。
- **站立关键高度**：颈/下颌 `1.615m`、嘴唇 `1.645m`、双眸 `1.715m`、龙角顶 `1.93m`。
- **坐姿关键高度**（`sit`：`Root y=-5` + `MAllBody y=-17` + `AllBody y=+5` = 净 `-17` 单位 = `-0.744m`）：坐姿双眸 `0.97m`、面心 `0.94m`。
- **左右手世界方向**（已核实 GeckoLib `BakedModelFactory.java:151` 对 Bedrock X 取反 + `GeoEntityRenderer.java:377` 绕 Y 旋转 `180° - yaw`）：
  - 以 `forward = ctx.anchorToViewer()` 为白龙正前方（面向触发玩家）：
  - `actorLeft = (forward.z, 0, -forward.x)`（白龙左手侧 = 观众画面**右侧**）：持 **`Lipstick`（口红）**、端 **`Cup`（茶杯）**；
  - `actorRight = (-forward.z, 0, forward.x)`（白龙右手侧 = 观众画面**左侧**）：持 **`Mirror`（小手镜）**、翻 **`Card3`（魔法牌）**、托 **`Plate2 + Cup2`（茶托）**。
- **相机眼高补偿**：FDLib `ClientCameraEntity` 眼高为 `0.2 × 0.85 = 0.17m`，开场 20 tick 纯黑足以让原版 `Camera` 眼高平滑收敛至 `0.17m`；因此轨迹坐标统一写 `desiredCamEyeY - 0.17` 即可精确贴合目标眼高。

### 2.2 GeckoLib 5 tick 过渡时钟对齐（消除特写切点滞后）
- 依据 GeckoLib `AnimationController.java:466-561`：当 `transitionLength = 5` 时，切入新动画会先花 `5 tick` 做姿态融合（`ANIM_TIME = 0`），再重置时钟从 `0.00s` 正式播完动画。
- 因此在多段串联中，为每一段 `EMOTE_MODE_CG_BLENDED_HOLD`（`transitionLength = 5`）显式计入 `5 tick` 过渡相位，**确保镜头硬切点与动画内道具出现/端杯帧零误差对齐**：
  - `t = 0`：`sit`（`EMOTE_MODE_CG_PLAY_AND_HOLD`，`0` 过渡直达坐姿并 `thenLoop` 呼吸；持续 `0 → 68`）
  - `t = 68`：`stretch`（`EMOTE_MODE_CG_BLENDED_HOLD`，`68 → 73` 融合起身，`73 → 133` 播完 `60 tick`，`t = 123` 已稳回中性站姿）
  - `t = 130`：`lipstick`（`EMOTE_MODE_CG_BLENDED_HOLD`，`130 → 135` 融合，`135 → 330` 播满 `195 tick`；**口红 `2.50s` 显现精确落在 `t = 185`**）
  - `t = 330`：`tea`（`EMOTE_MODE_CG_BLENDED_HOLD`，`330 → 335` 融合，`335 → 575` 播满 `240 tick` 并保持末帧；**左手端杯 `4.60s` 精确落在 `t = 427`**、**闭目轻啜 `5.25–6.0s` 精确落在 `t = 440–455`**、**侧头回眸眨眼 `6.75–9.5s` 精确落在 `t = 470–525`**）
  - `t = 577`：结尾黑场渐黑开始（`577 → 597`，`1.0s`）
  - `t = 598`：`EMOTE_CLEAR_TICK`（画面已 100% 纯黑，服务端 `clearEmote()` 切回 `idle`）
  - `t = 599`：`TOTAL_DURATION_TICKS`（`29.95 秒`），CG 在纯黑内结束并归还镜头；结尾黑场继续 `stay = 10`（约 `8 tick` 余量纯黑盖住 5 tick 姿态过渡）+ `out = 20`（`1.0s` 渐亮）。

### 2.3 FDLib 多段真硬切（`nextCutscene`）与客户端结束检测兼容
- FDLib `CutsceneCameraHandler.java:79-82, 191-199` 在当前段 `hasEnded()` 时同步调用 `startCutscene(nextCutscene)`，直接重置 `camera.xo/yo/zo = pos` 并替换 `cutsceneExecutor`，实现 **0 帧残影、0 甩头、0 穿模的电影级硬切**，且多段总时长精确等于各段 `time` 之和（`totalCutsceneTicks` 已原生累加整条链）。
- 唯一需要同步适配的是 [NpcClientSyncHandler.java:121](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/client/NpcClientSyncHandler.java#L121)：当 `executor != playingCg.executor()` 且 `CutsceneCameraHandler.isCutsceneActive()` 时，若 `executor != null && executor.getData() == playingCg.executor().getData().getNextCutscene()`，则将 `playingCg` 更新为新段的 `executor` 继续跟踪，不再提前误报 `CgFinishedPayload`。

---

## 3. 5 镜分镜总表（总时长 `599 tick = 29.95 秒`）

> 方位角 `azimuthDeg` 约定：`0°` = 白龙正前方（`anchorToViewer`）；**正角 = 白龙左手侧（画面右侧，口红/茶杯侧）**；**负角 = 白龙右手侧（画面左侧，小镜/魔法牌/茶托侧）**。

| 镜号 | 全局 tick（段长） | 对应动画内容 | 距离（格） | 方位角（度） | 机位眼高（m） | 注视点（local 右/高/前，m） | 微倾 roll（度） | 运镜与审美意图 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| **Shot 1**<br>长镜头 | `0 → 130`<br>（`130 tick` / `6.5s`，可见 `5.5s`） | `0–20` 纯黑、`20–40` 亮入、`40–68` 静坐呼吸、`68–130` 起身展翼伸懒腰 | `0–20`: `3.6`<br>`20–68`: `3.6→2.6` (`easeOut`)<br>`68–130`: `2.6→2.15` (`easeInOut`) | `-16° → -4°` | `0–68`: `1.15`<br>`68–118`: `1.15→1.72` (`easeInOut`)<br>`118–130`: `1.72` | `0–68`: `(0, 0.98, 0)`<br>`68–118`: `y 0.98→1.58`<br>`118–130`: `(0, 1.58, 0)` | `0°` | **先远后近 + 摇臂升镜**：低机位远景呈现坐姿与环境，起身时同步升镜稳框闭眼仰头与双翼全展。 |
| ✂️ Cut 1 | `130` | `stretch` 收翼归正 → `lipstick` 起手 | — | — | — | — | — | `nextCutscene` 瞬切收束景别。 |
| **Shot 2**<br>过渡中近景 | `130 → 185`<br>（`55 tick` / `2.75s`） | `lipstick` `0.0–2.5s`（侧眸歪头、右手召小镜、左手召口红） | `1.65 → 1.45` (`easeOut`) | `-24° → -18°` | `1.58` | `(0, 1.52, 0.05)` | `0°` | 偏右前中近景完整交代双手召唤小手镜与口红的优雅仪式感。 |
| ✂️ Cut 2 | `185` | `lipstick 2.50s`（口红刚完全显现） | — | — | — | — | — | 道具就位瞬间硬切贴脸特写。 |
| **Shot 3**<br>核心特写 ① | `185 → 330`<br>（`145 tick` / `7.25s`） | `lipstick` `2.50–9.75s`（4.7s 涂唇高潮 + 道具消散轻步回正） | `185–280`: `1.10→0.98` (`easeInOut`)<br>`280–330`: `0.98→1.25` (`easeOut`) | `185–280`: `+28°→+16°`<br>`280–330`: `+16°→+10°` | `1.70` | `(0, 1.66, 0.08)` | `185–280`: `+1.5°`<br>`280–330`: `+1.5°→0°` | **贴脸 3/4 侧颜涂口红**：左前侧角完美避开右手镜子遮挡，呼吸式微推刻画眼神与点唇细节。 |
| ✂️ Cut 3 | `330` | `lipstick` 结束 → `tea` 起手 | — | — | — | — | — | 章节硬切进入下午茶篇章。 |
| **Shot 4**<br>绕拍中近景 | `330 → 427`<br>（`97 tick` / `4.85s`） | `tea` `0.0–4.60s`（魔法牌翻转弹指消散、挥袖召茶托满茶、左手端杯） | `1.58 → 1.38` (`easeInOut`) | `-28° → -18°` | `1.56` | `(-0.04, 1.50, 0.06)` | `0°` | 右前弧线中近景紧跟右手魔术牌与挥袖召茶托动作，停在左手端杯一刻。 |
| ✂️ Cut 4 | `427` | `tea 4.60s`（左手端起茶杯欲饮） | — | — | — | — | — | 举杯瞬间二次切入贴脸特写。 |
| **Shot 5**<br>核心特写 ② + 收尾 | `427 → 599`<br>（`172 tick` / `8.6s`，含 `1.0s` 渐黑与 `2 tick` 纯黑保持） | `tea` `4.60–12.0s`（闭目轻啜+茶面下降 → 侧头 `+30.5°` 缓慢眨眼回味 → 茶具消散 → 末帧渐黑） | `427–468`: `1.04→0.96` (`easeOut`)<br>`468–545`: `0.96→1.75` (`easeInOut`)<br>`545–599`: `1.75` | `427–468`: `-20°→-12°`<br>`468–545`: `-12°→+8°`<br>`545–599`: `+8°` | `427–468`: `1.69`<br>`468–545`: `1.69→1.66`<br>`545–599`: `1.66` | `427–468`: `(0.03, 1.67, 0.08)`<br>`468–599`: `(0, 1.62, 0)` | `427–468`: `-1.2°`<br>`468–545`: `-1.2°→0°`<br>`545–599`: `0°` | **贴脸闭目品茶 + 慵懒回眸抽离**：右前侧拍避开左手臂，放大闭眼蹙眉与茶水液面下降；随后横摇缓拉定格高贵回眸，沉入纯黑收尾。 |

- **黑场挂载**：
  - `Shot 1` 的 `tick = 0`：挂载末同款开场黑场 3 条——主黑场 `(0, 20, 20)` + 首帧遮蔽补丁 `×2` `(0, 0, 20)`（消除 FDLib 第 0 tick 漏闪）。
  - `Shot 5` 的段内 `tick = 577 - 427 = 150`：挂载收尾黑场 `(20, 10, 20)`（`577→597` 渐黑，`598` 清表情切 `idle`，`599` 结束 CG，后续 `8 tick` 纯黑 + `20 tick` 渐亮）。
- **采样密度**：所有 5 段均为缓速丝滑运镜，取 `SAMPLE_STEP = 1`（5 段合计约 604 个 `CameraPos`，总包约 `38 KB`，远低于 Minecraft 单包上限，保证贴脸微推 100% 顺滑无锯齿）。

---

## 4. 引擎层精确扩展设计

### 4.1 `NpcEntity`：朝向锁与平滑串联表情模式
改动文件：[NpcEntity.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/entity/NpcEntity.java)

1. **新增表情模式常量**（瞬态，不落盘）：
   - `public static final int EMOTE_MODE_CG_BLENDED_HOLD = 3;`
   - 在 `normalizeEmotePlaybackMode(int)` 中放行 `3`；
   - 在 `activeEmoteAnimation` 中：
     - `EMOTE_MODE_FROZEN_FIRST_FRAME`：保持 `transitionLength(0)` + `thenPlayAndHold(name)`；
     - `EMOTE_MODE_CG_PLAY_AND_HOLD`：`transitionLength(0)`，若 `animation.loopType() == Animation.LoopType.LOOP` 返回 `RawAnimation.begin().thenLoop(name)`，否则返回 `RawAnimation.begin().thenPlayAndHold(name)`（对 `MoEntrance` 的非循环 `descend` 行为零变化）；
     - `EMOTE_MODE_CG_BLENDED_HOLD`：`transitionLength(this.animationTransitionTicks())`（保留 5 tick 平滑融合），同样不上报时长、不本地到期，按资产 `loopType` 返回 `thenLoop` 或 `thenPlayAndHold`。
2. **新增 CG 朝向锁 `DATA_CG_LOCKED_YAW`**（`EntityDataSerializers.FLOAT`，默认 `Float.NaN`，**严禁落盘**）：
   - 服务端方法：`setCutsceneLockedYaw(float yaw)`（写入 `DATA_CG_LOCKED_YAW` 并立即调用 `applyCutsceneLockedYaw(yaw)`）、`clearCutsceneLockedYaw()`（写入 `Float.NaN`）；
   - 双端只读：`hasCutsceneLockedYaw()`（`Float.isFinite(this.entityData.get(DATA_CG_LOCKED_YAW))`）；
   - 在 `tick()` 中 `super.tick()` 之后：若 `hasCutsceneLockedYaw()` 为真，在双端无条件将 `yRot / yRotO / yHeadRot / yHeadRotO / yBodyRot / yBodyRotO` 锁为 `lockedYaw`、`xRot / xRotO` 锁为 `0.0F`；
   - 在 `resetToDefault()` 中追加 `this.clearCutsceneLockedYaw()`。

### 4.2 `CgContext`：3D 柱面绕拍与注视点采样
改动文件：[CgContext.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/cg/CgContext.java)

- 保留原有 `towardViewer`、`sightLine`、`track(...)` 一字不变；
- 新增：
  - `public static final double CAMERA_ENTITY_EYE_HEIGHT = 0.17D;`（FDLib `ClientCameraEntity` 眼高补偿）；
  - `public Vec3 actorLeft()` → `new Vec3(this.anchorToViewer.z, 0.0D, -this.anchorToViewer.x)`（白龙左手侧单位向量）；
  - `public float viewerFacingYaw()` → `(float) (Mth.atan2(-this.anchorToViewer.x, this.anchorToViewer.z) * Mth.RAD_TO_DEG)`；
  - `public Vec3 localPoint(double leftBlocks, double upBlocks, double forwardBlocks)` → `anchor + actorLeft * left + (0, up, 0) + anchorToViewer * forward`；
  - `public Vec3 orbitPos(double distance, double azimuthDeg, double desiredEyeHeight)` → 在水平柱面上按 `(distance, azimuthDeg)` 放置机位，Y 置为 `anchor.y + desiredEyeHeight - CAMERA_ENTITY_EYE_HEIGHT`；
  - `public List<CameraPos> track3D(int durationTicks, int sampleStep, DoubleFunction<Vec3> camPosAt, DoubleFunction<Vec3> aimPointAt, DoubleUnaryOperator rollDegAt)` → 生成 `new CameraPos(camPos, aimPoint.subtract(camPos), (float) rollDeg)` 列表（同样遵守等距反算 `tick = i * durationTicks / intervals` 与三项 `LINEAR` 约定）。

### 4.3 `CgAnimation` & `CgCompletionHandler`：多段表情队列与朝向锁生命周期
改动文件：[CgAnimation.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/cg/CgAnimation.java)、[CgCompletionHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java)

- 在 `CgAnimation` 新增：
  - `public record EmoteCue(int delayTicks, String animationName, int playbackMode) {}`
  - `protected List<EmoteCue> emoteSequence()`（默认 `List.of()`；非空时优先于单条 `animationName()`）
  - `public boolean facesViewerOnStart()`（默认 `false`；`WhiteDragonEntrance` 覆写返回 `true`）
- `CgAnimation#play` 预检扩展（fail-closed）：
  - 若 `!sequence.isEmpty()` 或 `facesViewerOnStart()` 为真，要求 `actor != null`；
  - 校验 `sequence` 每条 `cue.animationName()` 非空、`cue.delayTicks() >= 0 && cue.delayTicks() < totalTicks` 且按 `delayTicks` 非递减；
  - 若 `emoteClearDelay > 0` 且使用 `sequence`，要求 `emoteClearDelay > lastCue.delayTicks() && emoteClearDelay < totalTicks`；
  - `sequence` 与 `freezesFirstFrameBeforeAnimation()` 互斥（防配置冲突）；
  - `t = 0` 的 cue 在 `play` 内立即触发（确保纯黑第 0 tick 即处于 `sit`），后续 `delayTicks > 0` 的 cue 交由 `CgCompletionHandler` 在 `onServerTick` 按 `T0 + cue.delayTicks` 顺序触发；
  - 若 `facesViewerOnStart()` 为真，在 `CgCompletionHandler#begin` 内调用 `actor.setCutsceneLockedYaw(ctx.viewerFacingYaw())` 并标记 `playback.lockedFacing = true`；
  - `CgCompletionHandler#release` 在任意退出路径（正常结束、中止、掉线、`/fdlib fix cutscene`、超时、替换）下**无条件**清空待触发 cue、清 `DATA_CG_LOCKED_YAW`、清托管表情。

### 4.4 `NpcClientSyncHandler`：多段 `nextCutscene` 续接识别
改动文件：[NpcClientSyncHandler.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/client/NpcClientSyncHandler.java)

- 在 `updateCg`（约 121 行）中，当 `playingCg != null && executor != playingCg.executor()` 时：
  - 若 `CutsceneCameraHandler.isCutsceneActive() && executor != null && executor.getData() == playingCg.executor().getData().getNextCutscene()`：
    - 更新 `playingCg = new PlayingCg(playingCg.id(), playingCg.level(), playingCg.player(), executor)`，继续等待后续段结束；
  - 否则照原逻辑上报 `CgFinishedPayload` 并清空 `playingCg`。

### 4.5 新建 `WhiteDragonEntrance` 并注册
- 新建 `src/main/java/com/zonlong/beloong/cg/instances/WhiteDragonEntrance.java`（实现上述 5 镜 `CutsceneData` 链与 4 段 `emoteSequence`）。
- 修改 [CgRegistry.java](file:///D:/Minecraft/BeLoong-Core-NPC/src/main/java/com/zonlong/beloong/cg/CgRegistry.java#L50-L53)：注册 `register(new WhiteDragonEntrance());`。

---

## 5. 风险与边界核对

| 风险点 | 处理方式 |
| --- | --- |
| 过场期间其他玩家靠近白龙，导致白龙转头破坏特写 | `CgCompletionHandler.suppressesPlayerLook(actor)` 屏蔽 `NpcPlayerLookGoal` + `DATA_CG_LOCKED_YAW` 双端锁死身体/头朝向，双重保险 100% 免疫。 |
| 玩家从白龙背后触发 CG，导致贴脸拍到后脑勺 | 第 0 tick 在 1.0s 纯黑遮罩内 `setCutsceneLockedYaw(ctx.viewerFacingYaw())` 双端瞬时对齐，亮入前 100% 正对镜头。 |
| 玩家中途掉线或执行 `/fdlib fix cutscene` | `CgCompletionHandler#release` 无条件清空剩余 cue 队列、`clearEmote()`、`clearCutsceneLockedYaw()`，绝不留下永久锁头或卡在半途表情的白龙。 |
| 多段 `nextCutscene` 导致 `NpcClientSyncHandler` 误判提前结束 | `updateCg` 通过 `executor.getData() == previousData.getNextCutscene()` 精准续接每一镜，直到 Shot 5 播完才上报 `CgFinishedPayload`。 |
| 影响既有 `MoEntrance` CG | `MoEntrance` 的单段 `CutsceneData`、单动画延迟/冻结、`CgContext#track` 全部零修改、零行为变化。 |

---

## 6. 预计改动文件清单（实施阶段）

1. 新建：`src/main/java/com/zonlong/beloong/cg/instances/WhiteDragonEntrance.java`
2. 修改：`src/main/java/com/zonlong/beloong/cg/CgRegistry.java`
3. 修改：`src/main/java/com/zonlong/beloong/entity/NpcEntity.java`
4. 修改：`src/main/java/com/zonlong/beloong/cg/CgContext.java`
5. 修改：`src/main/java/com/zonlong/beloong/cg/CgAnimation.java`
6. 修改：`src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java`
7. 修改：`src/main/java/com/zonlong/beloong/client/NpcClientSyncHandler.java`
