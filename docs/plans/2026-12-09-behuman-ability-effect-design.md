# 「化形」（`beloong:behuman`）自制龙之生存技能效果设计

> **文档性质：** `BeLoong-Core` 新增 Dragon Survival（下称 DS）能力实体效果 `beloong:behuman` 的权威设计文档。  
> **目标：** 用模组侧数据驱动技能效果取代整合包侧过时且依赖硬编码 `stage` / `mcfunction` 的化形实现。  
> **状态：** 已实施并实机验收（含终审复查第 1–5 项修复）；现行细节见 §六–§八，运行和整合包验收见实施计划。  
> **源码基线：** DS **2.0.78**（`D:\Minecraft\开源模组参考文件\DragonSurvival`）、`BeLoong-Core` `1.1.2`（`master`）。

---

## 一、设计目标与边界

1. **纯数据驱动与高可扩展性**：
   - 在 `AbilityEntityEffect.REGISTRY` 注册 `beloong:behuman`（`BeHumanEffect`）。
   - 物种配对关系、默认体型兜底与各类同步行为均在 `dragon_ability/*.json` 内配置；整合包侧新增龙娘只需编写数据包/资源包，无需改动 Java 代码。
   - **完全摆脱硬编码 `DragonStage` ID**：不再在配置或命令里写死阶段名，目标物种阶段由 DS 根据同步后的成长值自动推导。
   - 动画、施法时长、粒子、音效继续沿用 DS 原生能力框架（`activation.sound`、`activation.animations`、并行 `dragonsurvival:particle` action），本效果只负责形态切换与状态同步。
2. **成长值同步**：切换物种时同步双方 `growth` 与 `desiredGrowth`，确保不会丢失成长，也不会在下一 tick 被 DS 的 `lerpGrowth` 拉回旧物种历史值。
3. **身体类型（`DragonBody`）记忆**：记住玩家在各物种下（尤其是化形前原龙）所使用的 `DragonBody`，切回后准确还原；同时具备合法性校验与多级兜底。
4. **魔力、冷却、骑乘与额外技能同步**：支持按 JSON 开关控制魔力保留、冷却同步、解除骑乘，并实现额外习得技能（`/dragon-ability add` 与元素魔源 `EssenceItem` 习得）、手动升级技能等级及主动技能快捷栏的同步。

---

## 二、JSON 数据结构设计

`beloong:behuman` 挂载于 `actions[].target_selection.applied_effects.entity_effect[]`（配合 `target_type: "dragonsurvival:self"`）：

