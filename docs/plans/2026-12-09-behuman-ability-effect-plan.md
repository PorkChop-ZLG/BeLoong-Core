# 「化形」（`beloong:behuman`）自制龙之生存技能效果 实施计划

**Goal:** 在 `BeLoong-Core` 中实现并注册数据驱动的龙之生存技能实体效果 `beloong:behuman`，支持物种双向切换、体型（`DragonBody`）持久化记忆与多级兜底、成长同步、魔力同步、冷却同步、额外技能与快捷栏同步、解除骑乘，以全面取代整合包侧过时且依赖硬编码 `stage` 的 `mcfunction`。

**Architecture:** 在 `registry/` 注册带 `.copyOnDeath()` 的玩家数据附件 `ModAttachments.MORPH_BODIES`（记录 `ResourceKey<DragonSpecies> -> ResourceKey<DragonBody>`）；在 `ability/` 新增 `BeHumanEffect`（实现 `AbilityEntityEffect`）并在 `AbilityEffectRegistry` 注册为 `beloong:behuman`。执行时按「合法性校验 → 抓拍源物种状态快照 → 解除骑乘 → 停止旧施法并进入冷却 → 保存旧体型并预置目标体型 → 切物种 → 同步成长 → 同步额外技能/快捷栏/冷却/魔力 → 发送 `SyncComplete` 与最终 `SyncMagicData`」的严格时序完成全双端同步。

**Approach:** 全部基于 Dragon Survival 2.0.78 公共 API 与 NeoForge 数据附件完成，**不新增** Mixin 或 `@Accessor`（刻意不对 `usedGrowthItems` 做跨形态同步/保护，原因与边界见设计文档 §五）。

**权威设计:** [`docs/plans/2026-12-09-behuman-ability-effect-design.md`](2026-12-09-behuman-ability-effect-design.md)

---

## ⚠️ 验证门与项目约定（实施前必读）

本项目无单元测试套件（`gradlew test` 为 `NO-SOURCE`），实施过程中须严格遵守 `AGENTS.md` 约定：

| 门 | 命令 / 方式 | 说明 |
|---|---|---|
| 增量编译 | `.\gradlew.bat compileJava --rerun-tasks --no-build-cache` | 迭代期验证（加 `--offline` 仅在无网时使用） |
| 全量打包 | `.\gradlew.bat build --rerun-tasks --no-build-cache` | 确认退出码 `0` 且无新增 Mixin/编译警告（基线为 **0** 警告） |
| 产物解析 | Python `zipfile` + `javap` 检查 `build/libs/beloong-<version>.jar` | 禁止只靠字符串匹配，需明确检查最新版本 jar |
| 客户端启动 | `.\gradlew.bat runClient` | 确认模组加载、注册表与 `behuman` Codec 解析无报错 |
| 日志规范 | `[BeLoong] behuman: ...` | 仅限英文 ASCII 日志与 SLF4J `{}` 占位符，中文只写进注释/文档 |
| 服务端安全 | 禁止在 `ability/` 或 `registry/` 引用任何客户端类 | 专用服务端下 `apply` 必须安全运行 |
| 禁止自动提交 | 智能体不执行 `git commit` | 留给作者手动核验提交 |

---

## 任务依赖图

```
T1 (MorphBodies 附件) ──┐
                        ├──> T2 (BeHumanEffect Codec & 注册) ──> T3 (形态/体型/成长/骑乘切换) ──> T4 (魔力/技能/冷却/快捷栏同步) ──> T5 (构建/文档回填) ──> T6 (整合包侧切换与实机验收)
```

---

## Task 1: 注册 `MORPH_BODIES` 玩家数据附件

**Files:**
- Create: `src/main/java/com/zonlong/beloong/ability/MorphBodies.java`（或放在 `registry/MorphBodies.java`）
- Modify: `src/main/java/com/zonlong/beloong/registry/ModAttachments.java`

