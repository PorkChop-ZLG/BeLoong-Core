# 传奇怪物 2.2.4 装备兼容修复设计

2026-12-28 · 现行 rev 3 · **已实施并完成本地分项验证** · 化龙核心 `master`，代码基线 `9235c35`。配套[实施与验收计划](2026-12-28-legendary-monsters-equipment-plan.md)。

本轮处理[整合包排查会话](thread://01a2a27c-f27e-7833-b38f-f2b6fec89454?hostId=local)中已复现的 **7 类机制缺陷、9 件装备**。另有两处说明需要在整合包修正，尖刺之盾同时涉及机制和说明，合计 10 件。下表数值来自修复前的本地隔离服。双人为两名服务端模拟玩家，尚无真人联机结论。

| 编号 | 装备及物品 ID，命名空间均为 `legendary_monsters` | 复现依据 | 修复目标 |
|---|---|---|---|
| G1 | 大气之靴 `atmospheric_boots` | 白板靴对 97 项附魔均报 15 级。生命 62 时得到 139.5 点真实护盾，1106.96 时显示 2490.7 | 单项查询回到真实等级，保留正常附魔、加血、真实附魔移速与摔落减伤 |
| G2 | 灵魂巨剑 `soul_great_sword` | 单人第 3 刻进入冷却。A 用 2 刻后 B 第 1 刻就冷却，A 计数归零 | 每次使用独立计时、弹反和瞄准 |
| G3 | 凋零之镰 `withered_scythe` | B 开始使用，A 朝向从 (12°, 4°) 变成 B 的 (129°, 38°) | 各自锁定起始角、倒计时和地面状态 |
| G4 | 湮灭者护腿 `annihilator_leggings` | 真实攻击各 240 次。地面 0 次范围伤害，下落暴击 120 次，疾跑下落 0 次暴击却触发 125 次 | 采用本击最终暴击结果，在原受伤回调抽取一次 25%，完全格挡或弹反仍可触发 |
| G5 | 雷霆之钺 `axe_of_lightning` | 主手持钺依次受雷击、普通、普通伤害，掉血 8、0、8 | 改为 0、8、8，维持主手限制 |
| G6a | 霜冻之盾 `frostbitten_shield` | 原版盾主挡、副手霜冻盾，冻结 12/12。举霜冻盾背击仍冻结 32/32 | 仅实际用霜冻盾挡下伤害才冻结 |
| G6b | 潜影之盾 `shulker_shield` | 原版盾主挡、副手潜影盾，漂浮 8/12。举潜影盾背击仍漂浮 22/32 | 同一判据，保留 60% 漂浮 |
| G6c | 尖刺之盾 `spiky_shield` | 已检查使用中的盾，背击仍反伤 18/32。正背合计 64 次均未流血 | 成功格挡才抽取反伤。流血只纠正文案 |
| G7 | 紫颂面具 `chorus_mask` | 正确装备后紫颂侵染仍存在，其余四件免疫装备的对照正常 | 戴上清已有侵染，佩戴时阻止新增，脱下恢复 |
| T1 | 湮灭者胸甲 `annihilator_chestplate` | 触发后采到无敌剩余 79 刻，说明写 3 秒 | 保留原 80 刻，文案改 4 秒，含恰好半血 |
| T2 | 尖刺之盾，见 G6c | 简繁中文出现 `§7750%` 和流血，实际是概率反伤 | 简繁中文写明 50% 反伤和伤害公式 |

**明确排除**　金锻斧枪、巨寒之霜、虚空之剑、锋锐悍斧的倍率配置引用，以及 16 类武器攻速修饰符归属问题全部暂缓。保留 `kubejs/startup_scripts/weapons.js:252–277`、`armors.js:214–222` 与传奇怪物配置。既有选敌、投射物、击退修复作为回归对照。此次不调整平衡、不改第三方 JAR、冰焰龙附属、龙之生存或 HUD，不加配置、网络包、存档字段或新依赖。

## 一、依据与方案选择

- [构建依赖](../../build.gradle#L236)已经用 `compileOnly` 和 `localRuntime` 引入 `curse.maven:legendary-monsters-944035:9301784`。本机 Maven 缓存、整合包与 `D:\Minecraft\BeLoong-Server\mods` 中的传奇怪物 2.2.4 三份文件 SHA-256 均为 `5A659453D7F439F36A1CDF0CB74EB29CFA98D2B6C693424157E2B67ECB16E136`。JAR 内 `META-INF/neoforge.mods.toml:7` 自报 `1.21.1`，沿用[可选清单](../../src/main/templates/META-INF/neoforge.mods.toml#L219)，不可用 `[2.2.4,)` 限版。
- 辅助参考 `D:\Minecraft\开源模组参考文件\Legendary-Monsters-1.21.1-NeoForge` 的 `f412a3e`，`gradle.properties:35` 标为 2.1.15，`src/main/java/net/miauczel/legendary_monsters/item/custom/AtmosphericBootsItem.java:15–33` 缺少发行版的错误覆盖。**下文第三方行号均取自 9301784 的 `javap -p -c -l` 行号表**。类名相对 `net.miauczel.legendary_monsters`，未写包的物品类位于 `item.custom`。
- NeoForge 行号使用核心 `build/review-src/neoforge-21.1.236/net/` 下的源码。另查了开发 merged JAR 与独立服 `libraries/net/neoforged/neoforge/21.1.268/` 的 server、universal JAR。两版主击、格挡调用顺序一致，最终仍须验证其他模组变换后的运行类。
- 本机旧证据均在核心 `build/reports/`，可能被构建清理。`atmospheric-boots-20261228/standard.log:5–20,27–28,35–36`、`noArmor.log:13` 记录护盾与真附魔。`lm-gear-20261228/equipment.log:1–29` 记录交叉查询、免疫、雷击、混持和双人结果，`combat.log:26–40` 记录单人、正背面及实际攻击。重测须重新产生证据，不用旧日志判通过。

| 路径 | 做法与取舍 | 风险与工作量 |
|---|---|---|
| **推荐 A，按机制分开注入** | 单项附魔、雷击与武器字段在传奇怪物侧修正。主击暴击结果传给原护腿回调，三盾反击移到成功格挡处。面具在效果入口和效果更新前处理。复用原单人技能和盾牌效果 | 中等，须验证护腿时序、三盾早期触发已关且新结算命中。涉及 7 组机制、1 组语言和共用验证 |
| B，只在传奇怪物受伤回调重算 | 在 `LegendaryMonsters`、`event.ForgeEvents` 及两盾回调里重算朝向、下落和攻击冷却。少两个游戏调用点，其余物品和语言工作相同 | 高，拿不到后续格挡结果，重算会遗漏其他模组修改的暴击、取消和部分格挡。无法通过 G4、G6 的反例 |

### 公共约束

1. 沿用 `src/main/java/com/zonlong/beloong/` 下 `mixin/legendarymonsters/`、`mixin/minecraft/` 与 `compat/legendarymonsters/`。在 [beloong.mixins.json](../../src/main/resources/beloong.mixins.json#L61) 的公共 `mixins` 登记。目标、注入器、具名成员及调用点显式 `remap = false`。第三方可选目标加 `@Pseudo`、`require = 0`，只匹配实际声明类和完整描述符。原版目标保持项目默认必需匹配。
2. 游戏类上的注入只持有原版、NeoForge 与核心类型。未装传奇怪物时直接走原逻辑，避免在字段类型、方法签名、静态初始化和事件扫描中解析可选类。需要调用第三方类时，先判模组存在和对应装备，再进独立兼容类。公共端不得引用客户端类。服务端决定伤害、效果与冷却，客户端保留原有使用预测及展示。
3. 护腿只替换局部判据，只有三盾反击延后。禁止整体取消 `LivingIncomingDamageEvent` 或重发伪造事件。三盾关闭旧触发与新结算配对交付，若变换后只命中一边或调用次数不符，整组不通过。上游更新先查实际 JAR，已修复的单项删掉对应补丁和注册。

## 二、物品自身的查询与伤害来源

**G1**　`AtmosphericBootsItem.getEnchantmentLevel(ItemStack, Holder):47` 固定返回 15。只替换该方法的返回值，按 `neoforged/neoforge/common/extensions/IItemExtension.java:493–496` 读取 `stack.getTagEnchantments().getLevel(enchantment)`。外层 `IItemStackExtension.java:162–165` 仍派发单项附魔事件一次。禁止在覆盖方法里回调 `stack.getEnchantmentLevel` 造成递归，也不统一返回 0、剥离附魔或改 `getEnchantmentValue:37` 的正常附魔能力 15。

冰焰龙 1.9.0 按最大生命 × 0.15 × 共鸣总等级计算容量。无技能且没有其他共鸣时，白板靴贡献应为 0，有共鸣 I 且最大生命 62 时为 9.3。旧值 2490.7 是可吸收伤害的护盾。保留盔甲脚本的 +42 生命、真实霜火流动 I 的 +20% 移速及摔落伤害 ×0.5。已穿戴旧装备也要在正常重算后消除虚高容量，不直接清空其他来源的盾。

**G5**　只包裹 `LegendaryMonsters.onLivingHurt(LivingIncomingDamageEvent):79–83` 中唯一的 `LivingEntity.getLastDamageSource()`，改取本次 `event.getSource()`。保留原主手、玩家、`DamageTypes.LIGHTNING_BOLT` 和将本次伤害量置零的逻辑。不得取消整个方法，尤其要保留同方法 88–104 行的大气之靴摔落减伤和抗爆头盔爆炸伤害 ×0.65。不扩大到起火后的持续伤害、其他雷系魔法或副手。

## 三、两种武器按一次使用隔离

**生命周期。** 在 `minecraft/world/entity/LivingEntity.java:3192–3205`，`startUsingItem` 通过使用事件、写入 `useItem` 和 `useItemRemaining` 后才为这两种武器建立状态。通过持有者的 `@Unique` 可空字段保存，关联当前使用手、武器和本次使用。普通物品不分配状态。客户端和服务端各自随实体存活，禁止静态 UUID 表、按物品单例存储、每刻写物品组件或临时把数据换回共享字段。

- `updatingUsingItem:3137–3148` 允许合法续用并更新栈引用。沿用游戏对连续使用的判定，不能因为同步替换了等价栈就重置。真正停用、换手或重新开始不得沿用旧状态。重复调用 `use` 被拒时不覆盖已有会话，启动被取消时不写初始角。
- `releaseUsingItem:3303–3316` 先让原释放逻辑消费状态，`stopUsingItem:3318–3329` 收尾，包括自动停用与取消释放。客户端同步标志直接清空使用物的路径见 `onSyncedDataUpdated:3214–3223`，也要结束会话。同步开始时不得覆盖本地已初始化的角度。死亡、退出、重生、跨维和切形态后不能继承已结束的动作。同实体跨维若原动作已中断，清掉旧状态。缺失会话时不读共享字段、不让未开始的动作弹反或冲刺。
- 以字段的声明类、名称、类型和 GETFIELD / PUTFIELD 匹配，用带方法参数的字段包装取得当前使用者。保留构造器默认写入，只改运行期访问。核查变换后所有有行为影响的读写，避免遗漏同一个字段在条件判断、递增和复位处的多次访问。

**G2 灵魂巨剑。** `SoulGreatSwordItem.onUseTick:111–139`、`releaseUsing:158–177` 的 `timeUsed`、`parrySucced` 必须与 `event.ForgeEvents.onLivingHurt:196–214` 的读取和回写使用同一状态。受击回调以**受击者**当前使用的剑为准。保留 `PARRY_IN_PROGRESS` 重入保护、原反击与治疗、绕甲例外及 `config/legendary_monsters-common.toml:3` 的 `Allow Soul Great Sword Parry Ability`。普通使用第 3 刻自动收招，未成功和成功的冷却分别为 20、70 刻。

潜行满 20 刻释放 6 枚匕首、冷却 120 刻。`calculateEndPos:182–190` 写 `endPosX/Y/Z`，`spreadDaggers:208` 和 `raytraceEntities:238–240` 随后读它们，按同一使用者隔离。`raytraceEntities:233–244` 的 `collidePosX/Y/Z`、`blockSide` 作为本次射线临时值，不能影响其他调用。瞄准串用是本次从字节码识别的风险，仍要实测，不能把旧计时测试当作匕首测试。

**G3 凋零之镰。** `WitheredScytheItem.use:81–91`、`onUseTick:162–225`、`releaseUsing:138–147` 的 `initialYRot`、`initialXRot`、`aTime`、`hasStartedOnGround` 成组隔离。成功开始且未冷却时从本人的角度和 20 刻起算，地面标记初始为假，倒计时到 2 时沿用原判定。完整冲刺 / 提前释放保持原 75 / 120 刻冷却分支。原推力、命中伤害、击飞和凋零不变。`inventoryTick:123` 的 `g` 在本版只写不读，不拿它当计时器。

## 四、护腿按暴击触发，盾牌按成功格挡触发

### G4 湮灭者护腿

**用户裁定，2026-12-28**　按传奇怪物原结算时机处理。玩家穿着护腿，主击判定为暴击并进入原护腿分支时，即可抽取一次 25%。即使这一击被完全格挡、被弹反、最终不掉血或 `hurt` 返回失败，仍可造成范围伤害。护腿和盾牌独立判定，同一击允许两个效果同时发生。

`event.ForgeEvents.onLivingHurt:244–250` 以 `fallDistance > 0` 和 `getAttackStrengthScale(0.5F) >= 1` 猜测暴击，且 `nextInt() * 100 < 25` 使用带符号整数乘法。只替换这三个判据，保留原分支和副作用。

1. 在 `minecraft/world/entity/player/Player.java:1263–1290` 的 `attack(Entity)` 包裹主目标 `Entity.hurt(DamageSource,float)Z`。通过类型唯一的 `@Local CriticalHitEvent` 取最终 `isCriticalHit()`，不用局部变量槽号、原版初值、暴击倍率或上一次事件。开发和独立服字节码的主击偏移均为 527，横扫为 864 的 `LivingEntity.hurt`，偏移只用于复核。
2. 在服务端进入主目标 `hurt` **之前**，通过玩家上的 `@Unique` 临时字段保存本击目标、确切 `DamageSource` 实例及最终暴击结果。事件中的玩家和目标必须与实际调用一致。原方法只调用一次，原样返回。状态仅在该次调用内可见，嵌套主击先保存外层状态，非暴击也要遮蔽外层，`finally` 恢复或清空。禁止用最近一次暴击、全局标记、每刻限一次或下一刻清理。没有进入原回调的攻击不补发事件。
3. 在 `ForgeEvents.onLivingHurt` 内，以唯一的 `GETSTATIC EquipmentSlot.LEGS` 到方法末尾为切片，保留 245–248 行排除湮灭来源和核对实际腿槽的条件。249 行读取 `Player.fallDistance:F` 处校验攻击者、目标及来源引用，并且本击只能消费一次。仅在匹配且暴击时让本处大于零的比较成立。使紧随其后的 `getAttackStrengthScale(0.5F)` 在该分支通过，避免再次否决已成立的暴击。只改变这两条指令的局部结果，不改玩家真实落距或攻击冷却。
4. 250 行将无参 `RandomSource.nextInt()` 改为同一随机源的 `nextInt(100)`，并将**本切片内唯一**的整数乘数 100 改为 1，保留阈值 25。实际比较为 0–99 中的 0–24 成功，无溢出。两处必须配对命中，核对变换类并用确定性边界验证。
5. 186–236 行的巨剑弹反可以先在同一个回调内 `setCanceled(true)`，随后仍到达护腿分支，不能新增取消标记、格挡量或生命差检查。保留 251–280 行原特效与伤害，以攻击者所在方块的 `AABB.inflate(3)` 查找生物，排除攻击者和主目标，使用 `ModDamageTypes.ANNIHILATION`、攻击者归属和攻击伤害属性的一半。横扫、投射物、反伤和范围伤害本身均不能借用本击暴击。

### G6 三面盾牌

`minecraft/world/entity/LivingEntity.java:1152–1176` 先发 `LivingIncomingDamageEvent`，之后才计算朝向、穿盾等条件并派发 `LivingShieldBlockEvent`，最后写入 `DamageContainer`。只检查 `isBlocking()`、双手持有、伤害归零或提前重算朝向，都不能证明此次真正挡住了伤害。

1. 仅让 `FrostbittenShieldHurtEvent.onEntityAttacked:27–30`、`ShulkerShieldHurtEvent.onEntityAttacked:24–27` 及 `event.ForgeEvents.spikyShieldEvent:154–171` 三个旧监听方法提前返回。取消的是各自的回调执行，不设置受伤事件的取消标记。保留两个 `execute(Entity,Entity)` 公开入口。
2. 在 `LivingEntity.hurt` 对 `DamageContainer.setBlockedDamage(LivingShieldBlockEvent)` 做一次局部包装。记录当前实际使用的盾，调用原操作一次，趁耐久扣减或破盾前检查事件未取消、最终 `getBlocked()` 为真、`container.getBlockedDamage() > 0`、仍在使用并格挡。服务端按 `getUseItem()` 只选一个对应效果。允许真实部分格挡。不要在结算后读取 `event.getBlockedDamage()` 代替容器的已挡值，前者按剩余伤害取最小值，满挡可能读到 0。参见 `neoforged/neoforge/common/damagesource/DamageContainer.java:154–159` 和 `neoforged/neoforge/event/entity/living/LivingShieldBlockEvent.java:65`。
3. 保持原版命中、耐久和击退流程，保留其他模组对格挡结果的修改。三盾沿用各自的攻击来源语义。无合格攻击者则直接跳过。尖刺反伤不可互相递归，防护只覆盖本次嵌套反伤并在异常时复位，不吞掉独立的荆棘来源。

| 实际用盾 | 反击对象和效果 | 发行版依据 |
|---|---|---|
| 霜冻 | `source.getEntity()` 为生物。调用 `execute(持盾者, 攻击者)`，冻结 60 刻，放大器 0 | `FrostbittenShieldHurtEvent:28–45` |
| 潜影 | 同样使用责任生物，调用本盾 `execute`，60% 漂浮 40 刻，放大器 1 | `ShulkerShieldHurtEvent:25–44` |
| 尖刺 | 仅 `source.getDirectEntity()` 为生物且有攻击伤害属性。用有界抽样 50%，以持盾者为来源造成 `THORNS`，数值为 5 + 对方攻击伤害属性 × 25% | `ForgeEvents:155–166` 中 `nextInt() * 100 > 50` 有溢出风险，采用英文说明的 50%。不施加流血，不把投射物射手当直接攻击者 |

## 五、G7 紫颂面具

`ChorusHelmetItem:41–43,55–59` 读取脚槽索引 0，要求错误的 `ModArmorItem` 类型，还直接比较物品和 `Supplier`。移除函数没有进入佩戴流程。物品实际继承 `ArmorItem`，修这个未调用的函数不能完成免疫。

- 在服务端仅对头槽实际为 `legendary_monsters:chorus_mask` 的玩家和 `legendary_monsters:chorus_infection` 生效。用 `MobEffectEvent.Applicable` 设 `DO_NOT_APPLY`，覆盖普通施加、刷新和 `forceAddEffect` 的正常检查入口。检查 `LivingEntity.java:970–1017` 和 `neoforged/neoforge/common/CommonHooks.java:1548–1551`。
- `PlayerTickEvent.Pre` 在效果迭代前通过正常 `removeEffect` 清掉佩戴前已有或读档带入的侵染。给 `effect.custom.ChorusInfection.applyEffectTick:14–19` 加局部 Mixin 防护，佩戴时跳过该次副作用，覆盖同刻换装和其他监听器阻止移除等边界。`ChorusInfectionHurt.execute:23–25` 可能造成魔法伤害和传送。不要在 `tickEffects` 迭代中直接改集合，也不要拦截通用伤害或传送。
- 摘下后允许再次感染。背包、手持、脚槽、其他头盔和其他状态不受影响。事件判定只用注册键或延迟解析，不让可选类进入公共订阅者签名。

## 六、整合包文案

唯一改动位置为 `D:\BeLoong\.minecraft\versions\BeLoong\kubejs\assets\legendary_monsters\lang\`。均为 `item.legendary_monsters.` 下的现有键。保留颜色码、行数和未涉及文本，按键局部修改。核心不附带语言覆盖。

**T1**　`item.custom.customArmor.armorItem.AnnihilatorArmorItem:65,149–156,199–202` 在生命不高于一半且冷却就绪时触发，冷却 20 秒，`UNBREAKABLE` 为 4 秒。只改 `annihilator_chestplate1`，不缩短技能。整合包采用以下四语。

| 文件与当前行号 | 拟用说明 |
|---|---|
| `zh_cn.json:648` | 生命值降至一半或更低时，湮灭之力在你周围爆发，使你无敌 4 秒。 |
| `zh_tw.json:456` | 生命值降至一半或更低時，湮滅之力在你周圍爆發，使你無敵 4 秒。 |
| `en_us.json:648` | At half health or less, an Annihilation Supernova erupts around you and makes you invulnerable for 4 seconds. |
| `vi_vn.json:456` | Khi máu còn một nửa hoặc ít hơn, một Siêu Tân Tinh Hủy Diệt bùng nổ quanh bạn và khiến bạn bất tử trong 4 giây. |

**T2**　`SpikyShieldItem.appendHoverText:25–28` 连续输出四行。只改简繁中文前两行，保留第 3 行伤害公式、第 4 行触发提示和英文、越南语现有反伤说明。每行必须能独立显示，不能留空行。物品的 `Component.translatable` 未传格式参数，沿用本文件普通百分号并在游戏核验显示。

| 文件 | `spiky_shield1` | `spiky_shield2` |
|---|---|---|
| `zh_cn.json:443–444` | `§6特殊能力: §7成功格挡近战攻击时` | `§7有50%概率对攻击者造成反伤` |
| `zh_tw.json:329–330` | `§6特殊能力: §7成功格擋近戰攻擊時` | `§7有50%機率對攻擊者造成反傷` |

## 七、交付与升级边界

- 机制按双端兼容设计。仅替换服务器核心不能保证旧客户端的附魔提示、冲刺预测或语言显示正确。验证时分别记录开发客户端、隔离服、隔离整合包以及是否实际联机。不得从编译、菜单启动或模拟玩家推断真人验收。
- 升级必查武器全部运行期字段及外部访问、使用同步与停用分支、`ForgeEvents` 中护腿和弹反的分界、主击与横扫调用的声明类、`CriticalHitEvent` 局部变量、格挡容器写入顺序、三盾旧订阅和公开入口、面具效果注册键及四语资源优先级。可选 Mixin 允许零匹配，在目标版本测试中零匹配仍视为失败。
- 本轮已按用户批准的方案实施。实测结果和未覆盖项见配套计划。未经另行安排不提交 Git、不替换正式实例或发布。

## 修订 rev 2 · 2026-12-28

用户裁定保留护腿原结算时机，确保被完全格挡或弹反的暴击仍有 25% 概率触发。现行第四节 G4 和计划中的 G4、G6 联合用例取代初稿“等主击返回成功后再触发”的建议。三盾仍要求成功格挡。

## 修订 rev 3 · 2026-12-28

用户批准实施并要求本地验证。实施人依据 A、B 实测更正第二节 G1 和实施计划第四节的白板移速前提。A 唯一的加速修饰符为 `frostfire_dragon:frostfire_flow_speed`，来源见冰焰龙 1.9.0 的 `FrostfireFlowEnchantment.java:62–85`。白板靴误报流动等级后也会获得 20% 加速。B 白板速度为 0.10，加流动 I 后为 0.12。保留该真实附魔效果，不给白板额外补一条速度属性。武器属性和盔甲脚本未改。

实现增加 11 个 Mixin，覆盖 12 处类目标。G2 把外部弹反字段访问放在 `SwordParryEventsMixin`，与同一目标中的 G4、G6c 分开。巨剑射线用第二个 `Vec3` 参数作为终点，升级时核查其顺序。G3 倒计时 20 刻、初始视角在游戏接受使用后写到使用者。G6 在 `DamageContainer.setBlockedDamage` 调用完成且盾牌尚未扣耐久时取值。G7 以服务端适用事件拒绝新增、玩家刻开始移除既有侵染，另在效果更新时拦截佩戴者的副作用。未新增配置、存档字段或网络包。