```jsonc
{
  "effect_type": "beloong:behuman",
  "sync_growth": true,
  "sync_mana": true,
  "sync_cooldown": true,
  "sync_extra_abilities": true,
  "sync_hotbar": true,
  "dismount": true,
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

### 2.1 字段说明

| 字段 | 类型 | 默认值 | 说明 |
|---|---|---|---|
| `effect_type` | `ResourceLocation` | 必填 | 固定为 `"beloong:behuman"` |
| `sync_growth` | `boolean` | `true` | 是否把当前物种的 `growth` 同步到目标物种并钳制到其合法阶段区间 |
| `sync_mana` | `boolean` | `true` | 是否保留当前魔力（按目标物种最大魔力上限钳制）；`false` 时沿用 DS `setSpecies` 默认清零逻辑 |
| `sync_cooldown` | `boolean` | `true` | 是否把当前触发技能的冷却（及原物种技能剩余冷却）同步到目标物种对应技能实例 |
| `sync_extra_abilities` | `boolean` | `true` | 是否同步原物种额外习得的技能（含魔源/指令赋予）、手动升级等级与手动开关状态 |
| `sync_hotbar` | `boolean` | `true` | 是否将原物种 `0~3` 号主动技能快捷栏映射同步到目标物种 |
| `dismount` | `boolean` | `true` | 是否在形态切换前解除当前骑乘与被骑乘关系并重置 `passengerId` |
| `transform` | `List<TransformEntry>` | 必填 | 物种双向转化配对列表（支持单条一龙一技，也支持多条多龙共用一技） |

### 2.2 `transform` 元素字段顺序与语义

默认排版顺序为**先物种后身体**（解码兼容任意键序，`dragon_body` / `human_body` 均可选）：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| `dragon_species` | `ResourceKey<DragonSpecies>` | 是 | 龙形态物种 ID |
| `dragon_body` | `Optional<ResourceKey<DragonBody>>` | 否 | 切回龙形态时、若玩家附件里尚无历史体型记忆时的兜底体型 |
| `human_species` | `ResourceKey<DragonSpecies>` | 是 | 龙娘（人形）物种 ID |
| `human_body` | `Optional<ResourceKey<DragonBody>>` | 否 | 首次化形或尚无历史体型记忆时使用的默认人形体型 |

**双向匹配规则：**
- 当玩家当前物种等于 `dragon_species` → 目标物种为 `human_species`，JSON 兜底体型取 `human_body`；
- 当玩家当前物种等于 `human_species` → 目标物种为 `dragon_species`，JSON 兜底体型取 `dragon_body`；
- 均不匹配（或非龙玩家 / 非 `ServerPlayer`）→ 记录调试/警告日志并安全返回，不修改任何状态。

---

## 三、核心机制与源码级流程

### 3.1 体型（`DragonBody`）持久化记忆

**依据（DS `DragonStateHandler.java:108-109, 416-422`）：**
- DS 仅在 `savedGrowth` / `savedDesiredGrowth` 中按物种保存成长值，**不保存各物种的历史 `dragonBody`**。
- 当 `setSpecies` 发现旧 `body` 对新物种不合法（`!species.value().isValidForBody(body)`）时，会调用 `DragonBody.getRandomUnlocked(serverPlayer)` 随机分配。

**设计：**
1. 在 `com.zonlong.beloong.registry.ModAttachments` 注册玩家持久化数据附件 `MORPH_BODIES`：
   - 存储类型：`MorphBodies`（内部封装 `Map<ResourceKey<DragonSpecies>, ResourceKey<DragonBody>>`；编解码使用 `Codec.unboundedMap(...)` 时需在反序列化或构造时拷贝为可写 `HashMap` 或每次写入替换为新 `Map.copyOf`，防止 DFU 返回不可变 `Map` 导致重进存档后 `.put()` 抛 `UnsupportedOperationException`）；
   - **必须带 `.copyOnDeath()`**，确保龙娘状态下死亡复活后不会丢失原龙体型记忆。
2. **写入**：每次成功切换前，记录 `oldSpeciesKey -> oldBodyKey` 到 `MORPH_BODIES`（双向均记，方便玩家在龙娘编辑器更换人形体型后切走再切回同样保留）。
3. **解析与切换顺序（关键）**：
   - 先解析目标 `Holder<DragonBody>`（记忆附件 → `TransformEntry` 可选 `human_body` / `dragon_body` → `DragonBody.getRandomUnlocked(targetSpecies, DragonBody.getBodies(serverPlayer, false))` → 列表为空时兜底 `DragonBody.getRandom(registryAccess, targetSpecies)`）；
   - **在调用 `handler.setSpecies(...)` 之前** 先调用 `handler.setBody(serverPlayer, targetBodyHolder)`，使 `setSpecies` 检查 `species.value().isValidForBody(body())` 直接通过，从而跳过 `setSpecies` 内部触发的 `DragonBody.getRandomUnlocked(serverPlayer)` 意外随机抽体。

---

### 3.2 成长值与阶段自动同步

**依据（DS `DragonStateHandler.java:171-247, 275-292, 425-426`）：**
- `setSpecies` 会按目标物种各自保存的 `savedGrowth` 与 `savedDesiredGrowth` 还原值（首次进入新物种时为 `startingGrowth`）。
- 若只改 `growth` 而不改 `desiredGrowth`，下一 tick `lerpGrowth` 会把成长值平滑拉回旧 `savedDesiredGrowth`。

**设计（当 `sync_growth = true` 时）：**
1. 切换前保存 `oldGrowth`（以及 `isGrowthStopped` / `isGrowing`）。
2. `setSpecies` 与 `setBody` 完成后，计算目标物种所有阶段的 `[minGrowth, maxGrowth]` 边界，将 `oldGrowth` 钳制为 `targetGrowth`。
3. 依次调用：
   - `handler.setDesiredGrowth(serverPlayer, targetGrowth)`
   - `handler.setGrowth(serverPlayer, targetGrowth, true)`（`forceUpdate = true`）
4. 并恢复 `handler.isGrowthStopped` 与 `handler.isGrowing`。
5. `setGrowth(..., true)` 会自动由 DS 完成：`updateGrowthAndStage` 定位正确 `DragonStage` → 重算阶段属性修饰符 → `refreshDimensions()` 刷新碰撞箱 → `handleAutoUpgrades` 同步成长型技能等级 → 触发 `DSAdvancementTriggers.BE_DRAGON`（保证首次化形成就正常达成）。

---

### 3.3 技能、等级、冷却与快捷栏同步

**依据（DS `MagicData.java:73-74, 134-150, 363-396, 505-573` & `DragonAbilityInstance.java:206-215, 301-317`）：**
- `MagicData.abilities` 与 `MagicData.hotbar` 均按 `ResourceKey<DragonSpecies>` 分桶存储。
- 整合包 `dragonsurvival-server.toml` 中 `save_all_abilities = true`：`setSpecies` 内部的 `refreshMagicData(player, false)` 在目标物种首次初始化时只从 `species.abilities()` 标签读取固有技能，后续切换只改 `currentSpecies` 指针，不会把额外习得的技能（`/dragon-ability add`、化龙核心魔源 `EssenceItem`）带过去；同时会执行 `magic.setCurrentMana(player, 0)` 清空魔力。
- `BeHumanEffect#apply` 在 `DragonAbilityInstance#tickActions`（`:207`）内被调用。`setSpecies` 把 `MagicData.currentSpecies` 改到目标物种且 `MagicData#setCurrentSpecies` 将旧物种实例 `setActive(false)` 后，返回 `tickActions:213` 时的 `stopCasting(dragon, false)` 作用在目标物种同名技能上；且因目标物种实例的 `currentTick == 0`（`isApplyingEffects() == false`），DS **不会**自动触发 `release()` 施加冷却。