**Steps:**
1. 新建不可变存储记录 `MorphBodies`：
   ```java
   public record MorphBodies(Map<ResourceKey<DragonSpecies>, ResourceKey<DragonBody>> bodies) {
       public static final MorphBodies EMPTY = new MorphBodies(Map.of());
       public static final Codec<MorphBodies> CODEC = Codec.unboundedMap(
               ResourceKey.codec(DragonSpecies.REGISTRY),
               ResourceKey.codec(DragonBody.REGISTRY)
       ).xmap(MorphBodies::new, MorphBodies::bodies);

       public MorphBodies {
           bodies = Map.copyOf(bodies);
       }

       public @Nullable ResourceKey<DragonBody> get(ResourceKey<DragonSpecies> species) {
           return bodies.get(species);
       }

       public MorphBodies with(ResourceKey<DragonSpecies> species, ResourceKey<DragonBody> body) {
           Map<ResourceKey<DragonSpecies>, ResourceKey<DragonBody>> next = new HashMap<>(bodies);
           next.put(species, body);
           return new MorphBodies(next);
       }
   }
   ```
   > ⚠️ **陷阱规避**：不要直接把裸 `Map` 交给 `Codec.unboundedMap(...).build()` 后原地 `.put()` —— DFU 反序列化返回的是 `ImmutableMap`，重进存档后会抛 `UnsupportedOperationException`。采用不可变 `MorphBodies` + `with(...)` 返回新实例并调用 `player.setData(...)` 写回，可同时保证序列化安全与 `.copyOnDeath()` 克隆安全。
2. 在 `ModAttachments.java` 中仿照 `EXECUTE_READY_AT` 注册：
   ```java
   public static final DeferredHolder<AttachmentType<?>, AttachmentType<MorphBodies>> MORPH_BODIES =
           REGISTRY.register("morph_bodies",
                   () -> AttachmentType.builder(() -> MorphBodies.EMPTY)
                           .serialize(MorphBodies.CODEC)
                           .copyOnDeath()
                           .build());
   ```
   > ⚠️ 必须带 `.copyOnDeath()`，防止玩家在龙娘形态死亡重生后丢失原龙体型记忆。

**Verification:**
```powershell
.\gradlew.bat compileJava --rerun-tasks --no-build-cache
```
确认 `MorphBodies.class` 与 `ModAttachments.class` 编译无报错、无新增警告。

---

## Task 2: 创建 `BeHumanEffect` 骨架与 Codec 并注册

**Files:**
- Create: `src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java`
- Modify: `src/main/java/com/zonlong/beloong/ability/AbilityEffectRegistry.java`

**Steps:**
1. 在 `BeHumanEffect` 定义内部记录 `TransformEntry` 与对应的 `CODEC`（按设计文档字段顺序：先物种后身体，两项 `body` 均可选）：
   ```java
   public record TransformEntry(
           ResourceKey<DragonSpecies> dragonSpecies,
           Optional<ResourceKey<DragonBody>> dragonBody,
           ResourceKey<DragonSpecies> humanSpecies,
           Optional<ResourceKey<DragonBody>> humanBody
   ) {
       public static final Codec<TransformEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
               ResourceKey.codec(DragonSpecies.REGISTRY).fieldOf("dragon_species").forGetter(TransformEntry::dragonSpecies),
               ResourceKey.codec(DragonBody.REGISTRY).optionalFieldOf("dragon_body").forGetter(TransformEntry::dragonBody),
               ResourceKey.codec(DragonSpecies.REGISTRY).fieldOf("human_species").forGetter(TransformEntry::humanSpecies),
               ResourceKey.codec(DragonBody.REGISTRY).optionalFieldOf("human_body").forGetter(TransformEntry::humanBody)
       ).apply(instance, TransformEntry::new));
   }
   ```
