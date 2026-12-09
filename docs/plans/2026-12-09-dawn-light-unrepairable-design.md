# 黎明曙光：封锁常规修复 + 紫水晶祭坛恢复耐久（设计）

状态：**已实施，待作者实机验收**（2026-12-09；裁决与改动见 §8 rev 1）。
现行状态指针：**以 §10 为准**；§9（rev 2 的代码改法）已被 §10 撤销；§8 是 rev 1 的裁决与实施，§3.1 的第 2 条（铁砧事件）与 §3.2 的选项表已被 §8 取代，§4 的第 1、2 条相应作废；§3.1 末尾的"可选：tooltip"最终由 §10 以**纯语言键**实现。
上游事实：`docs/自定义物品总设计.md:102`（耐久 10、冷却 1200 tick）。

## 1. 目标与已裁定口径

目标：黎明曙光（`beloong:dawn_light`）的耐久**只能**通过灾变（Cataclysm）的紫水晶祭坛恢复，其余常规手段全部无效。

用户已裁定（2026-12-09）：

1. 祭坛产物是**全新物品**（不继承耐久/名字/附魔）；
2. 祭坛只有**一个输入**、**无额外成本**、**5 秒**；
3. **无限使用**是设计目的（不做次数上限）；
4. **接受不可合并**（铁砧同类合并修耐久 = 要挡）；
5. 追加：**高级附魔台（Enchanting Infuser）的"经验换修复"也必须挡住**，且**尽量不为此写专用 mixin**。

## 2. 现状取证

### 2.1 物品本体

`src/main/java/com/zonlong/beloong/item/effect/DawnLightEffect.java:37-42`：`stacksTo(1).durability(10).rarity(EPIC)`；`:73` 每次使用 `hurtAndBreak(1, ...)` ⇒ 满耐久 10 次。
未覆写 `canRepair` ⇒ `Item.java:446` 默认 `true` ⇒ `isRepairable()` 为 true（`Item.java:388-391`）。

### 2.2 五条常规修复途径的现状矩阵

| 途径 | 判据 | 现状 | 能否修曙光 |
|---|---|---|---|
| 铁砧·材料修复 | `AnvilMenu.java:137` → `isValidRepairItem` | `Item.java:374-376` 默认 `false`，曙光未覆写 | ❌ 本来就挡住 |
| 铁砧·同类合并 | `AnvilMenu.java:155-174`，只判 `is(第二件)` + `isDamageableItem` | 生效 | ✅ 每把 +`getMaxDamage()*12/100` = 10×12/100 = **1 点** |
| 工作台 2×2/3×3 | `RepairItemRecipe.java:51-52` → `isRepairable()` | 生效 | ✅ 两把合一把 |
| 砂轮 | `GrindstoneMenu.java:178-190` → `isRepairable()` | 生效 | ✅ 合并且剥附魔 |
| 经验修补（自动回耐久） | `data/minecraft/enchantment/mending.json` 的 `supported_items = #minecraft:enchantable/durability` | 曙光不在该 tag 内 | ❌ 三条附魔入口都过不了：附魔台 `Enchantment.canEnchant`、铁砧 `Item.supportsEnchantment`（`IItemExtension.java:477-479`，默认 `isSupportedItem`）、灌注台同一判据 |
| 高级附魔台·经验修复 | `InfuserMenu.canRepair` → `AllowedRepairItems.canRepair` | 整合包配成 `EVERYTHING` | ✅ 每 25% 一步、2 级/步，可无限修 |

### 2.3 高级附魔台机制（`[高级附魔灌注台] EnchantingInfuser-v21.1.4-1.21.1-NeoForge.jar`，modid `enchantinginfuser`）

