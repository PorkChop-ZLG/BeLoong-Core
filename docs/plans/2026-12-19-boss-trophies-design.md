# 化龙核心 · Boss 战利品奖杯设计

现行版本为 2026-12-19 作者裁定稿 V1 修订 rev 2。首批制作末影龙、焰魔、死者之王和雕刻家，进度见[实施与验收计划](2026-12-19-boss-trophies-plan.md)。

## 1. 范围与归属

击败领主后，每场战斗掉落一座完整的微缩 Boss 手办。玩家可以手持、陈列或放在休息区内增加财宝价值。以逆卡巴拉奖杯的外观和收藏体验为参考，采用静态 A+ 模型烘焙方案。

- 化龙核心负责方块、物品、模型、掉落和双语名称。整合包通过现有财宝数据设置价值，不新增配置节。
- 按当前 FTB「领主图鉴」44 个具名条目，扣除暮色森林 8 个、首领崛起 5 个、逆卡巴拉 3 个，首批共 28 座。保留已有奖杯的模型与行为，仅调整下文列出的财宝价值。
- 普通和不祥的死者之王都掉普通死者之王奖杯。小 Boss、精英怪、冰火传说普通巨龙不在本期范围。
- 神龙吞噬者（神明吞噬者）只预留 1000 点，不注册物品、不写不存在的方块 ID、不计入本期总值。
- 本期不改 FTB 任务、依赖、奖励或提交要求。奖杯完成后另行调整任务。

**修订 rev 1（2026-12-19）**　作者已确认原版与永恒星光各三位，与领主图鉴一致。取代本节原数量待核对项，不追加第四位，保留 28 座总数和单价。

## 2. 新增奖杯与财宝价值

表中名称加「奖杯」即中文物品名。拟用注册路径统一加 `beloong:`，同名方块和物品分属各自注册表。路径仅为设计提案，不用来反推上游实体 ID。每种方块的财宝计入上限均为 1。

| 序号 | 分类 | Boss | 拟用注册路径 | 价值 | 展示重点 |
|---:|---|---|---|---:|---|
| 01 | 原版 | 末影龙 | `ender_dragon_trophy` | 100 | 双翼展开，颈尾自然弯曲，无水晶光束 |
| 02 | 原版 | 凋灵 | `wither_trophy` | 100 | 三个头与脊柱完整，悬空 |
| 03 | 原版 | 监守者 | `warden_trophy` | 100 | 自然站立，保留触须与胸部亮纹 |
| 04 | 永恒星光 | 守门人 | `the_gatekeeper_trophy` | 400 | 挑战时的完整外观 |
| 05 | 永恒星光 | 月藤巨物 | `lunar_monstrosity_trophy` | 400 | 保留藤蔓及主体轮廓 |
| 06 | 永恒星光 | 星光傀儡 | `starlight_golem_trophy` | 400 | 完整四肢与发光部位 |
| 07 | 灾变 | 下界合金巨兽 | `netherite_monstrosity_trophy` | 600 | 苏醒后的完整躯体 |
| 08 | 灾变 | 末影守卫 | `ender_guardian_trophy` | 600 | 保留双臂与护甲 |
| 09 | 灾变 | 焰魔 | `ignis_trophy` | 600 | 持剑、持盾，保留亮纹 |
| 10 | 灾变 | 先驱者 | `the_harbinger_trophy` | 600 | 完整飞行姿态 |
| 11 | 灾变 | 利维坦 | `the_leviathan_trophy` | 600 | 躯干弯曲，保留尾部与触须 |
| 12 | 灾变 | 远古遗魂 | `ancient_remnant_trophy` | 600 | 完全苏醒，身体不埋地 |
| 13 | 灾变 | 咒翼灵骸 | `maledictus_trophy` | 600 | 翼与标志性武器齐全 |
| 14 | 灾变 | 斯库拉 | `scylla_trophy` | 600 | 保留下半身与附属部件 |
| 15 | 祸乱鬼魅 | 下界铁掌 | `gauntlet_trophy` | 200 | 手指与掌部完整 |
| 16 | 祸乱鬼魅 | 黑曜巨石柱 | `obsidilith_trophy` | 200 | 完整露出地面 |
| 17 | 祸乱鬼魅 | 暗夜巫妖 | `night_lich_trophy` | 200 | 自然悬空，保留装备 |
| 18 | 祸乱鬼魅 | 虚空之花 | `void_blossom_trophy` | 200 | 花瓣展开 |
| 19 | 铁魔法 | 死者之王 | `dead_king_trophy` | 150 | 普通苏醒形态，保留装备 |
| 20 | 铁魔法 | 原初受火者 | `fire_boss_trophy` | 200 | 完整战斗外观 |
| 21 | 铁魔法附属 | 黑暗二重身 | `dark_doppelganger_trophy` | 1000 | 保留原始黑暗外观，按整合包隐藏最终 Boss 定价 |
| 22 | Mowzie 的生物 | 钢铁守护者 | `ferrous_wroughtnaut_trophy` | 50 | 苏醒持巨斧 |
| 23 | Mowzie 的生物 | 霜冻巨兽 | `frostmaw_trophy` | 50 | 苏醒后的自然姿势 |
| 24 | Mowzie 的生物 | 雕刻家 | `sculptor_trophy` | 50 | 通臂大师本体与代表性装备 |
| 25 | Mowzie 的生物 | 太阳鸟 | `umvuthi_trophy` | 50 | 乌姆武提的面具和羽饰完整 |
| 26 | 传奇怪物 | 云筑魔像 | `cloud_golem_trophy` | 500 | 保留主体和四肢 |
| 27 | 传奇怪物 | 堕落圣骑 | `posessed_paladin_trophy` | 500 | 保留武器与护甲 |
| 28 | 传奇怪物 | 湮灭构造体 | `the_obliterator_trophy` | 500 | 完整组装形态 |