**同步策略：**
1. **切换前抓拍快照**：
   - 记录 `oldMana = magic.getCurrentMana()`；
   - 记录 `oldAbilities` 快照：`key -> (holder, level, cooldown, isManuallyDisabled)`；
   - 记录 `oldHotbar` 快照：`slot (0~3) -> abilityKey`；
   - 计算本次施法触发的冷却值：`triggerCooldown = (serverPlayer.hasInfiniteMaterials() && !ability.isPassive()) ? 0 : ability.value().activation().getCooldown(ability.level())`。
2. **额外技能与等级同步（当 `sync_extra_abilities = true`）**：
   - 在 `setSpecies` + `setGrowth` 完成后，遍历 `oldAbilities` 快照：
     - **缺失技能补全**：若目标物种当前 `magic.getAbilities()` 中不存在该 `key`，调用 `magic.addAbility(serverPlayer, snapshot.holder)`（`dragon_growth` / `condition_based` 技能按当前成长自动计算等级；无 `upgrade` 技能自动满级）。
     - **手动升级类技能等级同步**：若该技能在目标物种中的 `UpgradeType` 为 `ExperiencePointsUpgrade`（如 `beloong:air_strike`）或 `ItemUpgrade`（非成长/条件自动推导），同步其等级（`targetInstance.setLevel(snapshot.level)`）。
     - **手动开关状态同步**：同步 `isManuallyDisabled`（`targetInstance.setDisabled(serverPlayer, snapshot.isManuallyDisabled, true)`）。
   - **增补原则**：只向目标物种补入缺失技能与同步对应状态，**不删除**目标物种自身标签里独有的固有技能（保留未来为特定龙娘单独配置人形专属技的空间）。
3. **快捷栏槽位同步（当 `sync_hotbar = true`）**：
   - 切换前通过公共方法 `magic.fromSlot(slot)`（`0 <= slot < MagicData.HOTBAR_SLOTS`）捕获源物种快捷栏布局（注意：`MagicData#getHotbar()` 是 `private` 方法）；
   - 切换后使用公共方法 `magic.slotFromAbility(key)` 与 `magic.moveAbilityToSlot(key, slot)` 对齐布局。需注意 DS 的 `moveAbilityToSlot` 在 `currentSlot == NO_SLOT` 且目标槽已有其他技能（例如目标独有主动技）时会将其覆盖丢失：对齐前若 `slotFromAbility(key) == NO_SLOT`，应先把目标槽原有技能挪到空槽（或先把 `key` 放入空槽再与目标槽对调）。