2. 定义 `BeHumanEffect` record，实现 `AbilityEntityEffect`：
   ```java
   public record BeHumanEffect(
           boolean syncGrowth,
           boolean syncMana,
           boolean syncCooldown,
           boolean syncExtraAbilities,
           boolean syncHotbar,
           boolean dismount,
           List<TransformEntry> transform
   ) implements AbilityEntityEffect
   ```
   `CODEC`（`MapCodec<BeHumanEffect>`）使用 `RecordCodecBuilder.mapCodec`，字段名严格对应设计文档 §2.1：
   - `"sync_growth"`（optional，默认 `true`）
   - `"sync_mana"`（optional，默认 `true`）
   - `"sync_cooldown"`（optional，默认 `true`）
   - `"sync_extra_abilities"`（optional，默认 `true`）
   - `"sync_hotbar"`（optional，默认 `true`）
   - `"dismount"`（optional，默认 `true`）
   - `"transform"`（required，`TransformEntry.CODEC.listOf().fieldOf("transform")`）
3. `entityCodec()` 返回 `CODEC`；`getDescription(...)` 返回 `List.of()`（参考 DS `RunFunctionEffect.java:74-76`，文案由能力 `.desc` 承担）。
4. 在 `AbilityEffectRegistry.java` 注册：
   ```java
   event.register(AbilityEntityEffect.REGISTRY_KEY,
           ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "behuman"),
           () -> BeHumanEffect.CODEC);
   ```

**Verification:**
```powershell
.\gradlew.bat compileJava --rerun-tasks --no-build-cache
```
检查 `AbilityEffectRegistry` 注册键字符串为 `"behuman"`，无客户端类导入。

---

## Task 3: 实现 `BeHumanEffect#apply` —— 匹配、骑乘解除、施法清理、体型与成长切换

**Files:**
- Modify: `src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java`

**Steps:**
在 `apply(final ServerPlayer dragon, final DragonAbilityInstance ability, final Entity target)` 中按以下严格顺序实现前半段逻辑：

1. **入口守卫**：
   - 仅处理 `target instanceof ServerPlayer serverPlayer`；
   - 取 `DragonStateHandler handler = DragonStateProvider.getData(serverPlayer);`，若 `!handler.isDragon()` 直接返回；
   - 取 `ResourceKey<DragonSpecies> oldSpeciesKey = handler.speciesKey();`，遍历 `transform` 查找匹配项：
     - `entry.dragonSpecies().equals(oldSpeciesKey)` → 目标物种 `entry.humanSpecies()`，JSON 兜底体型 `entry.humanBody()`；
     - `entry.humanSpecies().equals(oldSpeciesKey)` → 目标物种 `entry.dragonSpecies()`，JSON 兜底体型 `entry.dragonBody()`；
     - 无匹配项则直接返回（可记录 debug 日志）。
   - 用 `serverPlayer.registryAccess().lookupOrThrow(DragonSpecies.REGISTRY).get(targetSpeciesKey)` 解析 `Holder.Reference<DragonSpecies> targetSpeciesHolder`；若缺失（数据包引错 ID），用 `LOGGER.warn("[BeLoong] behuman: unknown target species {}", targetSpeciesKey.location())` 记录后安全返回，**不修改任何玩家状态**。

2. **切换前状态快照（供 Task 3 & Task 4 使用）**：
   - `ResourceKey<DragonBody> oldBodyKey = handler.bodyKey();`
   - `double oldGrowth = handler.getGrowth();`
   - `boolean oldIsGrowthStopped = handler.isGrowthStopped;`
   - `boolean oldIsGrowing = handler.isGrowing;`
   - `MagicData magic = MagicData.getData(serverPlayer);`
   - `float oldMana = magic.getCurrentMana();`
   - 计算本次触发技能应得的冷却：`int triggerCooldown = (serverPlayer.hasInfiniteMaterials() && !ability.isPassive()) ? DragonAbilityInstance.NO_COOLDOWN : ability.value().activation().getCooldown(ability.level());`
   - 抓拍 `oldAbilities` 与 `oldHotbar` 快照（详见 Task 4 第 1 步）。

