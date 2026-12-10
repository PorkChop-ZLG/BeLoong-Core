# 原创物品「忘忧露」（`beloong:worry_free_dew`）设计文档

> **文档性质：** `BeLoong-Core` 新增自定义饮品 `beloong:worry_free_dew`（忘忧露）的设计文档。  
> **状态：** 已实施、无缓存构建并通过实机与日志验收（2026-12-10）。发包时序修订见 §七。<br>
> **源码基线：** Dragon Survival **2.0.78**（`D:\Minecraft\开源模组参考文件\DragonSurvival`）、`BeLoong-Core`（版本见 `gradle.properties`）。  
> **相关总设计：** [自定义物品总设计](../自定义物品总设计.md)

---

## 一、背景与需求边界

当整合包更新龙之生存（下称 DS）技能数据包（新增技能、改名/删旧技能、调整成长解锁或等级上限）时，旧存档玩家已持久化的 `MagicData` 不会自动补齐新增技能；而直接使用 DS 内置命令 `/dragon-ability refresh` 会清空当前物种的全部技能与快捷栏，抹除玩家手动升级的等级以及通过元素魔源（`EssenceItem`）或指令额外习得的技能。

**忘忧露（`beloong:worry_free_dew`）** 是一瓶面向旧存档平滑升级的饮品，核心需求如下：

1. **人龙通用饮品**：人类与任意龙形态均可饮用（无饱食度门槛、不触发龙类食谱中毒惩罚），人类喝下无实际效果；饮用后消耗 1 瓶并留下空玻璃瓶（创造模式不消耗）。
2. **无损刷新当前龙物种技能列表（方案 A + 作用范围 A）**：
   - 仅更新玩家**当前龙物种**的技能桶（零 Mixin；若后续使用 `beloong:behuman` 化形，化形自身的技能同步机制会顺带将新增技能带入另一形态）；
   - **纯无损增补**：补齐当前物种 `species.abilities()` 标签中玩家尚未持有的全部技能，刷新自动升级类技能等级与快捷栏合法性；**保留**玩家已有的全部技能、手动升级等级、额外习得技能（魔源/指令）、冷却、魔力与手动开关状态。
3. **无内置合成表，仅加入创造模式页签**：模组侧不提供任何 `recipe/*.json`（获取方式与配方由整合包侧按需配置），仅注册并加入 `beloong:beloong_tab`（「化龙」创造模式物品栏）。
4. **16×16 原创图标**：以用户提供的古风金纹执壶参考图为器型蓝本，结合方案 A 的「中式琉璃露瓶 + 泛微光淡青/碧翠仙露」色调，调用生图模型出高分辨率原图后再按项目像素化规范转为 16×16 MC 物品贴图。

---

## 二、物品属性与交互设计

### 2.1 基础属性

| 属性 | 取值 | 说明 |
|---|---|---|
| 物品 ID | `beloong:worry_free_dew` | 注册于 `ModItems` |
| Java 类 | `com.zonlong.beloong.item.effect.WorryFreeDewItem` | 继承 `net.minecraft.world.item.Item` |
| 创造页签 | `ModCreativeModeTabs.BELOONG_TAB` | 置于自定义消耗品区（永恒猪排后、元素魔源前） |
| 最大堆叠 | `16` | 同原版蜂蜜瓶，便于整合包发放与携带 |
| 稀有度 | `Rarity.RARE` | 青色名称，与淡青仙露视觉呼应 |
| `FoodProperties` | **不设置（`null`）** | 关键设计：见 §2.2 |
| `craftRemainder` | `Items.GLASS_BOTTLE` | 标准瓶装饮品契约（兼容整合包未来可能的配方） |
| 饮用动画 / 时长 | `UseAnim.DRINK` / `32` tick（1.6 秒） | 同原版药水 `PotionItem` |
| 饮用音效 | `SoundEvents.GENERIC_DRINK` | 覆写 `getDrinkingSound()` 与 `getEatingSound()` |

### 2.2 为什么不挂 `FoodProperties`（DS 源码依据）