4. **冷却同步（`sync_cooldown`）与施法收尾时序**：
   - 在调用 `handler.setSpecies(...)` **之前**，先调用 `SyncStopCast.handleServer(serverPlayer, ability.key())` 终止当前引导并触发原物种实例 `release()`（清理追踪玩家动画/音效、置 `isCasting = false` 并给原形态挂上 `triggerCooldown`）；这样即使目标物种不含 `ability.key()`，也不会出现 `tickActions` 返回后 `SyncStopCast.handleServer` 找不到实例而导致 `isCasting` 卡死的问题；
   - 若 `sync_cooldown = true`：切换物种与补全技能后，把所有原物种快照中 `cooldown > 0` 的技能剩余冷却同步到目标物种对应实例（`setCooldown(...)`），并将本次触发的 `triggerCooldown` 写入目标物种对应 `ability.key()` 实例（防止变身后 0 冷却秒切）。
5. **魔力保留（`sync_mana`）**：
   - 若 `sync_mana = true`：`magic.setCurrentMana(serverPlayer, Math.min(oldMana, ManaHandler.getRawMaxMana(serverPlayer)))`。

### 3.4 骑乘解除与最终同步收尾

1. **解除骑乘（当 `dismount = true`）**：
   - 切换前执行 `serverPlayer.stopRiding()`、`serverPlayer.ejectPassengers()` 与 `handler.setPassengerId(DragonRidingHandler.NO_PASSENGER)`，避免巨龙与龙娘体型跨度过大导致骑乘骨点偏移或碰撞异常。
2. **最终网络同步顺序**：
   - 执行 `SyncComplete.handleDragonSync(serverPlayer, false)`（重算全部属性并刷新尺寸，传 `false` 避免重复覆盖已处理好的 `MagicData`）；
   - 向追踪玩家及自身发送 `new SyncComplete(serverPlayer.getId(), handler.serializeNBT(serverPlayer.registryAccess()))`；
   - 向自身发送最终权威的 `new SyncMagicData(magic.serializeNBT(serverPlayer.registryAccess()))`（含完整技能列表、等级、冷却、魔力与快捷栏）。

---

## 四、客户端细节与兼容性核对

1. **皮肤首次初始化（`SkinData.java:33-49, 72-95`）**：
   - 专用服务端 `SkinData.skinPresets` 为空；客户端启动时已为注册表内所有 `DragonSpecies` 预生成默认 `SkinPreset`。
   - 服务端发送 `SyncComplete` 后，客户端 `DragonStateHandler#deserializeNBT` 会设置 `refreshBody = true` 并调用 `compileSkin(stageKey())`，首次化形即可正常渲染龙娘部件与皮肤。
2. **专用服务端安全**：
   - `BeHumanEffect` 与 `ModAttachments.MORPH_BODIES` 不引用任何客户端专属类；效果入口限定 `target instanceof ServerPlayer`。
3. **与元素魔源（`EssenceItem`）的协同**：
   - `MagicData.currentSpecies` 与对应 `abilities` Map 在切换后已正确填充，玩家在龙娘或龙形下均可正常潜行右键使用魔源习得新技能，并在下次化形/还原时由 `sync_extra_abilities` 自动双向同步。

---

## 五、已知边界与刻意取舍

1. **限次成长道具计数（`DragonStateHandler.usedGrowthItems`）不同步 / 不保护（刻意不做）**：
   - **机制说明**：DS 支持在 `dragon_stage/*.json` 的 `growth_items` 中配置 `maximum_usages`（默认 `-1` 为无限），并在 `DragonStateHandler.usedGrowthItems`（`Map<DragonStage, Map<Item, Integer>>`）中按阶段记录已使用次数。当 `updateGrowthAndStage` 落到物种 `startingGrowth` 时会清空该表（`DragonStateHandler.java:286-291`）。
   - **取舍**：经核查整合包现行全部 `dragon_stage` JSON 均未启用 `maximum_usages`，且本次设计追求不侵入 DS 私有字段（不新增 `DragonStateHandler` 的 `@Accessor` Mixin），因此**刻意不做 `usedGrowthItems` 的跨形态同步或保护**。若未来整合包启用了限次成长道具，届时再评估补充对应 Mixin 保护。
2. **双向增补而非全量镜像**：
   - 若未来某龙娘形态配置了“仅人形独有的技能”，切换不会将其从人形物种删除；只有玩家主动习得（原物种拥有、目标物种缺失）的技能会被同步过去。
