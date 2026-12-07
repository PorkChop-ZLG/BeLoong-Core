# 序章开场等待玩家操作与旁路统一回流实施计划

> 状态：**待执行**（供 DeepSeek 严格按步骤逐项落地；配套设计：[2026-12-07-prologue-wait-for-player-input-design.md](2026-12-07-prologue-wait-for-player-input-design.md)）
> 工作目录：`D:\Minecraft\BeLoong-Core-NPC`（分支 `NPC`）

---

## ⚠️ 执行纪律与严禁事项（动代码前必读）

为防止偏离设计、过度重构或引入副作用，**必须严格遵守以下红线**：

1. **允许修改的文件仅限以下 3 个，禁止新建或改动任何其他文件**：
   - **修改**：`src/main/java/com/zonlong/beloong/client/NpcClientSyncHandler.java`
   - **修改**：`src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java`
   - **修改**：`src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java`
2. **明确禁止的行为**：
   - ❌ 禁止新增任何网络包、配置项（`Config.java`）、语言键、Mixin 或命令；禁止修改 `BeLoongCore.java`、`NpcEntity.java`、`NpcDialogueHandler.java`、`PendingStoryRevoke.java`、`MoEntrance.java`、`CgAnimation.java`、`CgCompletionHandler.java` 及任何 JSON 文件。
   - ❌ 禁止在客户端注册 GLFW 原始键盘/鼠标事件监听器（本项目统一用客户端无界面聚焦就绪门禁 + 服务端静止基线 `InputBaseline` 检测 1A 操作）。
   - ❌ 禁止修改 `Opening#reportIfReady` 中的 `isLoadingLevel(minecraft)` 判断（只升级 `reportClientReady` 使用 `isReadyForPrologue`）。
   - ❌ 禁止把 `InputBaseline` 的纵向检测写成 `Math.abs(player.getY() - y)`（必须只检测向上位移 `player.getY() - this.minY > VERTICAL_JUMP_THRESHOLD`，下落时只下调 `minY`，避免重力自然微降误触）。
   - ❌ 禁止改动超时撤回锚点重开（`tryRestart`）的即点即开语义；禁止在 `REVOKING` 保护的自动超时撤回中调用 `armAfterManualRootChange`。
   - ❌ 禁止修改 `D:\Minecraft\开源模组参考文件\`、`D:\Minecraft\闭源模组解压文件\` 或整合包目录；禁止执行 `git commit` 或 `git push`。
3. **项目硬规范**：
   - 所有新增/修改的日志必须为**英文 ASCII**，格式 `[BeLoong] <subsystem>: <message>`，且占位符 `{}` 数量与参数数量严格一致；中文只写进注释与 javadoc。
   - 本次不修改 Mixin，交付前执行无缓存完整构建 `.\gradlew.bat build --rerun-tasks --no-build-cache --no-configuration-cache --console=plain`，要求退出码 `0` 且编译警告为 **0**。

---

## 步骤 1 · 升级客户端就绪门禁与切维重置

### 修改 `src/main/java/com/zonlong/beloong/client/NpcClientSyncHandler.java`

按以下 4 处精确修改，其余代码保持不变：

1. **新增字段**（紧挨约第 28 行 `private static boolean readyReported;`）：
   ```java
   private static ClientLevel lastReportedLevel;
   ```

2. **在 `onClientTick(ClientTickEvent.Post event)`（约 72–81 行）中增加切维重置**：
   在 `if (minecraft.level == null || minecraft.player == null)` 块之后、`++clientTick;` 之前插入：
   ```java
   if (minecraft.level != lastReportedLevel) {
       lastReportedLevel = minecraft.level;
       readyStreak = 0;
       readyReported = false;
   }
   ```

3. **更新 `reportClientReady(Minecraft minecraft)`（约 97–109 行）**：
   把 `if (isLoadingLevel(minecraft))` 替换为 `if (!isReadyForPrologue(minecraft))`：
   ```java
   private void reportClientReady(Minecraft minecraft) {
       if (readyReported) {
           return;
       }
       if (!isReadyForPrologue(minecraft)) {
           readyStreak = 0;
           return;
       }
       if (++readyStreak >= READY_STREAK_TICKS) {
           readyReported = true;
           PacketDistributor.sendToServer(NpcClientReadyPayload.INSTANCE);
       }
   }
   ```

4. **更新 `clearConnection()` 与新增 `isReadyForPrologue`**（约 149–176 行）：
   - 在 `clearConnection()` 末尾追加：`lastReportedLevel = null;`
   - 在 `isLoadingLevel(Minecraft minecraft)` 紧下方新增（`Minecraft#isWindowActive()` 已核实存在于 `neoforge-21.1.236`）：
     ```java
     private static boolean isReadyForPrologue(Minecraft minecraft) {
         return !isLoadingLevel(minecraft)
                 && minecraft.screen == null
                 && minecraft.isWindowActive()
                 && minecraft.player != null
                 && minecraft.player.isAlive();
     }
     ```
   > 确认：`Opening#reportIfReady`（约 191 行）仍保持 `if (this.readySent || isLoadingLevel(minecraft))`，不要改成 `isReadyForPrologue`。

