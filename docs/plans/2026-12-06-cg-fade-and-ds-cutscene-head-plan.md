# 末的登场 CG 黑场淡入淡出与龙之生存过场“无头”修复实施计划

> 状态：**待执行**（供执行智能体严格按步骤落地；配套设计：[2026-12-06-cg-fade-and-ds-cutscene-head-design.md](2026-12-06-cg-fade-and-ds-cutscene-head-design.md)）
> 工作目录：`D:\Minecraft\BeLoong-Core-NPC`（分支 `NPC`）

---

## ⚠️ 执行纪律与严禁事项（动代码前必读）

为防止偏离设计或引入副作用，**严格遵守以下边界**：

1. **允许修改/新建的文件仅限下表 8 个文件，不得改动其他任何文件**：
   - 修改：`src/main/java/com/zonlong/beloong/entity/NpcEntity.java`
   - 修改：`src/main/java/com/zonlong/beloong/client/NpcRenderer.java`
   - 修改：`src/main/java/com/zonlong/beloong/cg/CgAnimation.java`
   - 修改：`src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java`
   - 修改：`src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java`
   - 修改：`src/main/java/com/zonlong/beloong/cg/instances/MoEntrance.java`
   - 新建：`src/main/java/com/zonlong/beloong/mixin/dragonsurvival/CompatDisplayNeckMixin.java`
   - 修改：`src/main/resources/beloong.mixins.json`