- 唯一闸门：`InfuserMenu.canRepair(Player)` = `config.allowRepairing.canRepair(stack)` && `experienceLevel >= getRepairCost()`（创造模式豁免）。
- `AllowedRepairItems.canRepair(stack)` = `!isEmpty && isDamaged && (this==EVERYTHING || (this==TOOLS_AND_ARMOR && (ToolTypeHelper.isTool(stack) || ToolTypeHelper.isArmor(stack))))`。
- 这条链路**不读** `isValidRepairItem` / `isRepairable`，也**没有**物品级或事件级钩子 ⇒ 若要精准拦截而不改它的配置，只能改它的代码。
- `TOOLS_AND_ARMOR` 能否挡住曙光（字节码实测 `fuzs.puzzleslib.api.item.v2.ToolTypeHelper`）：`isTool` = `isMiningTool||isWeapon||isShears||isShield||isFishingRod||isBrush`；`isArmor` = `item instanceof ArmorItem && slot 匹配`。曙光是无行为的纯 `Item` ⇒ 两者都 false ⇒ **能挡住**。
- 整合包实际配置 `D:\BeLoong\.minecraft\versions\BeLoong\config\enchantinginfuser-server.toml`：`[advanced_infuser] allow_repairing = "EVERYTHING"`（该键默认值是 `TOOLS_AND_ARMOR`）、`allow_modifying_enchantments = "ALL"`、`[advanced_infuser.repair] repair_percentage_step = 0.25, repair_step_multiplier = 2.0`；`[normal_infuser] allow_repairing = "NOTHING"`（普通灌注台本就不能修）。

## 3. 方案

### 3.1 模组侧改动（3 处，零 mixin）

1. **构造器追加 `.setNoRepair()`**（`Item.java:480-483`）
   ⇒ `isRepairable()` 变 false ⇒ 工作台修复配方与砂轮一起失效（砂轮在 `isRepairable()==false` 时直接清空输出）。
2. **新增 `AnvilUpdateEvent` 处理器**（建议 `item/effect/DawnLightAnvilHandler`，在 `BeLoongCore.java:142` 附近 `NeoForge.EVENT_BUS.register(...)`）
   —— ⚠️ **本条已被 §8 rev 1 撤销（铁砧不拦截）**，原文仅作历史保留：

```java
@SubscribeEvent
public void onAnvilUpdate(AnvilUpdateEvent event) {
    if (!event.getLeft().is(ModItems.DAWN_LIGHT.get())) return;
    if (event.getRight().isEmpty()) return;   // 纯改名放行
    event.setCanceled(true);                  // 合并 / 任何材料：一律禁止
}
```

   取消是安全的：`AnvilMenu.java:122-125` 在事件被取消后直接 `return`，输出槽与成本保持清空，不会出现"点了没反应但扣经验"。
   附魔书不用单独处理：`Item.supportsEnchantment` 默认要求 `supported_items` 命中（`IItemExtension.java:477-479`），曙光永远附不上。
3. **数据包配方** `src/main/resources/data/beloong/recipe/amethyst_bless/dawn_light_blessing.json`（本仓库目前**没有任何** `recipe/` 目录，这是第一个；1.21.1 用单数 `recipe`）：

```json
{
  "type": "cataclysm:amethyst_bless",
  "ingredient": { "item": "beloong:dawn_light" },
  "result": { "id": "beloong:dawn_light" },
  "time": 500
}
```

   - **5 秒的来历**：`Altar_Of_Amethyst_Block.java:116-121` 的 `getCookingTime` 做二次折算 —— `cookingTime = time>0 ? time : 600; seconds = cookingTime/20; 结果 = (int)(seconds*0.2)*20`。`time=500` → 25 s × 0.2 = 5 → **100 tick**；`time=200` 只有 2 秒（别按字面写 100）。
   - **产物是全新物品**：`AltarOfAmethystRecipe#assemble` 返回 `this.result.copy()`（对整合包实际 3.33 jar 做过 javap），不读输入 ⇒ 满耐久、无自定义名、无附魔，正好符合裁定 1。
   - **单输入**：`AltarOfAmethyst_Block_Entity.java:120-128` 的 `new ItemStackHandler()` 默认 1 格；`cookAndOutputItems`（`:53-58`）取走 1 个后 `assemble` ⇒ 无法再塞第二种材料，与"单输入、无成本"一致。
   - **产物落点**：由 `Containers.dropItemStack` 掉在祭坛旁，不直接进背包 —— 验收按"地上捡"判。

可选（不影响功能）：tooltip 追加一行"无法用常规手段修复"，需 `zh_cn` / `en_us` 同步新增键。

### 3.2 高级附魔台：三个选项

