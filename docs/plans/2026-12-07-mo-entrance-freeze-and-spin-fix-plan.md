# 末的登场 CG 静帧开场、黑场收尾切换与多圈旋转抽搐修复实施计划

> 状态：**待执行**（供 DeepSeek 严格按步骤逐项落地；配套设计：[2026-12-07-mo-entrance-freeze-and-spin-fix-design.md](2026-12-07-mo-entrance-freeze-and-spin-fix-design.md)）
> 工作目录：`D:\Minecraft\BeLoong-Core-NPC`（分支 `NPC`）

---

## ⚠️ 执行纪律与严禁事项（动代码前必读）

为防止偏离设计、过度重构或引入副作用，**必须严格遵守以下红线**：

1. **允许新建 / 修改的文件仅限以下 5 个，禁止改动任何其他文件**：
   - **新建**：`src/main/java/com/zonlong/beloong/client/animation/NpcMainAnimationController.java`
   - **修改**：`src/main/java/com/zonlong/beloong/entity/NpcEntity.java`
   - **修改**：`src/main/java/com/zonlong/beloong/cg/CgAnimation.java`
   - **修改**：`src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java`
   - **修改**：`src/main/java/com/zonlong/beloong/cg/instances/MoEntrance.java`
2. **明确禁止的行为**：
   - ❌ 禁止修改 `NpcRenderer.java`、`NpcPrologueHandler.java`、`NpcClientSyncHandler.java`、`NpcAttackAnimationController.java`、`CompatDisplayNeckMixin.java`、`beloong.mixins.json`、`Config.java`、`BeLoongCore.java`、`build.gradle` 及任何 JSON / 动画资产（`mo.extra.animation.json`）。
   - ❌ 禁止使用 `CutsceneData#nextCutscene` 拼接多段 CG（必须保持单段 `CutsceneData`，否则破坏 `NpcClientSyncHandler` 的结束检测）。
   - ❌ 禁止把 `DATA_EMOTE_PLAYBACK_MODE` 写入 `addAdditionalSaveData` 或 `readAdditionalSaveData`（严禁落盘）。
   - ❌ 禁止在 `NpcEntity#setEmotePlaybackMode(int)` 中递增 `DATA_EMOTE_REVISION`（递增会触发客户端 `forceAnimationReset()` 重新进 `State.TRANSITIONING`，破坏零过渡解冻）。
   - ❌ 禁止在 `NpcEntity` 非 `@OnlyIn(Dist.CLIENT)` 方法体中直接 `new NpcMainAnimationController(...)`（必须走 `this.level().isClientSide()` 判断 + `@OnlyIn(Dist.CLIENT)` 工厂方法，与 `createBlendedAttackController()` 完全同构）。
   - ❌ 禁止改动 `NpcMainAnimationController` 中 `point.keyFrame() != null` 的骨骼队列（只归一化 `keyFrame == null` 的切换过渡点，严禁篡改动画本体内的多圈旋转关键帧）。
   - ❌ 禁止在 `MoEntrance#build` 中省略那 2 条 `(0, 0, OPENING_BLACK_STAY_TICKS)` 首帧遮蔽补丁（FDLib `ScreenEffect#isStayTime(0)` 有上游 `time > 0` 缺陷，缺少补丁会导致第 0 tick 闪白）。
   - ❌ 禁止在 `MoEntrance#viewerInvisibilityTicks(int totalTicks)` 中写死常数，必须保持 `return totalTicks + INVISIBILITY_MARGIN_TICKS;`；禁止在任何结束/中止路径手动 `removeEffect(MobEffects.INVISIBILITY)`。
   - ❌ 禁止修改 `D:\Minecraft\开源模组参考文件\`、`D:\Minecraft\闭源模组解压文件\` 或整合包目录；禁止执行 `git commit` 或 `git push`。
3. **项目硬规范**：
   - 所有新增/修改的日志必须为**英文 ASCII**，格式 `[BeLoong] <subsystem>: <message>`，且占位符 `{}` 数量与参数数量严格一致；中文只写进注释与 javadoc。
   - 本次**不涉及**任何 Mixin 文件修改，因此构建验证只需 `.\gradlew.bat build --rerun-tasks --no-build-cache --no-configuration-cache --console=plain`，要求退出码 `0` 且编译警告数为 **0**。

---

## 步骤 1 · 新建客户端主动画控制器（动态冻结 / 无缝解冻 / 最短角归一化）

### 新建 `src/main/java/com/zonlong/beloong/client/animation/NpcMainAnimationController.java`

完整写入以下内容（不要增删功能或修改类名/包名）：

```java
package com.zonlong.beloong.client.animation;

import com.zonlong.beloong.entity.NpcEntity;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.keyframe.AnimationPoint;
import software.bernie.geckolib.animation.keyframe.AnimationPointQueue;
import software.bernie.geckolib.animation.keyframe.BoneAnimationQueue;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

import java.util.Map;