2. **明确禁止的行为**：
   - ❌ 禁止使用 `CutsceneData#nextCutscene` 拼接多段 CG（会破坏 `NpcClientSyncHandler` 的结束检测）。
   - ❌ 禁止修改 `NpcClientSyncHandler.java`、`CgStartedPayload.java`、`CgFinishedPayload.java`、`BeLoongCore.java`、`Config.java`、`build.gradle`、`neoforge.mods.toml` 及任何 `lang/*.json`。
   - ❌ 禁止开场黑场使用 `inTime = 0, stayTime > 0`（FDLib `ScreenEffect.java:39-40` 有 `time > 0` 漏洞会漏闪 1 帧）；开场必须严格为 `inTime = 0, stayTime = 0, outTime = FADE_IN_TICKS`。
   - ❌ 禁止把 `DATA_CG_HIDDEN` 写入 `addAdditionalSaveData` / `readAdditionalSaveData`（严禁落盘）。
   - ❌ 禁止修改 `NpcEntity#visibleTo`、`broadcastToPlayer`、`activeEmoteAnimation` 或 `animationTransitionTicks`。
   - ❌ 禁止在 CG 结束或中止时手动 `removeEffect(MobEffects.INVISIBILITY)`（会误删玩家自带隐身药水）。
   - ❌ 禁止给 `CompatDisplayNeckMixin` 添加 `@Pseudo` 或 `require = 0`，也禁止把它放进 `beloong.mixins.json` 的 `mixins` 数组（必须在 `client` 数组）。
   - ❌ 禁止顺手修改 `ClientDragonRenderer`、`DragonItemRenderLayer`、`RenderingUtils` 或新增任何配置项/调试命令。
   - ❌ 禁止修改 `D:\Minecraft\开源模组参考文件\` 或整合包目录；禁止执行 `git commit` 或 `git push`。
3. **项目硬规范**：
   - 所有新增日志必须为英文 ASCII，格式 `[BeLoong] <subsystem>: <message>`，中文只写进注释与 javadoc。
   - `@Mixin` 和 `@Inject` 必须显式写 `remap = false`；构建警告基线为 **0**，不允许新增任何编译/Mixin 警告。
   - 改动了 Mixin，交付前**必须**执行完整构建与 `runClient` 启动验证并检查 `run/logs/debug.log`。

---

## 步骤 A · NPC 过场临时隐藏能力（任务 1 底座）

### A1. 修改 `src/main/java/com/zonlong/beloong/entity/NpcEntity.java`

1. 在 `DATA_EMOTE_REVISION` 定义（约 451–452 行）紧下方，新增同步数据键（**不落盘**）：
   ```java
   private static final EntityDataAccessor<Boolean> DATA_CG_HIDDEN =
           SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.BOOLEAN);
   ```
2. 在 `defineSynchedData(SynchedEntityData.Builder builder)`（约 580–588 行）末尾追加：
   ```java
   builder.define(DATA_CG_HIDDEN, false);
   ```
3. 在表情读写方法附近（或同步数据访问区）新增以下两个方法：
   ```java
   /** 过场动画淡入期间是否临时隐藏渲染（不落盘，双端可读）。 */
   public boolean isCutsceneHidden() {
       return this.entityData.get(DATA_CG_HIDDEN);
   }

   /** 开关过场临时隐藏标记（仅服务端生效，由 CG 生命周期统一管理）。 */
   public void setCutsceneHidden(boolean hidden) {
       if (this.level().isClientSide()) {
           return;
       }
       this.entityData.set(DATA_CG_HIDDEN, hidden);
   }
   ```
4. 在 `resetToDefault()`（约 1197–1212 行）中 `this.clearEmote();` 之后增加：
   ```java
   this.setCutsceneHidden(false);
   ```
5. 在 `isTalkableBy(Player player)`（约 1391–1396 行）第一行增加守卫：
   ```java
   if (this.isCutsceneHidden()) {
       return false;
   }
   ```
6. 确认 `addAdditionalSaveData` 与 `readAdditionalSaveData` **均未引用** `DATA_CG_HIDDEN`。

### A2. 修改 `src/main/java/com/zonlong/beloong/client/NpcRenderer.java`

1. 新增 import：`import net.minecraft.client.renderer.culling.Frustum;`
2. 在类体中覆写 `shouldRender`：
   ```java
   /** 过场淡入期间跳过全部渲染（含模型、阴影与名牌），同时保留客户端实体实例供序章就绪检测。 */
   @Override
   public boolean shouldRender(T entity, Frustum frustum, double camX, double camY, double camZ) {
       if (entity.isCutsceneHidden()) {
           return false;
       }
       return super.shouldRender(entity, frustum, camX, camY, camZ);
   }
   ```

---

## 步骤 B · CG 基类时长派生与延迟演出现身（任务 1 引擎层）

### B1. 修改 `src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java`

1. 在 `Playback` 内部类（约 28–56 行）新增字段：
   ```java
   @Nullable private String pendingAnimation;
   private long animationTriggerAt;
   private boolean hidActor;
   ```
   并在 `Playback` 构造器中接收 `@Nullable String pendingAnimation, int animationDelayTicks, boolean hidActor`：
   ```java
   this.pendingAnimation = pendingAnimation;
   this.animationTriggerAt = pendingAnimation != null
           ? this.level.getGameTime() + animationDelayTicks
           : 0L;
   this.hidActor = hidActor;
   ```
2. 更新 `begin(...)` 签名，接收上述三个参数（保留既有 `canPlay` / `actorIsBusy` / 替换旧演出逻辑）：
   ```java
   static boolean begin(ServerPlayer viewer, UUID id, String name, int durationTicks,
                        @Nullable ResourceLocation advancement, @Nullable NpcEntity actor, boolean opening,
                        @Nullable String pendingAnimation, int animationDelayTicks, boolean hideActor)
   ```
   - 创建 `Playback` 并写入 `BY_VIEWER` / `BY_ACTOR` 后，若 `actor != null && hideActor`，调用 `actor.setCutsceneHidden(true);`。
   - **不要**在 `confirmOpeningStarted` 中修改 `playback.animationTriggerAt`（保持以 `begin` 时刻为基准，与 `StartCutscenePacket` 单程延迟对称抵消）。
3. 新增私有触发方法并在 `onServerTick` 中调用：
   ```java
   private static void triggerPendingAnimation(Playback playback) {
       String animation = playback.pendingAnimation;
       playback.pendingAnimation = null;
       NpcEntity actor = playback.actor;
       if (actor == null || actor.isRemoved() || !actor.isAlive()) {
           playback.hidActor = false;
           return;
       }
       if (playback.hidActor) {
           actor.setCutsceneHidden(false);
           playback.hidActor = false;
       }
       if (animation != null && !animation.isEmpty()) {
           actor.setEmote(animation);
           playback.emoteRevision = actor.emoteRevision();
       }
   }
   ```
   在 `onServerTick` 的 `if / else if` 链末尾加 `else` 分支：
   ```java
   } else if (playback.pendingAnimation != null && playback.level.getGameTime() >= playback.animationTriggerAt) {
       triggerPendingAnimation(playback);
   }
   ```
4. 在 `release(Playback playback, boolean clearEmote)`（约 196–208 行）中确保**无条件恢复隐藏并清空待播动画**：
   ```java
   private static void release(Playback playback, boolean clearEmote) {
       BY_VIEWER.remove(playback.viewer, playback);
       playback.pendingAnimation = null;
       NpcEntity actor = playback.actor;
       if (actor == null) {
           playback.hidActor = false;
           return;
       }
       boolean releasedActor = BY_ACTOR.remove(actor.getUUID(), playback);
       if (releasedActor && !actor.isRemoved()) {
           if (playback.hidActor) {
               actor.setCutsceneHidden(false);
               playback.hidActor = false;
           }
           if (playback.emoteRevision != null
                   && actor.emoteRevision() == playback.emoteRevision
                   && (clearEmote || !NpcEmoteExpiryHandler.hasSchedule(actor, playback.emoteRevision))) {
               actor.clearEmote();
           }
       } else {
           playback.hidActor = false;
       }
   }
   ```
   - 确认所有退出路径（`finish`、`abort`、`cancelFailedSend`、`onPlayerLoggedOut`、替换旧演出）都经过 `release`，绝无遗漏。

### B2. 修改 `src/main/java/com/zonlong/beloong/cg/CgAnimation.java`

1. 新增 import：`java.util.Collections`、`java.util.IdentityHashMap`、`java.util.Set`。
2. 新增静态方法 `totalCutsceneTicks(CutsceneData head)`：
   ```java
   /** 计算过场（含潜在 nextCutscene 链）的实际总时长；任一段时长非正时返回 0。 */
   public static int totalCutsceneTicks(@Nullable CutsceneData head) {
       if (head == null) {
           return 0;
       }
       int total = 0;
       Set<CutsceneData> visited = Collections.newSetFromMap(new IdentityHashMap<>());
       for (CutsceneData cur = head; cur != null && visited.add(cur); cur = cur.getNextCutscene()) {
           int time = cur.getCutsceneTime();
           if (time <= 0) {
               return 0;
           }
           total += time;
       }
       return total;
   }
   ```
3. 将 `protected int viewerInvisibilityTicks()` 修改为接收实际总时长：
   ```java
   /**
    * 过场期间给观察者施加的原版隐身时长（tick）。{@code 0} = 不施加（默认）。
    * 子类应基于 {@code totalCutsceneTicks} 叠加余量，避免修改 CG 时长后漏算。
    */
   protected int viewerInvisibilityTicks(int totalCutsceneTicks) {
       return 0;
   }
   ```
4. 新增两个可覆写钩子：
   ```java
   /** 过场开始后延迟多少 tick 再触发目标 NPC 动画；{@code 0} = 立即触发（默认）。 */
   protected int animationDelayTicks() {
       return 0;
   }

   /** 是否在序章准备及过场开场延迟期间隐藏目标 NPC；默认 {@code false}。 */
   public boolean hidesActorBeforeAnimation() {
       return false;
   }
   ```
5. 更新 `play(...)`（约 150–210 行）：
   - 预检：
     ```java
     int totalTicks = totalCutsceneTicks(data);
     if (data == null || data.getCameraPositions().isEmpty() || totalTicks <= 0) {
         return this.fail(viewer, opening, "empty camera track or nonpositive duration");
     }

     String animation = this.animationName();
     int animationDelay = this.animationDelayTicks();
     boolean hideActor = this.hidesActorBeforeAnimation();
     if ((!animation.isEmpty() || hideActor) && actor == null) {
         return this.fail(viewer, opening, "declared an animation or actor hiding for a target that is not an NPC");
     }
     if (animationDelay < 0 || (!animation.isEmpty() && animationDelay >= totalTicks)) {
         return this.fail(viewer, opening, "invalid animation delay " + animationDelay + " for cutscene length " + totalTicks);
     }
     ```
   - `try` 块中：
     ```java
     boolean delayAnimation = actor != null && !animation.isEmpty() && animationDelay > 0;
     if (!CgCompletionHandler.begin(viewer, sessionId, this.name(), totalTicks,
             this.completionAdvancement(), actor, opening,
             delayAnimation ? animation : null,
             delayAnimation ? animationDelay : 0,
             delayAnimation && hideActor)) {
         return 0;
     }
     if (actor != null && !animation.isEmpty() && !delayAnimation) {
         actor.setEmote(animation);
         CgCompletionHandler.holdEmote(viewer, sessionId, actor.emoteRevision());
     }
     this.applyViewerInvisibility(viewer, totalTicks);

     viewer.connection.send(new CgStartedPayload(sessionId, this.name(), data.getCutsceneTime()));
     FDLibCalls.startCutsceneForPlayer(viewer, data);
     ```
   - 更新 `applyViewerInvisibility(ServerPlayer viewer, int totalCutsceneTicks)`：调用 `int ticks = this.viewerInvisibilityTicks(totalCutsceneTicks);`。
   - 成功日志同时记录 `ticks={}`（输出 `totalTicks`）和 `animationDelay={}`（英文 ASCII）。

### B3. 修改 `src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java`

在 `tickOpening`（约 266–275 行）确认 `opening.actor != null` 之后、发送 `NpcOpeningPreparePayload` 之前，增加 3 行：

```java
if (opening.cutscene.hidesActorBeforeAnimation()) {
    opening.actor.setCutsceneHidden(true);
}
```

---

## 步骤 C · 更新末的登场 CG（任务 1 编排层）

### C1. 修改 `src/main/java/com/zonlong/beloong/cg/instances/MoEntrance.java`

1. 新增 import：
   ```java
   import com.finderfeed.fdlib.init.FDScreenEffects;
   import com.finderfeed.fdlib.systems.screen.screen_effect.instances.datas.ScreenColorData;
   ```
2. 替换时长与隐身常量为以下派生常量（**全部具名，方便后续微调**）：
   ```java
   /** 开头黑场淡入时长（tick）：0 tick 纯黑起步，20 tick = 1.0 秒平滑渐亮。 */
   private static final int FADE_IN_TICKS = 20;

   /** 淡入完全清零后留出的清晰空镜缓冲（tick），吸收 1–2 tick 抖动，确保 descend 零黑场叠加。 */
   private static final int POST_FADE_IN_GAP_TICKS = 2;

   /** 末现身并起播 descend 的时刻（tick）= 22。 */
   private static final int ANIMATION_START_TICK = FADE_IN_TICKS + POST_FADE_IN_GAP_TICKS;

   /** descend 动画原长（tick）：必须严格等于 mo.extra.animation.json 的 animation_length(6s) × 20。 */
   private static final int ANIMATION_DURATION_TICKS = 120;

   /** descend 结束后留出的缓冲（tick），确保客户端完整播完后再开始结尾淡出。 */
   private static final int PRE_FADE_OUT_GAP_TICKS = 2;

   /** 结尾黑场淡出起始时刻（tick）= 144。 */
   private static final int FADE_OUT_START_TICK =
           ANIMATION_START_TICK + ANIMATION_DURATION_TICKS + PRE_FADE_OUT_GAP_TICKS;

   /** 结尾渐黑时长（tick）：1.0 秒从清晰平滑变纯黑。 */
   private static final int FADE_OUT_IN_TICKS = 20;

   /** CG 在纯黑内多延续 2 tick 再结束，确保 stopCutscene() 发生在 alpha=1.0 纯黑遮罩下。 */
   private static final int FADE_OUT_BLACK_HOLD_IN_CG_TICKS = 2;

   /** 结尾纯黑停留时长（tick）：覆盖切回镜头前后共 0.5 秒。 */
   private static final int FADE_OUT_STAY_TICKS = 10;

   /** 切回玩家镜头后从纯黑渐亮回实机画面的时长（tick）：1.0 秒。 */
   private static final int FADE_OUT_RECOVER_TICKS = 20;

   /** 单段 CG 总时长（tick）= 166（8.3 秒）。 */
   private static final int TOTAL_DURATION_TICKS =
           FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + FADE_OUT_BLACK_HOLD_IN_CG_TICKS;

   /** 观察者隐身超出实际 CG 总时长的安全余量（tick）= 20（1.0 秒）。 */
   private static final int INVISIBILITY_MARGIN_TICKS = 20;
   ```
   - 删除旧常量 `DURATION_TICKS` 和 `INVISIBILITY_TICKS`。
   - 保留原有 6 段相对时间点常量 `T_DROP_END = 5`、`T_RISE_START = 16`、`T_RISE_END = 24`、`T_SNAP_START = 44`、`T_SNAP_END = 50`（均以 `descend` 起播为 `0` 基准）。
3. 新增/更新覆写方法：
   ```java
   @Override
   protected int animationDelayTicks() {
       return ANIMATION_START_TICK;
   }

   @Override
   public boolean hidesActorBeforeAnimation() {
       return true;
   }

   @Override
   protected int viewerInvisibilityTicks(int totalCutsceneTicks) {
       return totalCutsceneTicks + INVISIBILITY_MARGIN_TICKS;
   }
   ```
4. 更新 `build(CgContext ctx)`：
   - `.time(TOTAL_DURATION_TICKS)`
   - 保留 `.stopMode(CutsceneData.StopMode.AUTOMATIC)`、`.moveCurveType(CurveType.LINEAR)`、`.timeEasing(EasingType.LINEAR)`、`.lookEasing(EasingType.LINEAR)`。
   - 添加开头与结尾黑场（**严格核对参数顺序 `(tick, effect, data, inTime, stayTime, outTime)`**）：
     ```java
     ScreenColorData black = new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F);
     // 开头：in=0, stay=0, out=FADE_IN_TICKS —— 规避 FDLib ScreenEffect#isStayTime(0) 漏闪 1 帧问题。
     data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR, black, 0, 0, FADE_IN_TICKS);
     // 结尾：descend 完整播完后才开始渐黑，纯黑中归还镜头再渐亮回游戏。
     data.addScreenEffect(FADE_OUT_START_TICK, FDScreenEffects.SCREEN_COLOR, black,
             FADE_OUT_IN_TICKS, FADE_OUT_STAY_TICKS, FADE_OUT_RECOVER_TICKS);
     ```
   - `ctx.track(...)` 第一参数改为 `TOTAL_DURATION_TICKS`，采样间隔仍为 `SAMPLE_STEP = 1`。
5. 更新 `distanceAt(double tick)` 与 `elevationAt(double tick)`：
   ```java
   private static double distanceAt(double tick) {
       double animTick = tick - ANIMATION_START_TICK;
       if (animTick <= T_SNAP_START) {
           return VIEW_DISTANCE_FAR;
       }
       if (animTick >= T_SNAP_END) {
           return VIEW_DISTANCE_NEAR;
       }
       double p = (animTick - T_SNAP_START) / (double) (T_SNAP_END - T_SNAP_START);
       return lerp(VIEW_DISTANCE_FAR, VIEW_DISTANCE_NEAR, FDEasings.easeInOut((float) p));
   }

   private static double elevationAt(double tick) {
       double animTick = tick - ANIMATION_START_TICK;
       if (animTick <= 0.0D) {
           return PITCH_START_DEG;
       }
       if (animTick <= T_DROP_END) {
           double p = animTick / (double) T_DROP_END;
           return lerp(PITCH_START_DEG, PITCH_LOW_DEG, FDEasings.easeOut((float) p));
       }
       if (animTick <= T_RISE_START) {
           return PITCH_LOW_DEG;
       }
       if (animTick <= T_RISE_END) {
           double p = (animTick - T_RISE_START) / (double) (T_RISE_END - T_RISE_START);
           return lerp(PITCH_LOW_DEG, PITCH_HIGH_DEG, FDEasings.easeInOut((float) p));
       }
       if (animTick <= T_SNAP_START) {
           return PITCH_HIGH_DEG;
       }
       if (animTick <= T_SNAP_END) {
           double p = (animTick - T_SNAP_START) / (double) (T_SNAP_END - T_SNAP_START);
           return lerp(PITCH_HIGH_DEG, PITCH_LEVEL_DEG, p);
       }
       return PITCH_LEVEL_DEG;
   }
   ```
   - ⚠️ **必查**：`elevationAt` 里的 `if (animTick <= 0.0D) return PITCH_START_DEG;` 不可省略！

---

## 步骤 D · 龙之生存 + FDLib 过场无头修复（任务 2）

### D1. 新建 `src/main/java/com/zonlong/beloong/mixin/dragonsurvival/CompatDisplayNeckMixin.java`

完整实现如下（严格按项目 Mixin 规范，禁止加 `@Pseudo` 或 `require = 0`）：

```java
package com.zonlong.beloong.mixin.dragonsurvival;