3. **提前解析目标 `DragonBody`（关键：必须在 `setSpecies` 之前完成解析，避免触发 DS 随机选体）**：
   - 辅助方法 `resolveTargetBody(ServerPlayer player, Holder<DragonSpecies> targetSpecies, Optional<ResourceKey<DragonBody>> jsonFallback)`：
     1. 查 `player.getData(ModAttachments.MORPH_BODIES.get()).get(targetSpecies.getKey())`，若存在则通过 `DragonBody.REGISTRY` 查 `Holder` 并校验 `targetSpecies.value().isValidForBody(holder)`；
     2. 若未命中或失效，检查 `jsonFallback` 并校验 `isValidForBody`；
     3. 仍未命中时，取 `DragonBody.getBodies(player, false)` 调用 `DragonBody.getRandomUnlocked(targetSpecies, bodies)`（⚠️ 注意 `DragonBody.getRandomUnlocked(targetSpecies, ...)` 若列表为空可能抛 `IndexOutOfBoundsException`，需先判断流非空；为空则兜底 `DragonBody.getRandom(player.registryAccess(), targetSpecies)`）。

4. **解除骑乘（当 `dismount == true`）**：
   参考 DS `DragonRidingHandler.java:195-201` 与 `DragonCommand.java:104` 处理**双层**骑乘状态（原版载具 + DS 玩家背人）：
   ```java
   if (dismount) {
       if (serverPlayer.getVehicle() instanceof ServerPlayer vehicle) {
           DragonStateProvider.getOptional(vehicle).ifPresent(vehicleHandler -> {
               serverPlayer.stopRiding();
               vehicle.connection.send(new ClientboundSetPassengersPacket(vehicle));
               vehicleHandler.setPassengerId(DragonRidingHandler.NO_PASSENGER);
               PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                       vehicle, new SyncDragonPassengerID(vehicle.getId(), DragonRidingHandler.NO_PASSENGER));
           });
       } else if (serverPlayer.isPassenger()) {
           serverPlayer.stopRiding();
       }
       if (serverPlayer.isVehicle() || handler.getPassengerId() != DragonRidingHandler.NO_PASSENGER) {
           serverPlayer.ejectPassengers();
           handler.setPassengerId(DragonRidingHandler.NO_PASSENGER);
           PacketDistributor.sendToPlayersTrackingEntityAndSelf(
                   serverPlayer, new SyncDragonPassengerID(serverPlayer.getId(), DragonRidingHandler.NO_PASSENGER));
           serverPlayer.connection.send(new ClientboundSetPassengersPacket(serverPlayer));
       }
   }
   ```

5. **终止原物种施法状态（必须在 `setSpecies` 之前）**：
   - 先调用 `SyncStopCast.handleServer(serverPlayer, ability.key());`
   - 原理：此时 `MagicData.currentSpecies` 仍是 `oldSpeciesKey`，`ability.isApplyingEffects()` 为 `true`。`SyncStopCast.handleServer` 会向追踪玩家发停音效/停动画包、调 `ability.release(serverPlayer)` 让原物种实例进入 `triggerCooldown`、并把 `MagicData.isCasting` 归位为 `false`；同时若目标物种不含 `ability.key()`，可避免 `DragonAbilityInstance#tickActions` 返回后 `:213` 调 `stopCasting` 时找不到实例导致 `isCasting` 卡死。

