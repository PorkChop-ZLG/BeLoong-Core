# 元素魔源的成长保护与封存名称

2026-12-30 · rev 1 · 化龍 1.4.1fix · 方案 A 已实施并完成[隔离验收](2026-12-30-essence-growth-guard-report.md)

[实施与验收计划](2026-12-30-essence-growth-guard-plan.md) · [既有技能封存设计](2026-10-15-essence-skill-storage-design.md) · [自定义物品总设计](../自定义物品总设计.md)

## 1. 玩家操作

**封存技能的魔源只用于学习。只有未潜行时使用空魔源，才允许龙之生存按当前阶段结算成长。** 十种元素共用同一规则，主副手分别按实际交互栈判断。

| 手中物品 | 普通右键 | 潜行 + 右键 | 默认名称示例 |
|---|---|---|---|
| 空魔源 | 交给龙之生存。当前阶段允许且成长成功时按原规则消耗 | 不学习、不成长、不扣次数 | 暗魔源 |
| 已封存、尚未学会 | 保留物品与技能，沿用现有学习提示 | 龙玩家成功学习一次，返还一件空魔源 | 暗魔源（斩杀） |
| 已封存、已经学会 | 同上 | 提示已学会，原物保留 | 暗魔源（斩杀） |
| 技能注册失效 | 继续保护 | 提示技能不存在，保留组件，允许日后恢复 | 有译名用译名，否则用完整技能 ID |

表中操作以交互到达魔源为前提。原生箱子、村民等已经接管的交互照常处理。人形非龙、技能数据未就绪和授予失败沿用原有拒绝逻辑。创造模式学习后仍保留封存物品。不要改变技能等级计算、法阵、声音、技能同步或其他成长物品。

本次只在核心提供保护与展示。各龙种开放阶段、成长量、次数和正式 `growth_items` 由整合包侧另行配置。未配置的空魔源不产生新效果。建议先更新核心，再启用成长条目。

## 2. 为什么必须提前检查

核对基线为核心 `f2cf367`、Minecraft 1.21.1、龙之生存 2.0.78。设计时开发实例的 76 份 KubeJS 阶段 JSON 没有引用这十种魔源。下述误吃是加入配置后可达的代码路径，尚待隔离服复现。