---

## 步骤 2 · 服务端静止基线、等待操作（1A+2A）与旁路重装（3B）

### 修改 `src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java`

1. **新增 import**（按字母位置加入）：
   ```java
   import net.minecraft.util.Mth;
   ```

2. **开放 `ENTRANCE_DONE` 为包级可见，并新增常量与容器**（约 36–43 行）：
   - 将 `private static final ResourceLocation ENTRANCE_DONE = ResourceLocation.parse("beloong:npc/1_0");` 改为包级可见：
     ```java
     static final ResourceLocation ENTRANCE_DONE = ResourceLocation.parse("beloong:npc/1_0");
     ```
   - 在 `ENTRANCE_YAW` 下方新增：
     ```java
     /** 手动 grant/revoke root 后开始采集静止基线前的最小防抖缓冲（tick），避开关闭聊天栏瞬间。 */
     private static final int MANUAL_REARM_MIN_TICKS = 10;
     ```
   - 在 `FAILED_AUTOMATIC_OPENINGS` 下方新增 3 个静态容器：
     ```java
     private static final Map<UUID, Long> DIMENSION_ENTERED_AT = new HashMap<>();
     private static final Map<UUID, Long> MANUAL_REARM_AT = new HashMap<>();
     private static final Map<UUID, InputBaseline> INPUT_BASELINES = new HashMap<>();
     ```

3. **新增静态内部类 `InputBaseline`**（紧接在 `Opening` 内部类下方，约 67 行）：
   ```java
   /** 服务端记录的玩家静止基线，用于 1A 实机操作检测（忽略重力自然下落）。 */
   private static final class InputBaseline {
       private static final double HORIZONTAL_MOVE_THRESHOLD_SQR = 0.1D * 0.1D;
       private static final double VERTICAL_JUMP_THRESHOLD = 0.1D;
       private static final float LOOK_THRESHOLD_DEG = 3.0F;

       private final ServerLevel level;
       private final double x;
       private double minY;
       private final double z;
       private final float yRot;
       private final float xRot;
       private final boolean shifting;

       private InputBaseline(ServerLevel level, double x, double minY, double z,
                             float yRot, float xRot, boolean shifting) {
           this.level = level;
           this.x = x;
           this.minY = minY;
           this.z = z;
           this.yRot = yRot;
           this.xRot = xRot;
           this.shifting = shifting;
       }

       private static InputBaseline capture(ServerPlayer player) {
           return new InputBaseline(player.serverLevel(),
                   player.getX(), player.getY(), player.getZ(),
                   player.getYRot(), player.getXRot(), player.isShiftKeyDown());
       }

       private boolean hasPlayerInput(ServerPlayer player) {
           if (player.serverLevel() != this.level) {
               return false;
           }
           if (player.getY() < this.minY) {
               this.minY = player.getY();
           }
           double dx = player.getX() - this.x;
           double dz = player.getZ() - this.z;
           if (dx * dx + dz * dz > HORIZONTAL_MOVE_THRESHOLD_SQR) {
               return true;
           }
           if (player.getY() - this.minY > VERTICAL_JUMP_THRESHOLD) {
               return true;
           }
           if (player.isShiftKeyDown() != this.shifting) {
               return true;
           }
           float yawDiff = Math.abs(Mth.wrapDegrees(player.getYRot() - this.yRot));
           float pitchDiff = Math.abs(player.getXRot() - this.xRot);
           return yawDiff > LOOK_THRESHOLD_DEG || pitchDiff > LOOK_THRESHOLD_DEG;
       }
   }
   ```