6. **记住原体型 → 切换物种 → 同步成长**：
   - 写入体型记忆：
     ```java
     MorphBodies updatedBodies = serverPlayer.getData(ModAttachments.MORPH_BODIES.get())
             .with(oldSpeciesKey, oldBodyKey);
     serverPlayer.setData(ModAttachments.MORPH_BODIES.get(), updatedBodies);
     ```
   - 先设定目标体型，再切换物种：
     ```java
     handler.setBody(serverPlayer, targetBodyHolder);
     handler.setSpecies(serverPlayer, targetSpeciesHolder);
     ```
     （因 `targetBodyHolder` 已合法，DS `setSpecies` line 416 会跳过 `DragonBody.getRandomUnlocked` 随机分配。）
   - 若 `syncGrowth` 且 `oldGrowth != DragonStateHandler.NO_GROWTH`：
     ```java
     handler.setDesiredGrowth(serverPlayer, oldGrowth);
     handler.setGrowth(serverPlayer, oldGrowth, true);
     handler.isGrowthStopped = oldIsGrowthStopped;
     handler.isGrowing = oldIsGrowing;
     ```
     （`setDesiredGrowth` 防止下一 tick `lerpGrowth` 拉回旧存档成长；`setGrowth(..., true)` 自动钳制区间、定位 `DragonStage`、重算属性、刷新尺寸、触发 `handleAutoUpgrades` 与 `BE_DRAGON` 成就。）

**Verification:**
检查 `BeHumanEffect.java` 中不存在对 `DragonStage` 硬编码 ID 的引用，不存在 `setSpecies` 之前的随机体型竞争。

---

## Task 4: 实现 `BeHumanEffect#apply` —— 魔力、额外技能、快捷栏、冷却与最终发包

**Files:**
- Modify: `src/main/java/com/zonlong/beloong/ability/BeHumanEffect.java`

**Steps:**
1. **完善 Task 3 第 2 步中的技能与快捷栏快照**（在 `setSpecies` 之前执行）：
   - 记录 `AbilitySnapshot(Holder<DragonAbility> ability, int level, int cooldown, boolean manuallyDisabled)`：
     ```java
     Map<ResourceKey<DragonAbility>, AbilitySnapshot> oldAbilities = new LinkedHashMap<>();
     for (DragonAbilityInstance inst : magic.getAbilities().values()) {
         oldAbilities.put(inst.key(), new AbilitySnapshot(
                 inst.ability(), inst.level(), inst.cooldown(), inst.isDisabled(true)));
     }
     ```
   - 用公共 API `magic.fromSlot(slot)`（⚠️ `MagicData#getHotbar()` 是 `private`，不可直接调用）抓拍快捷栏：
     ```java
     ResourceKey<DragonAbility>[] oldHotbar = new ResourceKey[MagicData.HOTBAR_SLOTS];
     for (int slot = 0; slot < MagicData.HOTBAR_SLOTS; slot++) {
         DragonAbilityInstance slotInst = magic.fromSlot(slot);
         oldHotbar[slot] = (slotInst != null) ? slotInst.key() : null;
     }
     ```

2. **额外技能与等级/开关同步（当 `syncExtraAbilities == true`，在 `setSpecies` + `setGrowth` 之后执行）**：
   - 遍历 `oldAbilities`：
     1. 若 `magic.getAbility(key) == null`：调用 `magic.addAbility(serverPlayer, snapshot.ability())` 补入目标物种（无 `upgrade` 技能自动满级，`dragon_growth` 类按新成长计算）；
     2. 获取 `DragonAbilityInstance targetInst = magic.getAbility(key);`（判空保底）；
     3. 处理手动/即时升级类等级：
        - 若 `targetInst.value().upgrade().orElse(null)` 是 `ExperiencePointsUpgrade` 或 `ItemUpgrade`：调用 `targetInst.setLevel(snapshot.level())`；
        - 若是 `ConditionUpgrade` 或 `ExperienceLevelUpgrade`：立即补调一次 `upgrade.attempt(serverPlayer, targetInst, null)` / `upgrade.attempt(serverPlayer, targetInst, InputData.experienceLevels(serverPlayer.experienceLevel))`，使首包即准确；
     4. 同步手动禁用开关：`if (targetInst.isDisabled(true) != snapshot.manuallyDisabled()) { targetInst.setDisabled(serverPlayer, snapshot.manuallyDisabled(), true); }`。
   - **增补原则**：绝不移除目标物种自身 `abilities` 标签里独有、而原物种没有的技能。