## 3. 现有奖杯调整与数值评价

整合包文件为 `kubejs/data/beloong/beloong/treasure_growth/other_treasure.json`，沿用 `other_treasure` 中的 `block`、`value`、`limit`。按原 ID 更新，保留其他所有财宝条目。金银分类指暮色自身的奖杯材质，与新增物品的金色名称无关。

| 奖杯 | 现有方块 ID | 原值 | 设计值 | 上限 |
|---|---|---:|---:|---:|
| 娜迦（金） | `twilightforest:naga_trophy` | 100 | 300 | 1 |
| 巫妖（金） | `twilightforest:lich_trophy` | 120 | 300 | 1 |
| 九头蛇（金） | `twilightforest:hydra_trophy` | 200 | 300 | 1 |
| 暮初恶魂（金） | `twilightforest:ur_ghast_trophy` | 200 | 300 | 1 |
| 冰雪女王（金） | `twilightforest:snow_queen_trophy` | 200 | 300 | 1 |
| 米诺菇（银） | `twilightforest:minoshroom_trophy` | 50 | 250 | 1 |
| 幻影骑士（银） | `twilightforest:knight_phantom_trophy` | 50 | 250 | 1 |
| 雪怪首领（银） | `twilightforest:alpha_yeti_trophy` | 50 | 250 | 1 |
| 任务羊（铁木） | `twilightforest:quest_ram_trophy` | 50 | 50 | 1 |
| 慈悲 | `fdbosses:chesed_trophy` | 1000 | 700 | 1 |
| 王国 | `fdbosses:malkuth_trophy` | 1000 | 700 | 1 |
| 严厉 | `fdbosses:geburah_trophy` | 1000 | 700 | 1 |

暮色森林 4.8.3345 的 `BossVariant` 将五金、三银、任务羊分别标作 GOLD、IRON、IRONWOOD。任务羊不属于本次金银调价范围，按原值保留。每种只计一座，重复摆放仍可装饰。

| 统计口径 | 价值 |
|---|---:|
| 新增 28 座 | 10,150 |
| 暮色 9 座（含任务羊） | 2,300 |
| 逆卡巴拉 3 座 | 2,100 |
| 本期共 40 座 | 14,550 |
| 原有 12 座改价前 | 4,020 |
| 仅原有奖杯调价净变化 | +380 |

**评价**　建议采用作者定价。前期每两座 Mowzie 奖杯合计 100 点，暮色至逆卡巴拉形成 250/300、400、500、600、700 的阶段梯度，隐藏最终 Boss 与预留终局奖杯同为 1000。暮色合计增加 1280，逆卡巴拉合计减少 900，成长收益向中期提前。只摆三座逆卡巴拉的既有收藏区会少 900 点，未触及上限时相当于少 9 级效果。