4. **新增包级方法 `armAfterManualRootChange(ServerPlayer player)`**（放在 `requiresOpeningCg` 下方）：
   ```java
   /** 手动授予或撤回 root 后重设等待玩家操作门禁，回归首次开场流程（3B）。 */
   static void armAfterManualRootChange(ServerPlayer player) {
       UUID uuid = player.getUUID();
       FAILED_AUTOMATIC_OPENINGS.remove(uuid);
       INPUT_BASELINES.remove(uuid);
       NpcStory story = NpcStoryLoader.INSTANCE.get(ModEntities.MO.get());
       if (story != null && isInStoryDimension(player, story)) {
           int delayTicks = Math.max(MANUAL_REARM_MIN_TICKS, Config.NpcStory.prologueDelaySeconds.get() * 20);
           MANUAL_REARM_AT.put(uuid, clock(player) + delayTicks);
       } else {
           MANUAL_REARM_AT.remove(uuid);
       }
   }
   ```

5. **更新 `tryRestart(ServerPlayer player, NpcEntity anchor)`**（约 96–105 行）：
   在 `if (canOpen(player))` 内部调用 `beginOpening(player, story, true);` 之前追加两行清理（保持即点即开）：
   ```java
   INPUT_BASELINES.remove(player.getUUID());
   MANUAL_REARM_AT.remove(player.getUUID());
   ```

6. **更新生命周期事件清理**（约 108–176 行）：
   - `onPlayerLoggedIn`:
     ```java
     @SubscribeEvent
     public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
         resetPlayer(event.getEntity().getUUID());
         if (event.getEntity() instanceof ServerPlayer player) {
             DIMENSION_ENTERED_AT.put(player.getUUID(), clock(player));
         }
     }
     ```
   - `onPlayerChangedDimension`:
     ```java
     @SubscribeEvent
     public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
         if (event.getEntity() instanceof ServerPlayer player) {
             UUID uuid = player.getUUID();
             Opening opening = OPENINGS.get(uuid);
             if (opening != null && opening.level != player.serverLevel()) {
                 abort(opening, "player left the story dimension", true);
             }
             CLIENT_READY_AT.remove(uuid);
             INPUT_BASELINES.remove(uuid);
             MANUAL_REARM_AT.remove(uuid);
             FAILED_AUTOMATIC_OPENINGS.remove(uuid);
             DIMENSION_ENTERED_AT.put(uuid, clock(player));
         }
     }
     ```
   - `onServerStopped`:
     ```java
     @SubscribeEvent
     public void onServerStopped(ServerStoppedEvent event) {
         OPENINGS.clear();
         CLIENT_READY_AT.clear();
         DIMENSION_ENTERED_AT.clear();
         MANUAL_REARM_AT.clear();
         INPUT_BASELINES.clear();
         FAILED_AUTOMATIC_OPENINGS.clear();
     }
     ```
   - `resetPlayer(UUID playerId)`:
     ```java
     private static void resetPlayer(UUID playerId) {
         Opening opening = OPENINGS.get(playerId);
         if (opening != null) {
             abort(opening, "player disconnected", false);
         }
         CLIENT_READY_AT.remove(playerId);
         DIMENSION_ENTERED_AT.remove(playerId);
         MANUAL_REARM_AT.remove(playerId);
         INPUT_BASELINES.remove(playerId);
         FAILED_AUTOMATIC_OPENINGS.remove(playerId);
     }
     ```