3. **旧整合包文件清理时机**：
   - 本次在模组侧完成 `beloong:behuman` 注册与构建后，整合包侧需将 `behuman.json` / `be_tundra_human.json` 中的 `dragonsurvival:run_function` 替换为 `beloong:behuman` 并移除废弃的 `behuman*.mcfunction` 与 `be_tundra_human*.mcfunction`（可同步安排在整合包迁移步骤中）。

## 六、2026-12-09 修订（rev 1）：实施时核对的状态边界

- 分别同步当前成长和待插值的目标成长，由 DS 按目标物种钳制。这样玩家在吃成长道具后立即化形，尚未完成插值的成长仍会继续。
- 发送旧施法停止包给施法玩家本人后才切换物种。目标体型记忆和 JSON 兜底失效时，由 DS 随机选合法体型；无合法体型时记录警告并保持原状态。
- 共享技能同步的冷却包含 0，覆盖非当前物种暂停计时留下的值。关闭冷却同步时沿用目标物种自身的冷却。
- 快捷栏先对调已在栏内的技能，再补源栏中缺席的技能。满栏时优先保留有效源槽位，挪出的技能仍可在技能列表中找到。
- 目标成长属性刷新后再恢复魔力，由 DS 公开方法钳制到目标上限。关闭魔力同步时沿用 DS 的重置规则，仍受保留魔力下限约束。
- 额外技能增补按源物种已持有、目标物种缺失的集合计算，与实施计划 Task 4 一致。

## 七、2026-12-09 修订（rev 2）：复查加固与实机验收

- **目标成长未初始化兜底**：`BeHumanEffect#apply` 在同步成长前校验 `oldDesiredGrowth == DragonStateHandler.NO_GROWTH`，此时改传 `oldGrowth`，避免 `setDesiredGrowth` 的 `clampGrowth` 将 `-1` 夹成阶段下限 `10.0` 导致后续成长插值回拉。
- **`transform` Codec 加载期校验**：在 `BeHumanEffect.CODEC` 中校验 `transform` 非空、单条映射非自环（`dragon_species != human_species`）且无重复物种，配置错误会在数据包加载阶段显式报错而非运行时静默失效。
- **整合包实机与日志复核**：作者已在整合包侧完成全部化形功能实机测试，功能表现正常；核对整合包 `latest.log` / `debug.log` 未发现 `BeHumanEffect`、`MorphBodies` 或技能数据包异常（仅见整合包 `aether_body_human` 因未设 `rideable: false` 且 `qinglong.geo.json` 缺少 `MountingBone` 产生的既有 DS 渲染警告性报错）。

## 八、2026-12-09 修订（rev 3）：终审缺陷修复（第 1–5 项）

依据 `docs/reviews/2026-12-09-behuman-ability-effect-final-review.md` 与用户裁定，在 `BeHumanEffect.java` 落地以下 5 项修复（第 6 项 `animations.end` 观察者截断与第 7 项粒子逐包发包不改代码）：

- **关闭成长同步首次切种兜底**：`sync_growth = false` 且 `setSpecies` 后目标成长仍为 `NO_GROWTH`（或 `!handler.isDragon()`）时，以 `targetSpecies.value().getStartingGrowth(...)` 初始化当前值与目标值，防止 `dragonStage` 置空丢失龙身份；已有目标物种存档时继续沿用目标存档成长。
- **0 级未解锁技能冷却守卫**：`synchronizeCooldowns` 仅对 `level >= DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS` 的技能写冷却，触发冷却计算亦增加同守卫，避免 `minecraft:lookup` 冷却表以索引 `-1` 越界中断服务端 tick。
- **自动禁用状态补发**：发完 `SyncMagicData` 后遍历目标物种技能，对 `instance.isDisabled(false)` 为真的实例补发 `SyncDisableAbility(..., true, false)`，防止客户端丢失已有自动禁用状态。
- **下骑取消检查**：`dismount` 按实际解除结果清理对应 `passengerId` 并返回是否已脱离所有骑乘/背负关系；若下骑事件被取消导致仍存在载具或乘客，记录告警并中止本次化形。
- **空成长阶段前置拦截**：在修改任何玩家状态前校验 `targetSpecies.value().getStages(player.registryAccess()).size() == 0`，提前告警返回以避免 DS `DragonStage.get` NPE。