3. **快捷栏槽位同步（当 `syncHotbar == true`）**：
   - 目标：让源物种在 `0 ~ HOTBAR_SLOTS-1` 号槽位上的主动技能，切到目标物种后尽量留在相同槽位，同时**不丢失**目标物种独有主动技能。
   - 仅使用公共方法 `fromSlot`、`slotFromAbility`、`moveAbilityToSlot`：
     > ⚠️ **陷阱规避**（`MagicData.java:588-597`）：若直接调 `moveAbilityToSlot(key, desiredSlot)` 且 `slotFromAbility(key) == NO_SLOT`、同时 `desiredSlot` 上已有别的技能 `previous`，DS 的 `else` 分支会把 `previous` 覆盖掉并从快捷栏彻底删除。
   - 安全对齐算法（对每个 `slot = 0 .. HOTBAR_SLOTS - 1`）：
     1. 设 `ResourceKey<DragonAbility> desiredKey = oldHotbar[slot];`，若 `desiredKey == null` 跳过；
     2. 查 `DragonAbilityInstance targetInst = magic.getAbility(desiredKey);`，若 `targetInst == null || targetInst.isPassive()` 跳过；
     3. 查 `int currentSlot = magic.slotFromAbility(desiredKey);`，若 `currentSlot == slot` 已对齐，跳过；
     4. 若 `currentSlot == MagicData.NO_SLOT` 且 `magic.fromSlot(slot) != null`：先在 `0..HOTBAR_SLOTS-1` 中找一个空槽 `freeSlot`（`magic.fromSlot(freeSlot) == null`），将 `desiredKey` 先放到 `freeSlot`（`magic.moveAbilityToSlot(desiredKey, freeSlot)`），再调用 `magic.moveAbilityToSlot(desiredKey, slot)` 使 DS 走安全的对调分支；若无空槽，仅当确实需要替换时再直接 `moveAbilityToSlot(desiredKey, slot)`；
     5. 否则直接 `magic.moveAbilityToSlot(desiredKey, slot)`。
   - 最后调一次 `magic.validateHotbar()`。

4. **冷却同步（`syncCooldown`）**：
   - 若 `syncCooldown == true`：
     - 遍历 `oldAbilities`：若 `snapshot.cooldown() > 0`，找到目标物种中对应实例 `targetInst`，调用 `targetInst.setCooldown(snapshot.cooldown())`（DS 内部会用 `Math.clamp(cd, 0, activation.getCooldown(level))` 安全钳制）；
     - 找到目标物种的当前触发技能 `DragonAbilityInstance triggerTarget = magic.getAbility(ability.key())`，若不为 null 且 `triggerCooldown > 0`，调用 `triggerTarget.setCooldown(triggerCooldown)`（防止变身后 0 冷却立即秒切）。

5. **魔力保留（`syncMana`）**：
   - 若 `syncMana == true`：
     ```java
     magic.setCurrentMana(serverPlayer, Math.min(oldMana, ManaHandler.getRawMaxMana(serverPlayer)));
     ```

6. **最终权威同步发包（必须在所有状态修改完毕后执行）**：
   ```java
   SyncComplete.handleDragonSync(serverPlayer, false);
   PacketDistributor.sendToPlayersTrackingEntityAndSelf(
           serverPlayer,
           new SyncComplete(serverPlayer.getId(), handler.serializeNBT(serverPlayer.registryAccess())));
   PacketDistributor.sendToPlayer(
           serverPlayer,
           new SyncMagicData(magic.serializeNBT(serverPlayer.registryAccess())));
   ```
   > ⚠️ `SyncComplete.handleDragonSync` 第 2 个参数务必传 `false`，否则会二次覆盖/重刷刚配好的 `MagicData` 与魔力；最后补发 `SyncMagicData` 是为了覆盖 `setSpecies` 内部早先发出但尚未包含同步冷却/魔力/技能的旧包。