7. **替换 `checkAutomaticOpening(ServerPlayer player)`**（约 178–212 行）：
   完整替换为以下实现（精确实现 1A + 2A + 3B 与崩溃恢复分流）：
   ```java
   private static void checkAutomaticOpening(ServerPlayer player) {
       UUID uuid = player.getUUID();
       NpcStory story = NpcStoryLoader.INSTANCE.get(ModEntities.MO.get());
       if (story == null || !isInStoryDimension(player, story) || !canOpen(player)) {
           INPUT_BASELINES.remove(uuid);
           return;
       }
       if (!hasAdvancements(player, story)) {
           return;
       }
       if (NpcDialogueStage.isEarned(player, story.endAdvancement())) {
           INPUT_BASELINES.remove(uuid);
           MANUAL_REARM_AT.remove(uuid);
           return;
       }
       if (NpcDialogueStage.isEarned(player, story.startAdvancement())) {
           if (NpcDialogueStage.isEarned(player, ENTRANCE_DONE)) {
               INPUT_BASELINES.remove(uuid);
               MANUAL_REARM_AT.remove(uuid);
               return;
           }
           if (PendingStoryRevoke.current(player.server, uuid, ModEntities.MO.get()) != null) {
               if (!CgCompletionHandler.hasPending(player, ENTRANCE_DONE)) {
                   awardStart(player, ENTRANCE_DONE);
               }
               INPUT_BASELINES.remove(uuid);
               MANUAL_REARM_AT.remove(uuid);
               return;
           }
           // 外部指令/数据包授予 root 且尚未登记本轮分身：不跳过 CG，继续回归主开场流程（3B）。
       }
       if (FAILED_AUTOMATIC_OPENINGS.contains(uuid)
               || PendingStoryRevoke.isWaiting(player, ModEntities.MO.get())
               || CgCompletionHandler.isPlaying(player)) {
           INPUT_BASELINES.remove(uuid);
           return;
       }

       long now = clock(player);
       int delay = Config.NpcStory.prologueDelaySeconds.get() * 20;
       Long manualRearmAt = MANUAL_REARM_AT.get(uuid);
       Long readyAt = CLIENT_READY_AT.get(uuid);
       if (manualRearmAt != null) {
           if (now < manualRearmAt) {
               return;
           }
       } else if (readyAt == null) {
           long enteredAt = DIMENSION_ENTERED_AT.computeIfAbsent(uuid, ignored -> now);
           int fallback = Config.NpcStory.readyFallbackGraceSeconds.get() * 20;
           if (now - enteredAt < delay + fallback) {
               return;
           }
       } else if (now - readyAt < delay) {
           return;
       }

       InputBaseline baseline = INPUT_BASELINES.get(uuid);
       if (baseline == null || baseline.level != player.serverLevel()) {
           INPUT_BASELINES.put(uuid, InputBaseline.capture(player));
           if (manualRearmAt == null && readyAt == null) {
               BeLoongCore.LOGGER.warn("[BeLoong] npc prologue: player '{}' did not report ready before waiting for input",
                       player.getGameProfile().getName());
           }
           BeLoongCore.LOGGER.debug("[BeLoong] npc prologue: armed player-input wait for '{}'",
                   player.getGameProfile().getName());
           return;
       }
       if (!baseline.hasPlayerInput(player)) {
           return;
       }

       INPUT_BASELINES.remove(uuid);
       MANUAL_REARM_AT.remove(uuid);
       if (!beginOpening(player, story, false)) {
           FAILED_AUTOMATIC_OPENINGS.add(uuid);
       }
   }
   ```

---

## 步骤 3 · 旁路授予/撤回 `root` 统一回流主流程（3B）

### 修改 `src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java`

按以下 3 处精确修改（对非 `requiresOpeningCg` 剧情零影响）：