1. NeoForge 的 [服务端 useItem](../../build/review-src/neoforge-21.1.236/net/minecraft/server/level/ServerPlayerGameMode.java#L306) 和 [客户端预测](../../build/review-src/neoforge-21.1.236/net/minecraft/client/multiplayer/MultiPlayerGameMode.java#L374) 都先发 `RightClickItem`，再调用物品的 `use`。此时单改 [EssenceItem.tryLearn](../../src/main/java/com/zonlong/beloong/item/effect/EssenceItem.java#L235) 已来不及。
2. 龙之生存 [DragonGrowthHandler.onItemUse](../../../开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/handlers/DragonGrowthHandler.java#L49) 先取物品类型。[GrowthItem.canBeUsed](../../../开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/codecs/GrowthItem.java#L15) 只能匹配物品或标签和次数。空魔源与已封存魔源使用同一物品 ID，JSON 无法区分。普通成长分支先增加使用次数，再检查空间与上限，成功后消耗一件。零 tick 条目另走切换自然成长并消耗的分支。只拦最终扣物会漏掉这些副作用。
3. [客户端 startUseItem](../../build/review-src/neoforge-21.1.236/net/minecraft/client/Minecraft.java#L1712) 按手尝试交互。方块或实体的处理返回 PASS 后，客户端还可能发出普通使用包，并继续尝试副手。服务端单个方法直接返回不代表整次点击结束。按住使用键通常每 4 tick 再尝试一次。原魔源三个入口在客户端都返回 PASS，此处需要修正。

## 3. 方案 A 的实现边界

### 3.1 双端共用同一个判断

在 [EssenceItem](../../src/main/java/com/zonlong/beloong/item/effect/EssenceItem.java) 集中判断当前物品是否为该类、是否带 `ModDataComponents.ESSENCE_SKILL`、玩家是否 `isShiftKeyDown()`。仅当是元素魔源且「有封存组件或正在潜行」时阻止成长。使用 `event.getItemStack()`，不能固定读主手。保护不查询技能注册表、不依赖学习资格，也不从名称、光效或 NBT 文本推断。

在已注册的 [MixinDragonGrowthHandler](../../src/main/java/com/zonlong/beloong/mixin/dragonsurvival/MixinDragonGrowthHandler.java) 中，给静态 `onItemUse(PlayerInteractEvent.RightClickItem)` 增加必选 HEAD 注入。命中保护时通过 `CallbackInfo.cancel()` 只让这个监听方法提前返回。不得取消 NeoForge 事件、修改手持栈或自行发成长包。原 `onPlayerUpdate` 自然成长倍率保持不变。空魔源正常使用时继续由龙生选择目标阶段、换算、限制和扣物，不在核心重复实现。

不拆分十个物品 ID，不改变数据组件编码，不做存档迁移。若未来龙生改为原生支持组件条件，再复查该注入是否可移除。

### 3.2 一次学习只处理一件

- 保留 `use`、`useOn`、`interactLivingEntity` 三个入口。已到达封存魔源的交互在客户端使用消费交互且不挥手的结果（如 `CONSUME`），阻止继续回落或尝试副手。该结果不会减少物品数量。客户端不提前授予技能、移除组件或播放庆祝效果。普通右键可复用现有 tooltip 提示，不追加连续刷屏提示。
- 空魔源不抢占正常方块、实体或副手功能。双手分别验证，尤其是封存主手搭配可成长的空副手。保护另一只手靠结束本次交互，不能在服务端仅因另一手有封存魔源便禁用当前手。
- 服务端保留原学习校验与 [clearStoredSkill](../../src/main/java/com/zonlong/beloong/item/effect/EssenceItem.java#L364)。单件原地清组件。多件只拆出一件空魔源，背包满时照旧掉落，余栈仍封存。已学、缺技能、非龙和数据错误不扣物、不清组件、不触发成功冷却。
- 学习成功后由服务端对该元素物品施加 **10 tick** 原版物品冷却，沿用原版同步。公共学习入口也要识别冷却，覆盖实体交互。1.21.1 按物品类型计时，同元素的其他堆叠和另一只手同时受影响，其他元素不受影响。不得覆盖已有更长冷却。此处只防短时连点，持续按住右键且松开潜行超过冷却期后，手中空魔源可以再次正常成长。持续潜行期间始终禁止成长。

### 3.3 名称与成长预览

| 状态 | 简体中文 | 英文 |
|---|---|---|
| 封存前或学习后 | 暗魔源 | Dark Essence |
| 封存 `beloong:execute` | 暗魔源（斩杀） | Dark Essence (Execute) |

在 [getName(ItemStack)](../../src/main/java/com/zonlong/beloong/item/effect/EssenceItem.java#L396) 动态组装。空魔源直接返回现有带元素色的基础名。封存时新增双语格式键 `item.beloong.essence.sealed_name`，中文为 `%1$s（%2$s）`，英文为 `%1$s (%2$s)`。第一参数取父类基础名，第二参数复用 `Translation.Type.ABILITY.wrap(abilityId)` 和原有浅紫技能色，括号跟随元素色。技能缺译时用可翻译组件的 fallback 显示完整 ID。保持原封存说明、技能描述、学习提示及附魔光效。

不回调当前栈的 `getHoverName()`，避免递归。不要将拼好的文本写入物品组件。已有封存物和整摞封存物自动生效，换语言、重封和清空随组件更新。按 [原版名称优先级](../../build/review-src/neoforge-21.1.236/net/minecraft/world/item/ItemStack.java#L758)，铁砧自定义名或显式 `item_name` 继续优先，封存状态仍能从提示与光效识别。

客户端单独在 [GrowthHUD.render](../../../开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/gui/hud/GrowthHUD.java#L46) 处理主手预览。建议只在该方法内部将受保护的主手视作无成长贡献，沿用原有进度差分支。没有待完成成长时不画预览，有既有成长进度时仍显示真实进度。不可无条件取消整个渲染方法。客户端 Mixin 只注册到 `client`，不改通用 `getGrowth`、阶段列表或全局主手读取。

## 4. 放行条件

封存魔源被成长系统消耗、次数变化、自然成长开关被切换、同次学习顺带成长或使用副手、失败时丢失技能、空魔源无法按配置成长、真实成长动画被隐藏、清空后名称残留，任一出现均阻止放行。测试与复现见[配套计划](2026-12-30-essence-growth-guard-plan.md)。
