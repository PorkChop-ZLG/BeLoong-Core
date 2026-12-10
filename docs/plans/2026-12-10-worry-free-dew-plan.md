# 原创物品「忘忧露」（`beloong:worry_free_dew`）实施计划

> **对应设计文档：** [2026-12-10-worry-free-dew-design.md](2026-12-10-worry-free-dew-design.md)  
> **目标仓库：** `D:\Minecraft\BeLoong-Core`（模组侧）；验证通过后按需构建 JAR 并同步至整合包 `mods/`。  
> **实施原则：** 零 Mixin、纯 DS 2.0.78 公开 API、中英语言键机检通过、0 新增编译告警。

---

## 任务拆解

### Task 1：生成原图并制作 16×16 像素图标
1. 将用户上传的古风金纹执壶参考图作为输入，调用 `image-generator` 生成「古风金纹琉璃执壶 + 泛微光淡青/碧翠仙露」风格的高清图标原图（透明或纯白/纯黑单色干净背景、清晰轮廓）。
2. 用 Python（PIL）提取透明通道/去底并缩放到 `16×16` RGBA（二值 Alpha 0/255，保留斜向执壶轮廓、金口/金柄/金纹、右侧壶嘴与碧青露水层次），必要时微调单像素高光与外轮廓，使 16×16 在游戏物品栏中辨识度清晰。
3. 输出最终贴图到：
   - `src/main/resources/assets/beloong/textures/item/worry_free_dew.png`（验证尺寸严格 `16×16`、模式 `RGBA`）。
4. 生成一份放大预览图（放于会话 scratch/artifact 目录，不污染仓库源码树），在交付时展示给用户确认视觉效果。

### Task 2：实现 `WorryFreeDewItem` 与注册
1. 新建 `src/main/java/com/zonlong/beloong/item/effect/WorryFreeDewItem.java`：
   - 继承 `Item`，属性：`stacksTo(16)`、`rarity(Rarity.RARE)`、`craftRemainder(Items.GLASS_BOTTLE)`，不设 `FoodProperties`。
   - 覆写 `use`（`ItemUtils.startUsingInstantly`）、`getUseAnimation`（`UseAnim.DRINK`）、`getUseDuration`（`32`）、`getDrinkingSound` / `getEatingSound`（`SoundEvents.GENERIC_DRINK`）。
   - 覆写 `appendHoverText`：添加 2 条独立 `Component.translatable(...)`（`tooltip.1`、`tooltip.2`），不依赖 `\n`。
   - 覆写 `finishUsingItem`：
     - 服务端区分人类（提示无效果）与龙（执行 `refreshDragonAbilities`）；
     - 统一触发 `CONSUME_ITEM`、`ITEM_USED`、`GameEvent.DRINK`，非创造模式消耗 1 瓶并返还 `Items.GLASS_BOTTLE`（满背包掉落）。
   - 实现 `refreshDragonAbilities(ServerPlayer, DragonStateHandler)`：
     - 物种为空或 `MagicData` 状态异常时记录 ASCII `[BeLoong] worry_free_dew: ...` 日志并提示 `state_error`；
     - `magic.getAbilities().isEmpty()` 时先 `magic.setCurrentSpecies(player, species.getKey())`；
     - `validateHotbar()` → 遍历 `species.value().abilities()` 对缺失项调用 `addAbility` 统计 `addedCount` → 遍历全部技能钳制上限、重算 `DragonGrowthUpgrade` / `ConditionUpgrade` / `ExperienceLevelUpgrade` 统计 `updatedCount`（手动升级类原样保留）、对已解锁且冷却 > 0 的技能钳制冷却 → 二次 `validateHotbar()`；
     - 发送 `SyncMagicData` + 对 `instance.isDisabled(false)` 补发 `SyncDisableAbility(..., true, false)`；
     - 播放 `SoundEvents.AMETHYST_BLOCK_CHIME`、播撒淡青 `DustParticleOptions` + `END_ROD` 粒子、按 `addedCount`/`updatedCount` 发送对应 actionbar 提示。
2. 修改 `src/main/java/com/zonlong/beloong/item/ModItems.java`：
   - 注册 `public static final DeferredItem<Item> WORRY_FREE_DEW = Items.register("worry_free_dew", WorryFreeDewItem::new);`（保持件数同步，总数 19 → 20）。