import by.dragonsurvivalteam.dragonsurvival.compat.Compat;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneCameraHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修复 FDLib 过场期间龙之生存模型“无头”问题。
 * <p>
 * 根因：FDLib {@code CutsceneCameraHandler#tickEvent} 在过场期间每 tick 强制将视角设为
 * {@code CameraType.FIRST_PERSON}，同时把相机实体切为离体 {@code ClientCameraEntity}；
 * NeoForge 因而渲染本地玩家实体，而龙之生存 {@code DragonRenderer#preRender} 按
 * {@code RenderingUtils#isFirstPerson} 隐藏了 {@code Neck} 骨骼（连带头部）。
 * <p>
 * 修法：挂接龙之生存官方预留出口 {@link Compat#displayNeck()}，仅在 FDLib 过场激活时返回 {@code true}。
 * 正常第一人称下 {@code isCutsceneActive()} 为 {@code false}，行为完全不变。
 */
@Mixin(value = Compat.class, remap = false)
public abstract class CompatDisplayNeckMixin {

    @Inject(method = "displayNeck", at = @At("HEAD"), cancellable = true, remap = false)
    private static void beloong$displayNeckDuringFdlibCutscene(CallbackInfoReturnable<Boolean> cir) {
        if (CutsceneCameraHandler.isCutsceneActive()) {
            cir.setReturnValue(true);
        }
    }
}
```

### D2. 注册 Mixin 到 `src/main/resources/beloong.mixins.json`

在 `"client"` 数组中（与 `"dragonsurvival.ClientFlightHandlerMixin"` 相邻处）新增一条：

```json
"dragonsurvival.CompatDisplayNeckMixin",
```

确认它**只出现在 `"client"` 数组，不出现在 `"mixins"` 数组**。

---

## 步骤 E · 编译、Mixin 应用期验证与交付检查

在 `D:\Minecraft\BeLoong-Core-NPC` 下按顺序执行以下验证（本机 PowerShell 5.1 禁止用 `&&` 链式拼接，逐条执行并检查 `$LASTEXITCODE`）：

1. **静态自检（提交给用户前逐条核对）**：
   - `git status -sb` 与 `git diff --stat`：确认只改动上述 8 个文件，无多余文件或临时探针。
   - 确认 `NpcEntity.java` 的 `addAdditionalSaveData` / `readAdditionalSaveData` 未出现 `DATA_CG_HIDDEN`。
   - 确认 `CompatDisplayNeckMixin.java` 同时带有 `@Mixin(..., remap = false)` 与 `@Inject(..., remap = false)`，且已登记到 `beloong.mixins.json` 的 `client` 数组。
   - 确认新增日志全为英文 ASCII（无中文日志）。

2. **全新无缓存构建（若遇 Maven 超时按 `AGENTS.md` §二 追加 `--offline`，配置缓存锁冲突时追加 `--no-configuration-cache`）**：
   ```powershell
   .\gradlew.bat build --rerun-tasks --no-build-cache
   ```
   - 必须 **退出码 0**、**编译警告 0 条**。
   - 复核 `build\libs\beloong-<版本>.jar`（按 mtime 取最新，指名文件名），确认 jar 内包含 `com/zonlong/beloong/mixin/dragonsurvival/CompatDisplayNeckMixin.class` 且 `beloong.mixins.json` 含该条目。

3. **客户端启动验证（动过 Mixin 必跑）**：
   ```powershell
   .\gradlew.bat runClient
   ```
   - 启动到主菜单后正常关闭（不要看 `latest.log` 尾部泛洪，按 `AGENTS.md` §二 规则查 `run\crash-reports\*-fml.txt` 确认无崩溃）。
   - 检查 `run\logs\debug.log` 中出现：
     `Mixing dragonsurvival.CompatDisplayNeckMixin from beloong.mixins.json into by.dragonsurvivalteam.dragonsurvival.compat.Compat`
   - 确认 `run\logs\latest.log` 无 `beloong` 相关的 `ERROR`/`FATAL`。

4. **交付报告**：向用户输出带时间戳的证据块（命令、退出码、警告数、目标 JAR 复核、`debug.log` Mixing 命中行）以及下方实机验收清单；**不要自行 `git commit`**。

---

## 步骤 F · 作者实机验收清单

| 编号 | 场景 | 操作 | 期望结果与判据 | 调参旋钮（位于 `MoEntrance.java`） |
| --- | --- | --- | --- | --- |
| 1 | 序章开场淡入与隐藏末 | 进龙宫触发首次序章（或超时后右键锚点重开） | ① 准备期到淡入结束期间看不到末（无模型、无脚底阴影、无地面闪现）；② 0 tick 直接纯黑起步淡入、**无 1 帧白闪**；③ 淡入完全清零后，末才现身并起播 `descend` | `FADE_IN_TICKS`（默认 `20` = 1s，变快调小、变慢调大）；`POST_FADE_IN_GAP_TICKS`（默认 `2`） |
| 2 | `descend` 无损播放 | 完整观看 `descend` 6 秒过程 | `descend` 全程（120 tick）画面完全清晰，**无任何开头或结尾黑场叠加**，原有 6 段运镜（甩镜、抬镜、平视推近）时机与原本一致 | `PRE_FADE_OUT_GAP_TICKS`（默认 `2`） |
| 3 | 结尾黑场淡出与归还镜头 | 观察末落地静止结束后的淡出过程 | ① `descend` 播完后才开始渐黑；② 画面变至 100% 纯黑后镜头切回玩家（**无切镜残影闪跳**）；③ 保持片刻黑屏后平滑渐亮回到可操作状态；④ 正常授予 `beloong:npc/1_0` 且对话窗口可开 | `FADE_OUT_IN_TICKS`（默认 `20`）、`FADE_OUT_STAY_TICKS`（默认 `10`）、`FADE_OUT_RECOVER_TICKS`（默认 `20`） |
| 4 | 玩家全程隐身与防误删 | ① 常规观看完整 CG；② 观看前先喝一瓶更长时长的隐身药水再播 CG | ① 整个 8.3 秒 CG 期间玩家身体全程不可见，结尾切回前不闪现；② 原有长效隐身药水未被错误清除 | `INVISIBILITY_MARGIN_TICKS`（默认 `20`） |
| 5 | `/beloong cg` 命令与中途打断 | ① 对现有末执行 `/beloong cg <target> play mo_entrance`；② 在开头淡入 0.5 秒内执行 `/fdlib fix cutscene` 中断 | ① 正常进入淡入→现身→`descend`→淡出流程；② 中断后末立刻恢复可见，且不会在中断后突然起播 `descend` | — |
| 6 | 龙之生存 + FDLib 过场无头修复 | ① 第一人称龙形态下触发 FDBosses Boss 出场过场（或任意不隐藏玩家的 FDLib 过场）；② 过场结束后回到第一人称 | ① 过场镜头中龙玩家的头部与颈部完整可见（不再无头）；② 过场结束后正常第一人称下龙头仍自动隐藏、不挡视野 | — |