/**
 * NPC 主动画控制器（客户端专用）。
 * <ul>
 *   <li>CG 首帧定格时通过 {@code animationSpeedModifier = 0.0} 将时钟钉死在 {@code 0.00s}，
 *       解冻当帧置 {@code shouldResetTick = true} 在 {@link State#RUNNING} 中零过渡起播；</li>
 *   <li>姿态切换处于 {@link State#TRANSITIONING} 且 {@code transitionLength > 0} 时，
 *       将每根骨骼旋转过渡点的起始角归一化到目标角 {@code [-π, +π]} 范围内，
 *       根治多圈旋转动画（如 {@code descend}）切回 {@code idle} 时的多圈高速倒转。</li>
 * </ul>
 */
public final class NpcMainAnimationController extends AnimationController<NpcEntity> {
    private static final double TWO_PI = Math.PI * 2.0D;

    private boolean wasFrozen;

    public NpcMainAnimationController(NpcEntity npc, String name, int transitionTickTime,
                                      AnimationStateHandler<NpcEntity> stateHandler) {
        super(npc, name, transitionTickTime, stateHandler);
        this.setAnimationSpeedHandler(animatable -> animatable.isEmoteFrozen() ? 0.0D : 1.0D);
    }

    @Override
    public void process(GeoModel<NpcEntity> model, AnimationState<NpcEntity> state, Map<String, GeoBone> bones,
                        Map<String, BoneSnapshot> snapshots, double seekTime, boolean crashWhenCantFindBone) {
        boolean nowFrozen = this.animatable.isEmoteFrozen();
        if (this.wasFrozen && !nowFrozen && this.getAnimationState() == State.RUNNING) {
            this.shouldResetTick = true;
        }
        this.wasFrozen = nowFrozen;

        super.process(model, state, bones, snapshots, seekTime, crashWhenCantFindBone);

        if (this.getAnimationState() == State.TRANSITIONING && this.transitionLength > 0.0D) {
            for (BoneAnimationQueue queue : this.getBoneAnimationQueues().values()) {
                wrapTransitionRotation(queue.rotationXQueue());
                wrapTransitionRotation(queue.rotationYQueue());
                wrapTransitionRotation(queue.rotationZQueue());
            }
        }
    }

    private static void wrapTransitionRotation(AnimationPointQueue queue) {
        AnimationPoint point = queue.peekFirst();
        if (point == null || point.keyFrame() != null) {
            return;
        }
        double end = point.animationEndValue();
        double wrappedStart = end + wrapRadians(point.animationStartValue() - end);
        if (wrappedStart != point.animationStartValue()) {
            queue.removeFirst();
            queue.addFirst(new AnimationPoint(
                    null, point.currentTick(), point.transitionLength(), wrappedStart, end));
        }
    }