| 选项 | 做法 | 代价 |
|---|---|---|
| **A（推荐）** | 整合包侧把那行改成 `allow_repairing = "TOOLS_AND_ARMOR"` | **零代码、零 mixin**；但粒度是全局的：高级附魔台从此不能再修**任何**非工具/非护甲的可损物品（盾、curios、其它模组的非装备类）。属整合包侧文件，按约定我不改，需你授权或自行改。 |
| B | 3 行 mixin：`InfuserMenu#canRepair` 的 HEAD 取消（`@Pseudo` + `require = 0`；同时补齐 Gradle `compileOnly` + `neoforge.mods.toml` 的 `type="optional"` 声明） | 精准只挡曙光；但正是你不想要的"专用 mixin"，且是三段式维护面（Gradle / toml / 注解），目标类一改名就静默失效。 |
| C | 在 `ModConfigEvent.Loading` 里把别的模组的配置值强制改成 `TOOLS_AND_ARMOR` | 零 mixin，但**静默改写别人的配置**、配置界面显示与实际不一致 ⇒ 不推荐。 |

选 A 时：本设计只留这行记录与代价，不落任何代码；选 B 时：按 `§四、Mixin 规范` 放 `mixin/enchantinginfuser/` 并进 `beloong.mixins.json`。

### 3.3 明确不做

- 不为祭坛写 mixin（本需求完全落在数据面 + 原版事件）。
- 不加祭坛材料成本、不保留输入组件、不加任何配置项（默认生效）。
- 不动 `durability(10)` 与 `COOLDOWN_TICKS = 1200`。

## 4. 行为矩阵（验收清单）

1. 两把曙光进铁砧 → 输出槽空、按钮灰（合并被挡）。
2. 单把曙光 + 只改名 → 仍可改名（若希望连改名也禁，把判据改成"左槽是曙光即取消"）。
3. 曙光 + 任意材料 → 无输出（本就没有 repair item）。
4. 工作台放两把 → 无输出；砂轮放两把 → 无输出。
5. 高级附魔台放曙光 → 修复按钮不可用（A 或 B 之后）。
6. 紫水晶祭坛放 1 把 9/10 的曙光 → **5 秒**后被替换成 1 把 10/10 的新曙光（掉在祭坛旁）；放满耐久的 → 看起来"没变"，实际已换成新物品（名字/附魔丢失，已接受）。
7. 祭坛放非曙光物品 → 无反应（`getRecipeFor` 返回空）。
8. 曙光先改名、再进祭坛 → 名字丢失（产物全新的必然结果，已接受）。

## 5. 风险 / 升级必查项

- `Altar_Of_Amethyst_Block.getCookingTime` 里的 **0.2 系数**是 Cataclysm 内部实现：升级灾变后必须复核 `time → tick` 折算，否则"5 秒"会漂。
- `cataclysm:amethyst_bless` 的配方字段（`ingredient` / `result` / `time`，`result` 用 `{id:...}` 的 `ItemStack.CODEC` 写法）已在 3.33 上核对；升级后复核一次。
- 铁砧注入点 `AnvilMenu.java:122-125` 与 `AnvilUpdateEvent` 的 getter 名跟随 NeoForge 平台版本（dev 21.1.236 / 实机 21.1.248 都成立）。
- 若选 A：整合包重建配置时 `allow_repairing` 会回到默认 `TOOLS_AND_ARMOR` —— 正好是我们要的值，反而安全。

## 6. 未验证

- 只审计了"修复"链，**没有逐个体检其它模组的修理途径**（如各类"修理台/铁匠铺"）。本包 `mods/` 里确认**没有 Apotheosis**（灌注台配置注释里那条 50 书架是它的样板文字，不代表已安装）。
- 祭坛方块被破坏 / 区块卸载时输入物的掉落行为（`dropContents`）未读。
- `AnvilUpdateEvent` 的 `getName` 在纯改名时的取值未单独取证（按 `AnvilMenu` 的 `itemName` 传入，行为已在实机验证清单第 2 条覆盖）。

## 7. 待裁定

~~1. 高级附魔台走 **A（改整合包配置，推荐）** 还是 **B（3 行 mixin）**？~~
~~2. 铁砧**纯改名**保留（推荐）还是连改名一起禁？~~

以上两项已裁定，见 §8。

## 8. 修订 rev 1（2026-12-09）：裁决与实施

### 8.1 裁决（用户，2026-12-09）

1. 高级附魔台走 **A**：在**整合包侧**把 `[advanced_infuser] allow_repairing` 改成 `"TOOLS_AND_ARMOR"`（本仓库不改整合包文件）。
2. **铁砧不拦截**：删掉 §3.1 第 2 条的 `AnvilUpdateEvent` 处理器，简化代码。