根据 DS [`DragonFoodHandler.java:42-66`](file:///D:/Minecraft/%E5%BC%80%E6%BA%90%E6%A8%A1%E7%BB%84%E5%8F%82%E8%80%83%E6%96%87%E4%BB%B6/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/handlers/DragonFoodHandler.java#L42-L66)：

- 当物品带有非空 `FoodProperties` 且不在当前龙物种的 `diet_entries` 中时，DS 在 `requireDragonFood = true` 下会将其替换为 `getBadFoodProperties()`（施加饥饿与 50% 中毒）。
- 模仿原版 `PotionItem` / `HoneyBottleItem` 的无食物饮用方式：覆写 `use(...)` 调用 `ItemUtils.startUsingInstantly(level, player, hand)`，由 `finishUsingItem(...)` 完成效果与扣减，**完全不触发 `DragonFoodHandler`**。人和任意龙种（含未来新增龙种）在满饥饿度下均可直接饮用，无需修改任何 `diet_entries.json`。

### 2.3 消耗与空瓶返还规则

参考原版 [`PotionItem.java:49-83`](file:///D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/world/item/PotionItem.java#L49-L83) 与 [`HoneyBottleItem.java:26-49`](file:///D:/Minecraft/BeLoong-Core/build/review-src/neoforge-21.1.236/net/minecraft/world/item/HoneyBottleItem.java#L26-L49)（双端一致执行物品扣减，服务端执行技能刷新与提示）：

1. 触发 `CriteriaTriggers.CONSUME_ITEM`（服务端）、计入 `Stats.ITEM_USED`、发出 `GameEvent.DRINK`。
2. 无论人类还是龙、无论技能是否产生变化，饮用完成均正常消耗 1 瓶（创造模式 `hasInfiniteMaterials()` 不消耗且不塞空瓶）。
3. 生存模式下返还 1 个 `Items.GLASS_BOTTLE`：
   - 手中仅剩 1 瓶时，`stack.consume(1, player)` 后直接返回 `new ItemStack(Items.GLASS_BOTTLE)` 放回原手持槽位；
   - 堆叠 > 1 时，向背包添加 1 个空玻璃瓶；若背包已满则调用 `player.drop(bottle, false)` 掉落在脚下，不静默吞瓶。

---

## 三、服务端技能刷新算法（纯 DS 公开 API，零 Mixin）

当 `entity instanceof ServerPlayer serverPlayer` 完成饮用时：

1. **人类分支（`!DragonStateProvider.isDragon(serverPlayer)`）**：
   - 不做任何技能改动；
   - 发送 actionbar 提示：`item.beloong.worry_free_dew.human_no_effect`。
2. **龙分支（`handler.isDragon()`）**：
   - 获取当前物种 `Holder<DragonSpecies> species = handler.species()`；若异常为空，记录 `[BeLoong] worry_free_dew: ...` 警告并发送 `state_error` 提示后返回。
   - 获取 `MagicData magic = MagicData.getData(serverPlayer)`：
     - **防御 `currentSpecies == null` 不可变 Map**：若 `magic.getAbilities().isEmpty()`，先调用 `magic.setCurrentSpecies(serverPlayer, species.getKey())`，确保当前物种桶已初始化为可写 `HashMap`（且因表为空不会导致被动技能闪烁）。
   - **① 清理无效快捷栏槽位（优先腾位）**：调用 `magic.validateHotbar()`（[`MagicData.java:635-652`](file:///D:/Minecraft/%E5%BC%80%E6%BA%90%E6%A8%A1%E7%BB%84%E5%8F%82%E8%80%83%E6%96%87%E4%BB%B6/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/attachments/MagicData.java#L635-L652)），先清除因旧技能删档/改名或改为被动而失效的快捷栏槽位，让后续新补全的主动技能可顺利填入空位。
   - **② 增补当前物种缺失技能**：
     - 遍历 `species.value().abilities()`，对每个 `abilityHolder`：
       - 若 `magic.getAbility(abilityHolder.getKey()) == null`，调用 `magic.addAbility(serverPlayer, abilityHolder)` 并累加 `addedCount`（若因异常抛 `UnsupportedOperationException`，安全记日志并报 `state_error`）。
     - `magic.addAbility` 会自动处理：无 `upgrade` 设为满级、有 `upgrade` 按当前成长初算等级、非被动且快捷栏有空位时自动入栏。
   - **③ 刷新全部技能等级与边界钳制**：
     - 记录各**原有技能**的刷新前等级，用于统计实际发生等级变动的数量 `updatedCount`；
     - 遍历 `magic.getAbilities().values()`：
       - **上限钳制**：先调用 `instance.setLevel(instance.level())`（若数据包调低了 `maximum_level`，立即安全钳回新上限）；
       - **自动升级重算**：
         - `DragonGrowthUpgrade`：`upgrade.attempt(serverPlayer, instance, InputData.growth((int) handler.getGrowth()))`（DS `DragonGrowthUpgrade#apply` 同时处理升级与降级）；
         - `ConditionUpgrade`：`upgrade.attempt(serverPlayer, instance, null)`；
         - `ExperienceLevelUpgrade`：`upgrade.attempt(serverPlayer, instance, InputData.experienceLevels(serverPlayer.experienceLevel))`；
         - `ExperiencePointsUpgrade` / `ItemUpgrade`：**保持玩家已手动升级的等级原样不变**；
       - **冷却上限钳制（防 `minecraft:lookup` 0 级越界）**：仅当 `instance.level() >= DragonAbilityInstance.MIN_LEVEL_FOR_CALCULATIONS && instance.cooldown() > DragonAbilityInstance.NO_COOLDOWN` 时调用 `instance.setCooldown(instance.cooldown())`，避免数据包缩短冷却后残留超限冷却，同时杜绝 0 级技能查表索引 `-1` 越界。
   - **④ 二次校验与双端同步**：
     - 再次调用 `magic.validateHotbar()`；
     - 发送 `new SyncMagicData(magic.serializeNBT(serverPlayer.registryAccess()))`；
     - 补发自动禁用状态（同 `BeHumanEffect` rev 3）：遍历 `magic.getAbilities().values()`，对 `instance.isDisabled(false)` 为 `true` 的技能发送 `new SyncDisableAbility(instance.key(), true, false)`，防止客户端在 `SyncMagicData` 重建后丢失既有自动禁用标志。
   - **⑤ 饮用反馈（服务端播发）**：
     - 音效：在头部位置播放 `SoundEvents.AMETHYST_BLOCK_CHIME`（volume `0.9F`，pitch `1.15F`），清脆通透、与仙露意象一致；
     - 粒子：在玩家周围播撒约 18 颗淡青色 `DustParticleOptions`（`#6BE8D6`，scale `0.9F`）与 8 颗 `ParticleTypes.END_ROD`（轻柔微光）；
     - Actionbar 提示（四选一，按实际变更给出精确数字）：
       - `addedCount > 0 && updatedCount > 0`：`item.beloong.worry_free_dew.refreshed_both`（`%s` 新增，`%s` 更新）
       - `addedCount > 0`：`item.beloong.worry_free_dew.refreshed_added`（`%s` 新增）
       - `updatedCount > 0`：`item.beloong.worry_free_dew.refreshed_updated`（`%s` 更新）
       - 二者皆为 0：`item.beloong.worry_free_dew.up_to_date`

---

## 四、本地化与 Tooltip 规范

严格遵守 `AGENTS.md` §五（`zh_cn.json` / `en_us.json` 键集、占位符 `%s`、`§` 颜色序列完全一致，并通过 `python tools\check_lang_parity.py`）与 §十一（Tooltip 多行拆成独立 `Component` 条目，不用单个字符串内的 `\n`）：

| 翻译键 | `zh_cn.json` | `en_us.json` |
|---|---|---|
| `item.beloong.worry_free_dew` | `忘忧露` | `Worry-Free Dew` |
| `item.beloong.worry_free_dew.tooltip.1` | `§b清冽微光的仙露，龙族饮用后可刷新当前物种的技能列表。` | `§bA shimmering dew that refreshes your current dragon species' ability list.` |
| `item.beloong.worry_free_dew.tooltip.2` | `§7保留已升级等级与额外习得的技能，对人类无效果。` | `§7Preserves upgraded levels and extra learned abilities; has no effect on humans.` |
| `item.beloong.worry_free_dew.human_no_effect` | `§7甘露清冽，但对人类似乎毫无效果` | `§7Refreshing dew, yet it seems to have no effect on humans` |
| `item.beloong.worry_free_dew.refreshed_both` | `§b忘忧露生效：新增 §e%s§b 项技能，更新 §e%s§b 项技能等级` | `§bWorry-Free Dew took effect: added §e%s§b ability(ies), updated §e%s§b level(s)` |
| `item.beloong.worry_free_dew.refreshed_added` | `§b忘忧露生效：已补全 §e%s§b 项新技能` | `§bWorry-Free Dew took effect: added §e%s§b new ability(ies)` |
| `item.beloong.worry_free_dew.refreshed_updated` | `§b忘忧露生效：已同步 §e%s§b 项技能等级` | `§bWorry-Free Dew took effect: updated §e%s§b ability level(s)` |
| `item.beloong.worry_free_dew.up_to_date` | `§b忘忧露生效：当前技能列表已是最新` | `§bWorry-Free Dew took effect: your ability list is already up to date` |
| `item.beloong.worry_free_dew.state_error` | `§c技能数据异常，请重新进入龙形态后再试` | `§cSkill data error; re-enter your dragon form and try again` |

---

## 五、16×16 物品图标美术与转换方案

1. **原图生成（`image-generator`）**：
   - 参考用户上传的古风金纹执壶（斜向构图、圆腹细颈、左侧卷云金柄、右侧细长弯流、底托金足、瓶腹金色火焰卷草纹）；
   - 按用户选定的 **方案 A** 将琉璃壶身与内部液体改为**泛微光的淡青/碧翠仙露**（半透明青翠琉璃，浅青白高光与金铜饰边形成高对比，纯色/透明干净背景便于去底），以像素艺术友好、轮廓清晰无杂边的方式生成高分辨率参考图。
2. **16×16 像素贴图转换**：
   - 沿用仓库 `tools/convert_element_sources.py` 的核心准则（Alpha/前景精确裁切至 14–15 px 有效区、二值透明度 0/255 杜绝半透明糊边、单元中心采样保留明暗对比、逐像素手工精修器型关键特征如金口/弯流/金柄/碧露高光）；
   - 产出目标路径：`src/main/resources/assets/beloong/textures/item/worry_free_dew.png`（严格 `16×16` RGBA），并在会话中同时呈现原图与放大后的 16×16 预览供确认。
3. **物品模型**：
   - `src/main/resources/assets/beloong/models/item/worry_free_dew.json`：`minecraft:item/generated` + `layer0: "beloong:item/worry_free_dew"`。

---

## 六、已知边界与刻意取舍

1. **不主动删除“仅移出物种 tag 但 JSON 仍存在”的技能（方案 A）**：因 DS `MagicData` 与 `EssenceItem` 不区分技能来源，为避免误删旧存档玩家用魔源额外学习的技能，忘忧露只做无损增补与等级重算；若旧技能文件已删除或改名（原文件移除），DS 读档阶段已自动清理旧条目，忘忧露负责补齐新条目。
2. **仅作用于当前物种桶（范围 A）**：不新增 `MagicData` `@Accessor` Mixin；玩家若持有双形态（如龙形 + 龙娘），在当前形态饮用后切形态时，`beloong:behuman` 会自动将新补齐的技能同步至对侧形态。
3. **无内置合成表**：按要求模组侧不加 `recipe`，由整合包侧自行决定合成表或商店/任务投放。

## 七、2026-12-10 修订（rev 1）：施法期间延迟技能同步

本节更新 §三第 2 步④的发包时序。完成饮用时服务端立即刷新技能，比较刷新前后的魔法数据。技能、快捷栏或冷却等数据未变化时跳过全量同步。若有变化且玩家正在施法，则每位玩家只保留一项待发送标记，施法结束后读取最新数据并同步，随包补发自动禁用状态。登出时清理标记，DS 在下次登录时同步已保存的技能数据。