**Verification:**
```powershell
.\gradlew.bat compileJava --rerun-tasks --no-build-cache
```

---

## Task 5: 全量构建、产物解析与文档回填

**Files:**
- Modify: `docs/plans/2026-12-09-behuman-ability-effect-design.md`（状态行回填）
- Modify: `docs/自制龙之生存技能总设计.md`（可选：按仓库规范增补第 6 个自制效果类型 `beloong:behuman` 的口径登记，若只记在设计/计划里则至少回填计划文档状态）

**Steps:**
1. 执行全量构建：
   ```powershell
   .\gradlew.bat build --rerun-tasks --no-build-cache
   ```
   核对退出码 `0`、0 条新增告警。
2. 解析最新 `build/libs/beloong-<version>.jar`（按 mtime 确认具体文件）：
   - 用 `ZipFile` 确认 `MorphBodies.class`、`BeHumanEffect.class` 存在；
   - 用 `javap -cp <jar> -p com.zonlong.beloong.ability.BeHumanEffect com.zonlong.beloong.ability.AbilityEffectRegistry` 核对方法与字段签名。
3. 运行 `.\gradlew.bat runClient` 启动检查（至少进入到主菜单/世界加载并查看 `run/logs/latest.log` 与 `debug.log` 无 `beloong` 报错与注册表失败）。

**Verification:**
给出带时间戳的命令、退出码、告警数与 jar 类签名解析证据块。

---

## Task 6: 整合包侧迁移与实机验收清单（在征得授权后于整合包侧执行）

**Files (Modpack `d:\BeLoong\.minecraft\versions\BeLoong`):**
- Modify: `mods/beloong-<version>.jar`（同步最新构建产物）
- Modify: `kubejs/data/dragonsurvival/dragonsurvival/dragon_ability/behuman.json`
- Modify: `kubejs/data/dragonsurvival/dragonsurvival/dragon_ability/be_tundra_human.json`
- Delete: `kubejs/data/beloong/function/behuman*.mcfunction`（4 个）
- Delete: `kubejs/data/beloong/function/be_tundra_human*.mcfunction`（3 个）

**Steps:**
1. 把 `behuman.json` 与 `be_tundra_human.json` 中的 `entity_effect` 从 `dragonsurvival:run_function` 替换为 `beloong:behuman`（按需加一条 `dragonsurvival:particle` action 保留变身特效粒子）：
   - `behuman.json`:
     ```json
     {
       "effect_type": "beloong:behuman",
       "transform": [
         {
           "dragon_species": "dragonsurvival:aether_dragon",
           "dragon_body": "dragonsurvival:aether_body",
           "human_species": "dragonsurvival:aether_dragon_human",
           "human_body": "dragonsurvival:aether_body_human"
         }
       ]
     }
     ```
   - `be_tundra_human.json`:
     ```json
     {
       "effect_type": "beloong:behuman",
       "transform": [
         {
           "dragon_species": "dragonsurvival:tundra_dragon",
           "human_species": "dragonsurvival:tundra_dragon_human",
           "human_body": "dragonsurvival:tundra_body_human"
         }
       ]
     }
     ```
2. 删除上述 7 个已废弃的 `mcfunction` 文件，并全文检索整合包确认无其他文件引用 `beloong:behuman` 旧函数名。

### 实机验收清单