整合包 `config/beloong-server.toml` 当前上限 25,500，每 100 点一级，最高 255 级。核心在龙休息时扫描以玩家为中心的 16×9×16 区域，各方块先按上限计数，再合并全部财宝并封顶。按核心显示公式，倍率为 `floor(min(总值, 25500) / 100) + 2`。若 40 座全在范围内，仅以奖杯贡献估算为 147 倍，占价值上限约 57.1%，另有 10,950 点空间。实际还要合计休息用财宝等方块，并以世界生效配置为准。此处没有改变成长公式。

## 4. 静态 A+ 模型与展示

1. 优先复用安装模组提供的模型和贴图。针对原版 ModelPart、Bedrock/GeckoLib 几何和特殊 Java 模型分别取出几何、UV、骨骼父子关系及装备层。上游源码只读，按实装版本核对。需要独立制作的资源先核对授权。
2. 在制作或资源烘焙阶段选定单一姿态，合成骨骼变换并固定顶点。按 Boss 调整朝向、中心、离地高度、比例与物品视角。无法通用转换的模型单独适配，仍输出静态几何。保留完整身体和静态发光部件，不附带战斗粒子、光束、血条、音效或名称牌。
3. 放置后走普通方块模型和区块网格。无底座、无动画、无自动旋转、无右键动作、无 LOD。无常驻展示实体、方块实体、独立逐帧实体渲染器或服务端 Tick。参考逆卡巴拉的展示效果，避免引入其动画系统依赖。
4. 每种共享烘焙模型，优先复用贴图。只移除能确认不可见、退化或重复的面，合并时保持 UV、材质、光照和法线。保留透明边缘和发光遮罩，避免整座全亮。核查方块图集新增显存、区块顶点开销及资源重载后旧缓存释放。
5. 占一个方块，水平四向，默认面向玩家。所有奖杯沿用完整一格的碰撞箱、选取框，保留非遮挡属性。以主体占满展示空间为目标，底部高度固定，翼、尾、武器等可以超出方块。紧邻陈列可能穿插。
6. 背包、快捷栏、JEI 沿用各自奖杯第一版的图标尺寸和位置。第一及第三人称左右手、展示框、掉落物均使用放置模型的 50%，继承同一个 `beloong:block/trophy_display` 父模型。各视角保留原有旋转和偏移。使用完整三维模型，无专用二维图和低模。允许掉落物原版展示动作，模型自身无骨骼动画。
7. 新增奖杯每组 64，默认物品名统一金色 `ChatFormatting.GOLD`，中英文同步。黄色 UNCOMMON 和紫色 EPIC 均不符合要求。金色只用于物品名，Boss 维持原配色。正常生存挖掘完整回收一座，无需精准采集，不提供合成配方。

### 修订 rev 2（2026-12-19）

作者实测第一版后确认外观，认为主体和物品偏小。按作者裁定，取代第 4 节第 5、6 项原尺寸及逐个定制碰撞箱的方案。不再为各手持视角和掉落物单独定倍率。以下 size 表示烘焙后包围盒最长边，单位为格。保留姿态、底部偏移、贴图、发光和掉落逻辑。

| 样板 | 原 size | 放置放大倍数 | 新 size | 非 GUI 物品最长边（不含相机变换） |
|---|---:|---:|---:|---:|
| 末影龙 | 1.70 | 1.70 | 2.890 | 1.445 |
| 焰魔 | 1.42 | 1.35 | 1.917 | 0.9585 |
| 死者之王 | 1.12 | 1.30 | 1.456 | 0.728 |
| 雕刻家 | 1.04 | 1.50 | 1.560 | 0.780 |

## 5. 结算与极简掉落保护

**每次成功击败必掉一座。** 不要求玩家击杀，非玩家、环境等实际致死均计入。多人共享一座，重复挑战可重复获得，不吃抢夺加成。原有物品、经验、进度和个人奖励保持原样。卸载、撤退、试炼失败、阶段切换、分身消失不算击败。

优先在现有服务端结算路径追加一件独立奖杯。常规死亡检查 `LivingDropsEvent`，特殊战斗只在最终胜利路径处理。每种选一个可靠的结算点，避免战利品表、死亡事件和个人奖励多路重复。不得按每名参与者发放。