    private static double wrapRadians(double angle) {
        return angle - TWO_PI * Math.rint(angle / TWO_PI);
    }
}
```

---

## 步骤 2 · 扩展 `NpcEntity` 表情播放模式与主控制器接入

### 修改 `src/main/java/com/zonlong/beloong/entity/NpcEntity.java`

严格按以下 6 处修改，不碰无关代码：

1. **新增 import**（紧挨第 7 行 `import com.zonlong.beloong.client.animation.NpcAttackAnimationController;`）：
   ```java
   import com.zonlong.beloong.client.animation.NpcMainAnimationController;
   ```

2. **新增表情播放模式常量与同步数据键**（放在 `DATA_EMOTE_REVISION` 定义约 451–452 行紧下方、`DATA_CG_HIDDEN` 上方）：
   ```java
   /** 常规表情播放模式：使用默认过渡、申报动画时长并在本地到期后切回基础姿态。 */
   public static final int EMOTE_MODE_NORMAL = 0;
   /** CG 开场首帧定格模式：零过渡直达第 0 帧且播速为 0，不上报时长、不本地到期。 */
   public static final int EMOTE_MODE_FROZEN_FIRST_FRAME = 1;
   /** CG 正式播放并保持末帧模式：零过渡起播，播完后保持最后一帧直至服务端显式清除。 */
   public static final int EMOTE_MODE_CG_PLAY_AND_HOLD = 2;

   /** 表情播放模式（瞬态同步数据，不落盘；取值见 {@code EMOTE_MODE_*}）。 */
   private static final EntityDataAccessor<Integer> DATA_EMOTE_PLAYBACK_MODE =
           SynchedEntityData.defineId(NpcEntity.class, EntityDataSerializers.INT);
   ```

3. **在 `defineSynchedData(SynchedEntityData.Builder builder)`（约 592–601 行）注册默认值**：
   在 `builder.define(DATA_EMOTE_REVISION, 0);` 紧下方追加：
   ```java
   builder.define(DATA_EMOTE_PLAYBACK_MODE, EMOTE_MODE_NORMAL);
   ```
   > 确认：`addAdditionalSaveData` 与 `readAdditionalSaveData` **均不得引用** `DATA_EMOTE_PLAYBACK_MODE`。

4. **更新表情读写方法**（约 965–978 行）：
   将原有的 `setEmote(String animationName)` 改为委托给双参重载，并新增以下方法（**保持原有 `clearEmote()` 与 `setEmote(String)` 的对外行为完全兼容**）：
   ```java
   public void setEmote(String animationName) {
       this.setEmote(animationName, EMOTE_MODE_NORMAL);
   }

   /**
    * 设置表情与播放模式。<b>只在服务端生效</b>（{@code playbackMode} 取值见 {@code EMOTE_MODE_*}）。
    * 空动画名会强制把播放模式复位为 {@link #EMOTE_MODE_NORMAL}。
    */
   public void setEmote(String animationName, int playbackMode) {
       if (this.level().isClientSide()) {
           return;
       }
       String normalized = animationName == null ? "" : animationName;
       int resolvedMode = normalized.isEmpty() ? EMOTE_MODE_NORMAL : normalizeEmotePlaybackMode(playbackMode);
       this.entityData.set(DATA_EMOTE, normalized);
       this.entityData.set(DATA_EMOTE_PLAYBACK_MODE, resolvedMode);
       this.entityData.set(DATA_EMOTE_REVISION, this.emoteRevision() + 1);
       this.emoteSetAt = this.level().getGameTime();
       NpcEmoteExpiryHandler.cancel(this);
   }

   /**
    * 仅切换当前表情的播放模式（不递增 {@link #DATA_EMOTE_REVISION}），供 CG 将首帧定格无缝解冻为播放态。
    * 仅服务端生效；当前无表情时强制归零。
    */
   public void setEmotePlaybackMode(int playbackMode) {
       if (this.level().isClientSide()) {
           return;
       }
       if (this.emote().isEmpty()) {
           this.entityData.set(DATA_EMOTE_PLAYBACK_MODE, EMOTE_MODE_NORMAL);
           return;
       }
       this.entityData.set(DATA_EMOTE_PLAYBACK_MODE, normalizeEmotePlaybackMode(playbackMode));
   }

   /** 当前表情播放模式（双端可读）。 */
   public int emotePlaybackMode() {
       return this.entityData.get(DATA_EMOTE_PLAYBACK_MODE);
   }

   /** 当前是否处于 CG 首帧定格态（播速应为 0）。 */
   public boolean isEmoteFrozen() {
       return this.emotePlaybackMode() == EMOTE_MODE_FROZEN_FIRST_FRAME && !this.emote().isEmpty();
   }

   /** 当前是否处于 CG 正式播放并保持末帧态。 */
   public boolean isEmoteCgHeld() {
       return this.emotePlaybackMode() == EMOTE_MODE_CG_PLAY_AND_HOLD && !this.emote().isEmpty();
   }

   private static int normalizeEmotePlaybackMode(int mode) {
       return mode == EMOTE_MODE_FROZEN_FIRST_FRAME || mode == EMOTE_MODE_CG_PLAY_AND_HOLD
               ? mode : EMOTE_MODE_NORMAL;
   }
   ```
   > 确认：`clearEmote()` 调 `this.setEmote("")`，`resetToDefault()` 调 `this.clearEmote()`，两者均自动将 `DATA_EMOTE_PLAYBACK_MODE` 复位为 `EMOTE_MODE_NORMAL`。

5. **修改 `registerControllers`（约 1873–1920 行）**：
   把匿名 `"main"` 控制器的 lambda 提取为 `AnimationController.AnimationStateHandler<NpcEntity> mainHandler`，客户端走 `@OnlyIn(Dist.CLIENT)` 工厂方法构造 `NpcMainAnimationController`，专用服务端回退普通 `AnimationController`：
   ```java
   AnimationController.AnimationStateHandler<NpcEntity> mainHandler = state -> {
       NpcEntity npc = state.getAnimatable();
       RawAnimation emote = npc.activeEmoteAnimation(state.getController());
       if (emote != null) {
           return state.setAndContinue(emote);
       }

       // 同一帧直接选回基础姿态，表情到期、停止或缺失时都不留空档。
       state.getController().transitionLength(npc.animationTransitionTicks());
       RawAnimation posed = posedAnimations.get(npc.state());
       if (posed != null) {
           return state.setAndContinue(posed);
       }
       if (!state.isMoving()) {
           return state.setAndContinue(idle);
       }
       boolean speedBoosted = npc.getAttributeValue(Attributes.MOVEMENT_SPEED)
               > npc.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
       return state.setAndContinue(speedBoosted ? run : walk);
   };
   if (this.level().isClientSide()) {
       controllers.add(this.createMainController(mainHandler));
   } else {
       controllers.add(new AnimationController<>(this, "main", this.animationTransitionTicks(), mainHandler));
   }
   ```
   并在 `createBlendedAttackController()` 上方紧邻新增：
   ```java
   @OnlyIn(Dist.CLIENT)
   private AnimationController<NpcEntity> createMainController(
           AnimationController.AnimationStateHandler<NpcEntity> handler) {
       return new NpcMainAnimationController(this, "main", this.animationTransitionTicks(), handler);
   }
   ```

6. **修改 `activeEmoteAnimation(AnimationController<NpcEntity> controller)`（约 1923–1967 行）**：
   在 `if (replay) { ... }` 块之后、`boolean manualAttack = ...` 之前，插入 CG 托管模式分支：
   ```java
   int mode = this.emotePlaybackMode();
   if (mode == EMOTE_MODE_FROZEN_FIRST_FRAME || mode == EMOTE_MODE_CG_PLAY_AND_HOLD) {
       // CG 托管模式：零过渡直接就位/起播，不上报时长、不触发本地到期，
       // 播完后由 thenPlayAndHold 保持末帧直至服务端在结尾黑场或早退时显式 clearEmote()。
       controller.transitionLength(0);
       return RawAnimation.begin().thenPlayAndHold(name);
   }
   ```
   `EMOTE_MODE_NORMAL` 下方的原有代码一字不动。

---

## 步骤 3 · 扩展 `CgAnimation` 生命周期钩子与预检

### 修改 `src/main/java/com/zonlong/beloong/cg/CgAnimation.java`

1. **新增两个默认钩子方法**（放在 `hidesActorBeforeAnimation()` 约 192–194 行紧下方）：
   ```java
   /**
    * 演员现身后、正式开播动画前是否将动画定格在第 0 帧（默认 {@code false}）。
    * <p>
    * 为 {@code true} 时，必须同时满足 {@link #hidesActorBeforeAnimation()} 为 {@code true}、
    * {@link #animationName()} 非空，且 {@link #actorRevealDelayTicks()} &lt; {@link #animationDelayTicks()}。
    */
   public boolean freezesFirstFrameBeforeAnimation() {
       return false;
   }

   /**
    * CG 托管表情时，由服务端在过场内主动清除表情切回基础姿态的延迟（tick）。{@code 0} = 不启用（默认）。
    * <p>
    * 设为正值时，动画以 {@link NpcEntity#EMOTE_MODE_CG_PLAY_AND_HOLD} 播放并在播完后保持最后一帧，
    * 直到过场开始后第 {@code emoteClearDelayTicks()} tick（通常位于结尾纯黑遮罩内）才清除表情。
    */
   public int emoteClearDelayTicks() {
       return 0;
   }
   ```

2. **在 `play(...)`（约 236–289 行）增加 fail-closed 预检并传参给 `CgCompletionHandler.begin(...)`**：
   在现有 `if (hidesActor && !animation.isEmpty() && revealDelay > animationDelay)` 校验之后紧接着增加：
   ```java
   boolean freezeFirstFrame = this.freezesFirstFrameBeforeAnimation();
   if (freezeFirstFrame && (animation.isEmpty() || !hidesActor || revealDelay >= animationDelay)) {
       return this.fail(viewer, opening,
               "freezeFirstFrame requires a non-empty animation, actor hiding, and revealDelay < animationDelay");
   }
   int emoteClearDelay = this.emoteClearDelayTicks();
   if (emoteClearDelay < 0) {
       return this.fail(viewer, opening,
               "emote clear delay " + emoteClearDelay + " must not be negative");
   }
   if (emoteClearDelay > 0) {
       if (animation.isEmpty()) {
           return this.fail(viewer, opening,
                   "declared emote clear delay " + emoteClearDelay + " without an animation");
       }
       if (emoteClearDelay <= animationDelay || emoteClearDelay >= totalTicks) {
           return this.fail(viewer, opening,
                   "emote clear delay " + emoteClearDelay + " must be strictly between animation delay "
                           + animationDelay + " and total duration " + totalTicks);
       }
   }
   ```
   然后计算：
   ```java
   boolean delayAnimation = animationDelay > 0 && !animation.isEmpty();
   long now = viewer.serverLevel().getGameTime();
   long revealAt = hidesActor ? now + revealDelay : 0L;
   long animationTriggerAt = delayAnimation ? now + animationDelay : 0L;
   long emoteClearAt = emoteClearDelay > 0 ? now + emoteClearDelay : 0L;
   BeLoongCore.LOGGER.debug(
           "[BeLoong] cg '{}': prepared totalTicks={}, revealDelay={}, animationDelay={}, emoteClearDelay={}, hideActor={}, freezeFirstFrame={}",
           this.name(), totalTicks, revealDelay, delayAnimation ? animationDelay : 0,
           emoteClearDelay, hidesActor, freezeFirstFrame);
   ```
   调用 `CgCompletionHandler.begin(...)`：
   ```java
   if (!CgCompletionHandler.begin(viewer, sessionId, this.name(), totalTicks,
           this.completionAdvancement(), actor, opening,
           delayAnimation ? animation : null, animationTriggerAt,
           hidesActor, revealAt, freezeFirstFrame, emoteClearAt)) {
       return 0;
   }
   if (actor != null && !animation.isEmpty() && !delayAnimation) {
       int mode = emoteClearDelay > 0
               ? NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD
               : NpcEntity.EMOTE_MODE_NORMAL;
       actor.setEmote(animation, mode);
       CgCompletionHandler.holdEmote(viewer, sessionId, actor.emoteRevision());
   }
   ```
   并同步更新末尾 `LOGGER.info`（确保 `{}` 占位符数量与参数数量严格相等，共 12 个）：
   ```java
   BeLoongCore.LOGGER.info(
           "[BeLoong] cg '{}' playing for {} on {} (animation='{}', anchor={}, anchorToViewer={}, cameraPos={}, keys={}, ticks={}, revealDelay={}, animationDelay={}, emoteClearDelay={})",
           this.name(), viewer.getGameProfile().getName(), target.getType(), animation,
           ctx.anchor(), ctx.anchorToViewer(), data.getCameraPositions().getFirst().getPos(),
           data.getCameraPositions().size(), totalTicks, revealDelay,
           delayAnimation ? animationDelay : 0, emoteClearDelay);
   ```

---

## 步骤 4 · 扩展 `CgCompletionHandler` 三段式调度与全出口清理

### 修改 `src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java`

1. **在 `Playback` 内部类（约 28–64 行）新增字段与构造参数**：
   新增字段：
   ```java
   /** 演员现身时是否先以第 0 帧静止定格等待解冻。 */
   private final boolean freezeFirstFrame;
   /** 动画播完后是否保持末帧直至服务端在黑场内清除。 */
   private final boolean holdLastFrame;
   /** 本场 CG 是否接管了表情的完整生命周期（任意退出口均须清除表情）。 */
   private final boolean managesEmoteLifecycle;
   /** 服务端在结尾纯黑内主动清除表情的游戏时刻（tick）；0 表示不定时清除。 */
   private final long emoteClearAt;
   /** 是否仍有待执行的定时清除表情任务。 */
   private boolean emoteClearPending;
   ```
   构造器签名更新为：
   ```java
   private Playback(ServerPlayer viewer, UUID id, String name, int durationTicks,
                    @Nullable ResourceLocation advancement, @Nullable NpcEntity actor, boolean opening,
                    @Nullable String pendingAnimation, long animationTriggerAt,
                    boolean hidActor, long revealAt, boolean freezeFirstFrame, long emoteClearAt) {
       this.id = id;
       this.viewer = viewer.getUUID();
       this.level = viewer.serverLevel();
       this.name = name;
       this.durationTicks = durationTicks;
       this.advancement = advancement;
       this.actor = actor;
       this.awaitingOpeningConfirmation = opening;
       this.pendingAnimation = pendingAnimation;
       this.animationTriggerAt = animationTriggerAt;
       this.hidActor = hidActor;
       this.revealAt = revealAt;
       this.freezeFirstFrame = freezeFirstFrame;
       this.holdLastFrame = emoteClearAt > 0L;
       this.managesEmoteLifecycle = freezeFirstFrame || emoteClearAt > 0L;
       this.emoteClearAt = emoteClearAt;
       this.emoteClearPending = emoteClearAt > 0L;
       this.refreshDeadline();
   }
   ```

2. **更新 `begin(...)` 签名（约 85–115 行）**：
   ```java
   static boolean begin(ServerPlayer viewer, UUID id, String name, int durationTicks,
                        @Nullable ResourceLocation advancement, @Nullable NpcEntity actor, boolean opening,
                        @Nullable String pendingAnimation, long animationTriggerAt,
                        boolean hideActor, long revealAt, boolean freezeFirstFrame, long emoteClearAt)
   ```
   构造 `Playback` 时透传 `freezeFirstFrame, emoteClearAt`（注意：不要在 `confirmOpeningStarted` 中修改 `revealAt`、`animationTriggerAt` 或 `emoteClearAt`）。

3. **更新 `revealActor(Playback playback)`（约 125–134 行）**：
   先写入第 0 帧定格表情、再解除隐藏，确保客户端解除隐藏当帧就已处于 `descend[0]`：
   ```java
   /** 到点解除演员的过场隐藏标记；若启用首帧定格则同 tick 写入第 0 帧定格。 */
   private static void revealActor(Playback playback) {
       playback.hidActor = false;
       NpcEntity actor = playback.actor;
       if (actor == null || actor.isRemoved() || !actor.isAlive()) {
           return;
       }
       if (playback.freezeFirstFrame && playback.pendingAnimation != null) {
           actor.setEmote(playback.pendingAnimation, NpcEntity.EMOTE_MODE_FROZEN_FIRST_FRAME);
           playback.emoteRevision = actor.emoteRevision();
       }
       actor.setCutsceneHidden(false);
       BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': revealed actor {} (freezeFirstFrame={})",
               playback.name, actor.getUUID(), playback.freezeFirstFrame);
   }
   ```

4. **更新 `triggerPendingAnimation(Playback playback)`（约 137–153 行）**：
   若该演员正处于本场 CG 写入的首帧定格态且 `emoteRevision` 与动画名一致，则仅调 `setEmotePlaybackMode(playMode)` 无缝解冻（不递增 revision）；否则回退 `setEmote(animation, playMode)`：
   ```java
   /** 到点触发被推迟的表情动画；若已首帧定格则仅切播放模式无缝解冻。 */
   private static void triggerPendingAnimation(Playback playback) {
       NpcEntity actor = playback.actor;
       String animation = playback.pendingAnimation;
       playback.pendingAnimation = null;
       if (actor == null || animation == null || actor.isRemoved() || !actor.isAlive()) {
           playback.hidActor = false;
           return;
       }
       int playMode = playback.holdLastFrame
               ? NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD
               : NpcEntity.EMOTE_MODE_NORMAL;
       if (playback.hidActor) {
           actor.setCutsceneHidden(false);
           playback.hidActor = false;
       }
       if (playback.freezeFirstFrame
               && playback.emoteRevision != null
               && actor.emoteRevision() == playback.emoteRevision
               && animation.equals(actor.emote())) {
           actor.setEmotePlaybackMode(playMode);
       } else {
           actor.setEmote(animation, playMode);
           playback.emoteRevision = actor.emoteRevision();
       }
       BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': deferred animation '{}' started on {} (mode={})",
               playback.name, animation, actor.getUUID(), playMode);
   }
   ```

5. **新增 `clearManagedEmote(Playback playback)`**（紧接在 `triggerPendingAnimation` 下方）：
   ```java
   /** 在结尾纯黑遮罩内主动清除 CG 托管表情，让演员在黑场中切回基础姿态。 */
   private static void clearManagedEmote(Playback playback) {
       playback.emoteClearPending = false;
       NpcEntity actor = playback.actor;
       if (actor == null || actor.isRemoved() || !actor.isAlive()) {
           return;
       }
       if (playback.emoteRevision != null && actor.emoteRevision() == playback.emoteRevision) {
           actor.clearEmote();
           BeLoongCore.LOGGER.debug("[BeLoong] cg '{}': cleared managed emote on {}",
                   playback.name, actor.getUUID());
       }
   }
   ```

6. **更新 `release(Playback playback, boolean clearEmote)`（约 247–271 行）**：
   - 在 `playback.pendingAnimation = null;` 紧下方增加：`playback.emoteClearPending = false;`
   - 将清除表情的条件更新为：
     ```java
     if (playback.emoteRevision != null
             && actor.emoteRevision() == playback.emoteRevision
             && (clearEmote || playback.managesEmoteLifecycle
                     || !NpcEmoteExpiryHandler.hasSchedule(actor, playback.emoteRevision))) {
         actor.clearEmote();
     }
     ```
   > 原理：若 CG 在 `EMOTE_CLEAR_TICK` 之前被客户端早退（例如 `/fdlib fix cutscene`、掉线或卡顿提前发 `CgFinishedPayload`），`playback.managesEmoteLifecycle` 为 `true` 确保无条件 `clearEmote()`，绝不留下永久定格在空中或末帧的 NPC；若 `EMOTE_CLEAR_TICK` 已执行过，`actor.emoteRevision()` 已递增不再等于 `playback.emoteRevision`，不会重复清除。

7. **更新 `onServerTick`（约 328–335 行）**：
   保留 `deadline` 检查在前的顺序，在 `else` 分支追加第 3 段定时清除：
   ```java
   long now = playback.level.getGameTime();
   if (playback.hidActor && now >= playback.revealAt) {
       revealActor(playback);
   }
   if (playback.pendingAnimation != null && now >= playback.animationTriggerAt) {
       triggerPendingAnimation(playback);
   }
   if (playback.emoteClearPending && now >= playback.emoteClearAt) {
       clearManagedEmote(playback);
   }
   ```

---

## 步骤 5 · 更新 `MoEntrance` 时间轴、双层首帧防闪黑场与运镜曲线

### 修改 `src/main/java/com/zonlong/beloong/cg/instances/MoEntrance.java`

1. **更新顶部类注释中的时间轴与相机分段说明**，与下方实际常量保持一致（总长 `186 tick = 9.3 秒`，隐身 `206 tick = 10.3 秒`）。

2. **替换淡入/淡出时间轴常量与机位距离常量**（约 122–209 行）：
   删除旧常量 `FADE_IN_START_TICK`、`FADE_IN_DARKEN_TICKS`、`FADE_IN_BLACK_STAY_TICKS`、`FADE_IN_CLEAR_TICKS`、`POST_FADE_IN_GAP_TICKS`、`VIEW_DISTANCE_NEAR`，替换为以下精确常量：
   ```java
   // ===================== 淡入 / 淡出时间轴（tick）=====================

   /** 开场纯黑时长：0 tick 起直接全黑 1.0 秒（末隐藏，第 18 tick 现身并定格在 descend[0]）。 */
   private static final int OPENING_BLACK_STAY_TICKS = 20;

   /** 末现身并进入第 0 帧定格的时刻：开场纯黑结束前 2 tick，确保亮入前已稳定渲染到第 0 帧。 */
   private static final int ACTOR_REVEAL_TICK = OPENING_BLACK_STAY_TICKS - 2;

   /** 开场黑场消退时长：纯黑 → 透明（1.0 秒；期间末保持 descend[0] 静止，机位 8.6 → 8.0 格轻推）。 */
   private static final int OPENING_FADE_OUT_TICKS = 20;

   /** 黑场完全消退后、破冻开播前的透明缓冲（0.1 秒），确保 descend 零黑场叠加。 */
   private static final int POST_OPENING_GAP_TICKS = 2;

   /** 登场动画破冻起播时刻（= 20 + 20 + 2 = 42）。 */
   private static final int ANIMATION_START_TICK =
           OPENING_BLACK_STAY_TICKS + OPENING_FADE_OUT_TICKS + POST_OPENING_GAP_TICKS;

   /** 动画结束后、结尾淡出开始前的间隔（末保持 descend 末帧）。 */
   private static final int PRE_FADE_OUT_GAP_TICKS = 2;

   /** 结尾淡出开始时刻：透明 → 纯黑（= 42 + 120 + 2 = 164；全程保持 descend 末帧）。 */
   private static final int FADE_OUT_START_TICK =
           ANIMATION_START_TICK + ANIMATION_DURATION_TICKS + PRE_FADE_OUT_GAP_TICKS;

   /** 结尾淡出（透明 → 纯黑）用时（1.0 秒）。 */
   private static final int FADE_OUT_IN_TICKS = 20;

   /** 服务端在结尾 100% 纯黑遮罩内清除 descend 切回 idle 的时刻（= 164 + 20 + 1 = 185）。 */
   private static final int EMOTE_CLEAR_TICK = FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + 1;

   /** CG 在达到纯黑后再保留的 tick 数，确保在纯黑遮罩内结束并归还镜头。 */
   private static final int FADE_OUT_BLACK_HOLD_IN_CG_TICKS = 2;

   /** 结尾纯黑总停留时间（fdlib 侧独立计时；归还镜头后剩余约 8 tick 纯黑盖住 5 tick 回 idle 过渡）。 */
   private static final int FADE_OUT_STAY_TICKS = 10;

   /** 结尾黑场从纯黑恢复到透明的用时（fdlib 侧独立计时，1.0 秒）。 */
   private static final int FADE_OUT_RECOVER_TICKS = 20;

   /**
    * 整条过场时长（tick）＝ 开场纯黑 20 + 消退 20 + 缓冲 2 + 动画 120 + 缓冲 2 + 淡出 20 + 纯黑保持 2 = 186。
    */
   private static final int TOTAL_DURATION_TICKS =
           FADE_OUT_START_TICK + FADE_OUT_IN_TICKS + FADE_OUT_BLACK_HOLD_IN_CG_TICKS;

   /** 玩家隐身在整条过场结束后再多留的 tick 数（206 tick = 10.3 秒）。 */
   private static final int INVISIBILITY_MARGIN_TICKS = 20;
   ```
   机位距离常量（保留 `PITCH_LOW_DEG = 24.75D`、`PITCH_HIGH_DEG = 46.0D`、`PITCH_LEVEL_DEG = 0.0D`、`T_RISE_START = 16`、`T_RISE_END = 24`、`T_SNAP_START = 44`、`T_SNAP_END = 50`）：
   ```java
   // ===================== 机位 =====================

   /** 开场纯黑与亮入起点距离（格）：亮入 1.0 秒内由 8.6 轻推至 8.0 格（选项 A）。 */
   private static final double VIEW_DISTANCE_INTRO = 8.6D;

   /** 主体演出前段（anim 0–44）距离（格）。 */
   private static final double VIEW_DISTANCE_FAR = 8.0D;

   /** 下坠推近到位距离（格，anim 50）。 */
   private static final double VIEW_DISTANCE_LAND = 3.5D;

   /** 后段慢推终点与收尾末帧近景距离（格，anim 120 及结尾淡出）。 */
   private static final double VIEW_DISTANCE_FINAL = 2.8D;
   ```

3. **新增两个钩子覆写**（放在 `hidesActorBeforeAnimation()` 紧下方）：
   ```java
   /** 演员在开场纯黑中现身时即定格在 descend 第 0 帧，亮入后再无缝破冻起播。 */
   @Override
   public boolean freezesFirstFrameBeforeAnimation() {
       return true;
   }

   /** 动画播完后保持末帧进入结尾黑场，于第 185 tick（100% 纯黑遮罩内）切回 idle。 */
   @Override
   public int emoteClearDelayTicks() {
       return EMOTE_CLEAR_TICK;
   }
   ```
   并确认 `viewerInvisibilityTicks(int totalTicks)` 保持：
   ```java
   @Override
   protected int viewerInvisibilityTicks(int totalTicks) {
       return totalTicks + INVISIBILITY_MARGIN_TICKS;
   }
   ```

4. **更新 `build(CgContext ctx)` 中的黑场配置**（约 314–322 行）：
   ```java
   // 开场主黑场：tick 1..20 纯黑 1.0，tick 21..40 用 1.0 秒线性消退至透明。
   data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
           new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
           0, OPENING_BLACK_STAY_TICKS, OPENING_FADE_OUT_TICKS);
   // 首帧遮蔽补丁 ×2：绕开 FDLib ScreenEffect#isStayTime(0) 的 time > 0 缺陷（消除第 0 tick 50ms 漏闪）。
   // tick 0 合并遮蔽率 99.75%，tick 1..19 被主黑场 1.0 盖住，tick 20 结束自动移除，不影响主黑场消退。
   data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
           new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
           0, 0, OPENING_BLACK_STAY_TICKS);
   data.addScreenEffect(0, FDScreenEffects.SCREEN_COLOR,
           new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
           0, 0, OPENING_BLACK_STAY_TICKS);
   // 收场：保持 descend 末帧透明 → 纯黑（1.0s），tick 185 在纯黑内切回 idle，
   // tick 186 在纯黑内结束 CG，随后 fdlib 继续 hold 约 8 tick 盖住过渡再用 1.0s 渐亮。
   data.addScreenEffect(FADE_OUT_START_TICK, FDScreenEffects.SCREEN_COLOR,
           new ScreenColorData(0.0F, 0.0F, 0.0F, 1.0F),
           FADE_OUT_IN_TICKS, FADE_OUT_STAY_TICKS, FADE_OUT_RECOVER_TICKS);
   ```

5. **替换 `distanceAt(double tick)` 与 `elevationAt(double tick)`**（约 332–378 行）：
   ```java
   private static double distanceAt(double tick) {
       if (tick <= OPENING_BLACK_STAY_TICKS) {
           return VIEW_DISTANCE_INTRO;
       }
       int openingClearEnd = OPENING_BLACK_STAY_TICKS + OPENING_FADE_OUT_TICKS;
       if (tick < openingClearEnd) {
           double p = (tick - OPENING_BLACK_STAY_TICKS) / (double) OPENING_FADE_OUT_TICKS;
           return lerp(VIEW_DISTANCE_INTRO, VIEW_DISTANCE_FAR, FDEasings.easeOut((float) p));
       }
       double animTick = tick - ANIMATION_START_TICK;
       if (animTick <= T_SNAP_START) {
           return VIEW_DISTANCE_FAR;
       }
       if (animTick < T_SNAP_END) {
           double p = (animTick - T_SNAP_START) / (double) (T_SNAP_END - T_SNAP_START);
           return lerp(VIEW_DISTANCE_FAR, VIEW_DISTANCE_LAND, FDEasings.easeInOut((float) p));
       }
       if (animTick < ANIMATION_DURATION_TICKS) {
           double p = (animTick - T_SNAP_END) / (double) (ANIMATION_DURATION_TICKS - T_SNAP_END);
           return lerp(VIEW_DISTANCE_LAND, VIEW_DISTANCE_FINAL, FDEasings.easeOut((float) p));
       }
       return VIEW_DISTANCE_FINAL;
   }

   private static double elevationAt(double tick) {
       double animTick = tick - ANIMATION_START_TICK;
       // 开场全黑、定格亮入、透明缓冲与主体演出 0–16 tick 全程保持仰角 24.75°。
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

---

## 步骤 6 · 必做自检与构建验证（交付前必须全部执行并给出真实输出）

在 `D:\Minecraft\BeLoong-Core-NPC` 下用 Windows PowerShell 5.1 依次执行以下命令（禁止使用 `&&`）：

1. **检查改动文件集合是否严格限于 5 个目标文件**（连同此前未提交的文档）：
   ```powershell
   Set-Location D:\Minecraft\BeLoong-Core-NPC
   git status --short
   ```
   确认没有误改允许名单之外的任何源码/配置/资源文件。

2. **执行无缓存完整构建**（必须使用项目自带 `gradlew.bat`）：
   ```powershell
   Set-Location D:\Minecraft\BeLoong-Core-NPC
   .\gradlew.bat build --rerun-tasks --no-build-cache --no-configuration-cache --console=plain
   ```
   验收硬标准：
   - 退出码必须为 `0`（`BUILD SUCCESSFUL`）；
   - 编译警告（`warning:` / `deprecated`）数量必须为 **0**；
   - 确认输出 JAR `build\libs\beloong-1.1.1.jar` 已重新生成（核对修改时间与大小）：
     ```powershell
     Get-Item D:\Minecraft\BeLoong-Core-NPC\build\libs\beloong-1.1.1.jar | Format-List FullName,Length,LastWriteTime
     ```

3. **汇报要求**：
   - 只报告实际执行的改动、构建结果、警告数与 JAR 信息；
   - **不要执行 `git commit` 或 `git push`**，把工作区改动留给审阅。