| # | 场景 | 操作 | 期望结果与判据 |
|---|---|---|---|
| 1 | 基本化形与成长保留 | 成长 185 的以太龙/苔原龙（如有多种体型先在编辑器挑定非默认体型），施放化形技能 | 动画读条 5s 后变为对应龙娘，成长仍为 `185`（进入对应 `*_human_4` 阶段），属性/血量/身高 1.8 格与技能树正确，无任何重置回初始成长的插值跳变；首次解锁 `aether/be_human` 或 `tundra/be_human` 成就 |
| 2 | 魔力与冷却同步 | 半魔状态下施放化形 | 切为龙娘后保留原魔力（扣除了 1 点起手消耗），且 `behuman`/`be_tundra_human` 技能立即显示进入 60s 冷却，无法 0 秒切回 |
| 3 | 变回原龙与体型记忆 | 在龙娘状态下自然成长或吃龙心到 `210`，等待冷却结束后再次施放技能 | 切回原龙时自动还原化形前记住的 `DragonBody`，且成长同步为 `210`（进入 `*_archean` 阶段），血量与模型尺寸同步更新 |
| 4 | 额外技能与等级/快捷栏同步 | 龙形下用 `/dragon-ability add` 与元素魔源学新技能（如 `beloong:life_heal` / `progenitor_power`），把经验技能（如 `air_strike`）升级并调整技能快捷栏顺序，再化形/切回 | 双形态下均持有新增的额外技能、相同手动升级等级、相同快捷栏槽位排列与相同被动禁用状态 |
| 5 | 龙娘死亡后体型记忆留存 | 在龙娘形态下死亡并重生，再变回龙形 | 重生并切回龙形后依然恢复最初那套原龙体型（`copyOnDeath` 生效） |
| 6 | 骑乘解除与多人视角 | 龙玩家骑乘或背着其他玩家时施放化形 | 变身瞬间双方安全解绑不卡位置，且另一名观察者视角同步看到模型、皮肤与碰撞箱切换 |
| 7 | JSON 开关可配性 | 在技能 JSON 中分别将 `sync_mana: false` / `sync_cooldown: false` / `dismount: false` 并 `/reload` | 各分支按配置生效：关闭魔力同步时切换后魔力归零；关闭冷却同步时切后新形态技能冷却为 0；关闭解除骑乘时保持骑乘 |

## 2026-12-09 执行记录

- Task 1–4 已实施。经 DS 源码与实际依赖 JAR 核对，增加了客户端旧施法停止包和无合法体型的提前返回，分别保留当前及目标成长，同步零冷却，并在目标属性刷新后恢复魔力。满栏时优先同步源槽位，仍保留目标技能列表。
- Task 5 全量构建于 21:19:51（UTC+08:00）启动。`.\gradlew.bat build --rerun-tasks --no-build-cache` 退出码 0，编译告警 0，`test` 为 `NO-SOURCE`。用 `ZipFile` 和 `javap` 核对 JAR 类签名与 `behuman` 注册。
- 开发客户端于 21:24:27 进入一次性验证世界。两份迁移 JSON 在技能命令的补全中均可见，确认 Codec 和注册表加载。运行日志还包含其他模组的资源告警。
- Task 6 已完成整合包文件迁移。安装 JAR 的 SHA-256 与构建产物一致，两份技能保留引导动画、结束音效和女巫粒子。7 个旧函数已从生效目录移入 `D:\BeLoong\behuman-migration-backup-20261209\retired-functions`，旧 JAR 与 JSON 同目录备份，生效目录的文本检索没有旧函数引用。
- 作者已完成整合包侧全部化形功能实机验收并复核日志，表现正常，未见 `beloong:behuman` 相关错误。
- 复查后已补充 `BeHumanEffect` 的 `NO_GROWTH` 目标成长兜底与 `transform` Codec 校验，同步更新双侧设计文档并清理临时迁移备份目录；新 JAR 已重新全量构建并部署至整合包 `mods/`。
- 终审复查第 1–5 项已于 `BeHumanEffect.java` 修复（`sync_growth: false` 首切初始化、0 级技能冷却守卫、`SyncDisableAbility` 自动禁用补发、下骑取消中止与空成长阶段前置拦截），整合包 JSON 按裁定保持不变，新 JAR 已全量重建并部署至整合包 `mods/`。