| 场景 | 处理要求 |
|---|---|
| 末影龙 | 核对首次与复活击杀，濒死返航期间不得提前重复发放 |
| 守门人 | 正常战败走 `bossDefeat()`，不能以发起挑战、获得挑战进度或普通死亡表作为唯一判据 |
| 永恒星光其他领主 | 核查宝箱、个人战利品袋与公共结算，奖杯在场景中只生成一次 |
| 死者之王 | 普通与不祥本体同奖杯，排除尸体和灵魂。不可从按玩家发放的进度循环生成 |
| 暗夜巫妖 | 与已有环形掉落布局协调，保留其他战利品行为，避免奖杯初速度被覆盖 |
| 雕刻家、黑暗二重身、多部位及多阶段 Boss | 区分试炼、分身、部件和主体，核对真正战败点 |

### 5.1 只在生成时设置

| 来源 | 防火、岩浆 | 原版描边 | 悬浮、清初速度 | 常规伤害保护 | 自然过期 |
|---|---|---|---|---|---|
| Boss 直接掉落 | 是 | 是 | 是 | 是 | 允许 |
| 玩家主动丢弃 | 是 | 否 | 否 | 无额外处理 | 允许 |
| 挖掘回收掉落 | 是 | 否 | 否 | 无额外处理 | 允许 |

- 物品属性使用 `Item.Properties.fireResistant()`，由原版组件处理火焰和岩浆。所有来源共用该物品属性。
- 只对本次 Boss 结算新建的 `ItemEntity` 调用 `setGlowingTag(true)`、`setNoGravity(true)`、`setDeltaMovement(Vec3.ZERO)`。沿用原版轮廓，不添加自定义光柱。悬浮只取消重力，不锁定坐标。
- 常规爆炸、仙人掌、后续攻击建议统一由原版 `setInvulnerable(true)` 处理，不逐项监听伤害。不承诺抵抗绕过无敌的伤害、创造玩家或直接删除。保护只设在掉落实体上，不写入可继承的物品标记。
- 不延长寿命，不拦截过期。拾取后再丢弃、挖掘后掉落走普通物品路径。无需全局监听所有奖杯生成、每刻扫描或自建持久化。
- 按作者裁定不做虚空救援、防卡方块、抗流体推动、额外存档恢复或第三方清理拦截。高空掉落由能飞行的玩家自行拾取。自然过期后仍会遗失。

## 6. 核对依据

- 整合包根目录 `D:/BeLoong/.minecraft/versions/BeLoong`，查 `config/ftbquests/quests/chapters/bosses_flight.snbt`、`config/ftbquests/quests/lang/zh_cn.snbt`、第 3 节列出的财宝 JSON 及服务端配置。
- [财宝计数和倍率](../../src/main/java/com/zonlong/beloong/treasure/TreasureValueCalculator.java#L19)、[封顶与休息判定](../../src/main/java/com/zonlong/beloong/treasure/TreasureGrowthHandler.java#L49)、[暗夜巫妖掉落](../../src/main/java/com/zonlong/beloong/compat/bomd/LichLootFloatHandler.java#L84)、[死者之王状态判定](../../src/main/java/com/zonlong/beloong/compat/ironsspellbooks/DeadKingAdvancementHandler.java#L90)。
- 参考源码根目录 `D:/Minecraft/开源模组参考文件`。暮色分类见 `TwilightForest-1.21.1/src/main/java/twilightforest/enums/BossVariant.java:14–22`，已对照实装 4.8.3345 JAR。逆卡巴拉见 `FDBosses-master/src/main/java/com/finderfeed/fdbosses/BossClientModEvents.java:312–340,416–482`。守门人见 `eternal-starlight/common/src/main/java/cn/leolezury/eternalstarlight/common/entity/living/boss/gatekeeper/TheGatekeeper.java:530–545`，已对照 0.9.2-hotfix 字节码。
- 本地 NeoForge 21.1.236 源码根目录 `build/review-src/neoforge-21.1.236/net/minecraft/`。查 `world/item/Item.java:472`、`world/entity/Entity.java:1165,2402,2681–2698`、`world/entity/item/ItemEntity.java:203–210,288–302`、`client/renderer/chunk/SectionCompiler.java:77–90`。本地构建目录不入库。