### 8.2 对前文的取代

- §3.1 第 2 条（AnvilUpdateEvent）**撤销**：不新增 handler，也不在 `BeLoongCore` 注册游戏总线监听。
- §3.2 的三选项表**结论已定为 A**；B（mixin）与 C（改写他人配置）不再考虑。
- §4 的第 1、2 条（铁砧验收）作废，替换见 §8.5；第 3 条保留（材料修复本来就 `isValidRepairItem == false`）。

### 8.3 实际改动（3 处）

1. `src/main/java/com/zonlong/beloong/item/effect/DawnLightEffect.java:37-44`：构造器追加 `.setNoRepair()`（附中文注释指明唯一恢复途径）。
2. 新增 `src/main/resources/data/beloong/recipe/amethyst_bless/dawn_light_blessing.json`（`time: 500` ⇒ 5 秒）。
3. 文档：本文件 §8；`docs/自定义物品总设计.md:102` 的曙光行补"不可修复 / 祭坛恢复"。

### 8.4 已知取舍（必须记住）

- **铁砧同类合并仍能修**：两把 9/10 的曙光进铁砧 → 一把 10/10（`AnvilMenu.java:161-175`，耗 2 级）。不拦截的**前提是整合包只发行一把**——本仓库里没有任何 loot / advancement 发放曙光（`grep dawn_light` 只命中 lang/model），来源在整合包侧，因此"是否唯一"无法从仓库验证。**若日后可重复获得，这条就是实际可用的修复途径**，届时按 §3.1 第 2 条原文补回事件即可。
- 工作台 / 砂轮这两条同样需要两把，且已被 `setNoRepair()` 关掉。
- 高级附魔台这一侧**完全依赖整合包配置**：仓库代码不保证它。若 `allow_repairing` 被改回 `EVERYTHING`，"不可修复"即破功；整合包侧验收时把这条一起勾掉。

### 8.5 验收补丁（替代 §4 第 1/2 条）

1'. 单把 9/10 曙光 + 任意材料进铁砧 → 无输出。
2'. 两把 9/10 曙光进铁砧 → **可以**合成满耐久（rev 1 明确接受）。
3'. 高级附魔台：改配置后放 9/10 曙光 → 修复按钮灰；放钻石镐 → 仍可修（证明只掉了非工具/非护甲这一类）。

## 9. 修订 rev 2（2026-12-09）：tooltip 追加"祭坛可充能"一行

用户裁定（m02078，历史记录）：在曙光的 tooltip 里用 `\n` 换行追加「可以使用紫水晶祭坛重新充能。」，直接写。

- 实现：`src/main/java/com/zonlong/beloong/item/effect/DawnLightEffect.java` 的 `appendHoverText` 由单个 `Component.translatable("item.beloong.dawn_light.tooltip")` 改为
  `Component.translatable("item.beloong.dawn_light.tooltip").append("\n").append(Component.translatable("item.beloong.dawn_light.recharge")).withStyle(ChatFormatting.GRAY)`。
  `withStyle` 加在链尾，换行后的新行继承同一 `GRAY` 样式。
- 新增语言键 `item.beloong.dawn_light.recharge`：zh `可以使用紫水晶祭坛重新充能。` / en `Can be recharged at an Amethyst Altar.`，按文件既有字母序插在 `.no_boss` 与 `.tooltip` 之间（`zh_cn.json:322`、`en_us.json:322`）。
- `\n` 有效性取证：`Font.split` 走 `StringSplitter.LineBreakFinder.accept`，其 `case 10: return this.finishIteration(...)`（`build/review-src/neoforge-21.1.236/net/minecraft/client/StringSplitter.java:386-387`）⇒ 换行符被当作真实换行处理，不会渲染成字面字符。
- 这与 §3.1 末尾"可选：tooltip 追加一行"是同一件事，文字以用户给定的这句为准（不再写"无法用常规手段修复"）。
- 状态：已实施；`python tools\check_lang_parity.py` 通过（398 键，中英一致），`build` 成功、0 警告。

## 10. 修订 rev 3（2026-12-09）：tooltip 只改语言键，撤销 rev 2 的代码改动

用户裁定（m02140，历史记录）：「单纯在原有的键里面改 tooltip，原有的内容后面加 `\n` 换行即可，不需要改代码。」