1. **更新 `onAdvancementProgress` 中的 `REVOKE` 分支**（约 129–143 行）：
   ```java
   if (event.getProgressType() == AdvancementEvent.AdvancementProgressEvent.ProgressType.REVOKE) {
       if (!event.getAdvancementProgress().isDone()) {
           NpcStoryLoader.INSTANCE.all().forEach((type, story) -> {
               if (REVOKING.contains(storyOwner(player, type))) {
                   return;
               }
               if (story.startAdvancement().equals(changed)) {
                   PendingStoryRevoke.clearRound(player, type);
                   if (NpcPrologueHandler.requiresOpeningCg(type)) {
                       discardOwnedDoublesInHost(player, type, story);
                       PendingStoryRevoke.clearWaiting(player, type);
                       NpcPrologueHandler.armAfterManualRootChange(player);
                   }
               } else if (story.endAdvancement().equals(changed)) {
                   PendingStoryRevoke.setCompleted(player, type, false);
               }
           });
       }
       return;
   }
   ```

2. **更新 `onAdvancementProgress` 中的 `GRANT` 分支**（约 168–181 行）：
   在 `boolean start = story.startAdvancement().equals(changed);` 紧下方加入 `requiresOpeningCg` 分流：
   ```java
   boolean start = story.startAdvancement().equals(changed);
   if (start && NpcPrologueHandler.requiresOpeningCg(type)) {
       if (!NpcDialogueStage.isEarned(player, story.endAdvancement())
               && !NpcDialogueStage.isEarned(player, NpcPrologueHandler.ENTRANCE_DONE)
               && PendingStoryRevoke.current(player.server, player.getUUID(), type) == null) {
           PendingStoryRevoke.clearWaiting(player, type);
           PendingStoryRevoke.clearDeferred(player, type);
           NpcPrologueHandler.armAfterManualRootChange(player);
       }
       continue;
   }
   ```
   其下方 `!isInHost` / `ensureStartedActor` / `renewLeaseIfMilestone` 逻辑保持原样不变。

3. **新增私有辅助方法 `discardOwnedDoublesInHost`**（放在 `doublesOf` 附近，约 768 行之后）：
   ```java
   /** 手动撤回带开场 CG 剧情的起点进度时，立即清理宿主维度中残留的旧分身。 */
   private void discardOwnedDoublesInHost(ServerPlayer player, EntityType<?> type, NpcStory story) {
       ServerLevel level = story.requiredDimension()
               .map(id -> player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id)))
               .orElse(player.serverLevel());
       if (level == null) {
           return;
       }
       for (NpcEntity npc : doublesOf(player, level, type)) {
           if (!NpcPrologueHandler.isPreparing(npc)) {
               removeDouble(npc, story, player, "manual_root_revoke", false);
           }
       }
   }
   ```

---

## 步骤 4 · 必做自检与构建验证（交付前必须全部执行并给出真实输出）

在 `D:\Minecraft\BeLoong-Core-NPC` 下用 Windows PowerShell 5.1 依次执行（禁止使用 `&&`）：

1. **检查改动范围仅限允许的 3 个 Java 文件**：
   ```powershell
   Set-Location D:\Minecraft\BeLoong-Core-NPC
   git status --short
   ```

2. **执行无缓存完整构建**：
   ```powershell
   Set-Location D:\Minecraft\BeLoong-Core-NPC
   .\gradlew.bat build --rerun-tasks --no-build-cache --no-configuration-cache --console=plain
   ```
   验收硬标准：
   - 退出码为 `0`（`BUILD SUCCESSFUL`）；
   - 编译警告数为 **0**；
   - 确认输出 JAR `build\libs\beloong-1.1.1.jar` 已刷新：
     ```powershell
     Get-Item D:\Minecraft\BeLoong-Core-NPC\build\libs\beloong-1.1.1.jar | Format-List FullName,Length,LastWriteTime
     ```

3. **汇报要求**：
   - 只报告实际改动、构建退出码、警告数与 JAR 信息；
   - **禁止执行 `git commit` 或 `git push`**，把工作区改动留给审阅。