3. 修改 `src/main/java/com/zonlong/beloong/item/ModCreativeModeTabs.java`：
   - 在 `BELOONG_TAB` 的 `displayItems` 中 `output.accept(ModItems.WORRY_FREE_DEW);`（位于 `ETERNAL_PORKCHOP` 之后、`METAL_ESSENCE` 之前）。

### Task 3：物品模型、中英语言文件与文档更新
1. 新建 `src/main/resources/assets/beloong/models/item/worry_free_dew.json`（`minecraft:item/generated` + `beloong:item/worry_free_dew`）。
2. 更新 `src/main/resources/assets/beloong/lang/zh_cn.json` 与 `en_us.json`：按设计文档 §四 成对补齐 9 个翻译键，确保字母排序区间、占位符与 `§` 颜色序列完全一致。
3. 确认无任何 `data/beloong/recipe/*worry_free_dew*` 文件。
4. 更新权威文档 `docs/自定义物品总设计.md`：
   - 在顶部专项文档索引表加入「忘忧露」条目；
   - 在 §三 物品清单补入第 20 件 `worry_free_dew` 并更新件数口径（19 → 20）及修订说明。

### Task 4：自动化检查与全量构建验证
1. 语言一致门：`python tools\check_lang_parity.py`（退出码 0，0 差异）。
2. 三处件数一致性核对：`ModItems` 注册数 = `models/item/*.json` 文件数 = `ModCreativeModeTabs` `accept` 数 = `20`。
3. 贴图规格核对：Python 校验 `worry_free_dew.png` 为 `16×16` RGBA、无意外半透明杂边。
4. 全量无缓存构建：`.\gradlew.bat build --rerun-tasks --no-build-cache`（带时间戳、退出码 0、0 新增告警）。
5. 产物核验：使用 `ZipFile` 与 `javap` 确认 `WorryFreeDewItem.class`、`worry_free_dew.json`、`worry_free_dew.png` 及更新后的 lang 文件均已打入 `build/libs/beloong-<版本>.jar`。
6. 如用户需要立即在整合包测试，将新 JAR 复制到 `d:\BeLoong\.minecraft\versions\BeLoong\mods\` 并校验 SHA-256。

---

## 实机验收清单

| # | 场景 | 操作 | 期望结果与判据 |
|---|---|---|---|
| 1 | 创造栏与外观 | 打开「化龙」创造标签页，查看并手持 `忘忧露` | 位于永恒猪排后、金魔源前；青色名称（RARE）、16 堆叠、2 行 tooltip 正常换行显示；16×16 贴图清晰无紫黑块/毛边；JEI/配方书无模组内置合成表 |
| 2 | 人类饮用 | 非龙玩家在生存模式（满饱食度、分别测试 1 瓶与堆叠 > 1 瓶及满背包）右键饮用 | 正常播放喝药动画与音效（1.6s），消耗 1 瓶并返还 1 个空玻璃瓶（满背包掉在脚下），actionbar 显示“对人类无效果”，无中毒/饥饿等负面状态 |
| 3 | 龙饮用（增补缺失技能） | 以太龙或苔原龙（成长 ≥ 150）先用 `/dragon-ability remove @s <某固有技能>` 模拟旧存档缺新技能，再学习额外技能（`/dragon-ability add @s beloong:life_heal`）并手动升级一个经验技能、调整快捷栏后饮用忘忧露 | 满饱食度可直接饮用且不触发龙食中毒；消耗 1 瓶留空玻璃瓶；缺失的固有技能立即补回且按当前成长解锁对应等级，额外技能、手动升级等级、原快捷栏槽位与魔力全部完好保留；提示“已补全 1 项新技能”并伴随轻柔音效与青光粒子 |
| 4 | 龙饮用（已是最新） | 紧接着再次饮用一瓶忘忧露 | 正常消耗留空瓶，提示“当前技能列表已是最新”，技能、冷却、魔力与自动禁用状态无异常跳变 |
| 5 | 创造模式饮用 | 创造模式下龙饮用忘忧露 | 技能刷新照常生效，物品数量不减少且不额外塞空玻璃瓶 |
| 6 | 多形态联动 | 饮用补全技能后施放化形技能切到龙娘再切回 | 补全后的新技能随化形同步带入双形态 |
| 7 | 施法中饮用 | 保持灵愈引导，同时喝完忘忧露后松开施法键，分别验证技能数据有变化和已是最新 | 引导与冷却正常收尾。有变化时在收尾后才收到全量同步，无变化时跳过全量同步。 |