- **撤销** §9 的代码改动：`DawnLightEffect.appendHoverText` 恢复原样（单个 `Component.translatable("item.beloong.dawn_light.tooltip")` + `withStyle(GRAY)`）；**删除**键 `item.beloong.dawn_light.recharge`（`zh_cn.json` / `en_us.json` 都删，键数回到 397）。
- **实际做法**：在既有键 `item.beloong.dawn_light.tooltip` 的值里直接写换行转义——
  - zh：`代表希望的曙光，使用后可直接对逆卡巴拉Boss造成伤害。\n可以使用紫水晶祭坛重新充能。`
  - en：`Dawn of hope. Use to directly damage FDBosses bosses.\nCan be recharged at an Amethyst Altar.`
- 之所以行得通：`Component.translatable` 在客户端解析时会把 JSON 里的 `\n` 解成真正的 LF，而 tooltip 渲染走 `Font.split` → `StringSplitter.LineBreakFinder.accept` 的 `case 10: return this.finishIteration(...)`（`StringSplitter.java:386-387`）⇒ 换行生效、整行仍是同一个组件样式。
- 没有 Java 侧改动 ⇒ 本文件 §9 的"新增键 + 组件拼接"方案**作废**，§8.3 的 3 处改动不受影响。
- 取证：`check_lang_parity.py` 397 键通过；`build` 13s、退出码 0、警告 0 条；jar 内只剩 3 个 `dawn_light.*` 键且 tooltip 值含 `\n`。

## 11. 修订 rev 4（2026-12-09）：tooltip 改为两个独立条目，§10 的机制解释作废

用户裁定（m02333，历史记录）：「允许你改代码，通过两行tooltip来实现」。

- **推翻 §10 的机制结论**：rev 3 断言"tooltip 渲染走 `Font.split` ⇒ 单个 Component 里的 `\n` 一定生效"，这是错的。
  `Font.split` 只在**提示框放不下、需要折行**时才会被调用：
  `ClientHooks#gatherTooltipComponentsFromElements`（`build/review-src/neoforge-21.1.236/net/neoforged/neoforge/client/ClientHooks.java:836-868`）
  只在 `needsWrap == true`（左右都放不下，或事件 `RenderTooltipEvent.GatherComponents#setMaxWidth` 强改）时才走
  `splitLine` → `font.split`；否则走 `:864-868` 的 `ClientTooltipComponent.create(text.getVisualOrderText())`，
  **文本不切分**，`\n` 渲染成零宽字符（即"看起来没换行"）。
- 因此 rev 3 的"只改语言键、值里写 `\n`"在**宽屏 + 小 GUI 缩放**下会失效；dev 侧能换行只是因为窗口窄、`needsWrap` 常为 true。
  这不是 ModernFix / ModernUI / TooltipOverhaul 造成的：ModernUI 的 tooltip mixin 只有 accessor，`MixinStringSplitter` 只改 `getWordPosition`、
  `MixinLanguage.getVisualOrder` 保持元素数；TooltipOverhaul 走 `TooltipPlatform#gatherTooltipComponents` 的默认实现（原样返回列表），不改行结构。
- **实际做法**（rev 4）：
  - `DawnLightEffect#appendHoverText` 加两条独立条目：`item.beloong.dawn_light.tooltip` 与 `item.beloong.dawn_light.recharge`，
    各自 `withStyle(ChatFormatting.GRAY)`；每条各自成为一个 `ClientTooltipComponent`，与窗口宽度无关地各占一行。
  - 重新新增语言键 `item.beloong.dawn_light.recharge`（zh `§6可以使用§d紫水晶祭坛§6重新充能。` / en `§6Can be recharged at an§d Amethyst Altar§6.`），
    插在 `.no_boss` 与 `.tooltip` 之间（`zh_cn.json:322`、`en_us.json:322`）；`.tooltip` 的值去掉 `\n` 及其后的句子（`:323`）。
- 取证：`check_lang_parity.py` 通过（398 键、中英一致）；`build --rerun-tasks --no-build-cache --offline` = BUILD SUCCESSFUL（17s，5 tasks executed）；
  `compileJava --rerun-tasks` 警告 **0** 条；jar 内 `DawnLightEffect#appendHoverText` 字节码为两次 `List.add`（`#223 tooltip`、`#241 recharge`）。
- 状态：已实施，待作者在整合包实机确认两行显示。
