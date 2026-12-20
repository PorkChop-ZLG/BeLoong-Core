# 化龙核心 · Boss 战利品奖杯设计

现行设计为 **V1 修订 rev 6（2026-12-20）**。**当前定价见[财宝设计第 7 节](2026-12-19-treasure-growth-design.md#7-财宝定价与数量上限)**。40 种奖杯各一座共 184,800 点，达到 165,760 点即封顶 257×。下文第 2、3 节的价格仅作历史记录。28 座奖杯对应 29 个奖励入口。开发环境验证范围见[实施与验收计划第八至十一节](2026-12-19-boss-trophies-plan.md)。

## 1. 范围与归属

玩家通过击败领主、完成雕刻家试炼或领取对应奖励获得完整的微缩 Boss 手办。玩家可以手持、陈列或放在休息区内增加财宝价值。以逆卡巴拉奖杯的外观和收藏体验为参考，采用静态 A+ 模型烘焙方案。

- **化龙整合包负责全部奖杯分发**。在 `kubejs/data/` 下用纯 JSON 指定奖励来源、物品、条件和数量。沿用原模组的发放时机和领取方式。财宝计价也由整合包数据维护。
- **化龙核心负责制作和展示奖杯**。提供方块、物品、静态模型、名称、防火属性和挖掘回收。对已生成的普通死亡掉落物保留一次性展示保护及暗夜巫妖的圆环布局。核心不决定谁获得哪座奖杯，不生成、补发或扣除 Boss 奖励。
- 按当前 FTB「领主图鉴」44 个具名条目，扣除暮色森林 8 个、首领崛起 5 个、逆卡巴拉 3 个，首批共 28 座。保留已有奖杯的模型与行为，本次分发改版不调整财宝价值。
- 普通和不祥的死者之王都掉普通死者之王奖杯。小 Boss、精英怪、冰火传说普通巨龙不在本期范围。
- 神龙吞噬者（神明吞噬者）尚未定价，早期的 1000 点预留值已废止。不注册物品、不写不存在的方块 ID、不计入本期总值。
- 本期不改 FTB 任务、依赖、奖励或提交要求。奖杯完成后另行调整任务。

**修订 rev 1（2026-12-19）**　作者已确认原版与永恒星光各三位，与领主图鉴一致。取代本节原数量待核对项，不追加第四位，保留 28 座总数和单价。

## 2. 新增奖杯与改版前价格（历史快照）

表中名称加「奖杯」即中文物品名。注册路径统一加 `beloong:`，同名方块和物品分属各自注册表。第 5 节按本表序号对应实际战利品表。

第 2、3 节保留奖杯分发改版完成、财宝改版之前的快照。注册路径与展示重点仍有效。现行价格、上限和满级路线以[财宝堆成长加速系统改版设计第 7 节](2026-12-19-treasure-growth-design.md#7-财宝定价与数量上限)为准。

| 序号 | 分类 | Boss | 注册路径 | 当时单价 | 展示重点 |
|---:|---|---|---|---:|---|
| 01 | 原版 | 末影龙 | `ender_dragon_trophy` | 100 | 双翼展开，颈尾自然弯曲，无水晶光束 |
| 02 | 原版 | 凋灵 | `wither_trophy` | 100 | 三个头与脊柱完整，悬空 |
| 03 | 原版 | 监守者 | `warden_trophy` | 100 | 自然站立，保留触须与胸部亮纹 |
| 04 | 永恒星光 | 守门人 | `the_gatekeeper_trophy` | 400 | 右手持剑，剑尖水平朝向正前方 |
| 05 | 永恒星光 | 月藤巨物 | `lunar_monstrosity_trophy` | 400 | 保留藤蔓及主体轮廓 |
| 06 | 永恒星光 | 星光傀儡 | `starlight_golem_trophy` | 400 | 完整四肢与发光部位 |
| 07 | 灾变 | 下界合金巨兽 | `netherite_monstrosity_trophy` | 600 | 苏醒姿势，保留两层固定亮纹 |
| 08 | 灾变 | 末影守卫 | `ender_guardian_trophy` | 600 | 保留双臂与护甲 |
| 09 | 灾变 | 焰魔 | `ignis_trophy` | 600 | 持剑、持盾，保留亮纹 |
| 10 | 灾变 | 先驱者 | `the_harbinger_trophy` | 600 | 激活后的飞行姿态，胸前显示下界之星 |
| 11 | 灾变 | 利维坦 | `the_leviathan_trophy` | 600 | 躯干弯曲，保留尾部与触须 |
| 12 | 灾变 | 远古遗魂 | `ancient_remnant_trophy` | 600 | 完全苏醒，身体不埋地 |
| 13 | 灾变 | 咒翼灵骸 | `maledictus_trophy` | 600 | 翼与标志性武器齐全 |
| 14 | 灾变 | 斯库拉 | `scylla_trophy` | 600 | 保留下半身与附属部件 |
| 15 | 祸乱鬼魅 | 下界铁掌 | `gauntlet_trophy` | 200 | 手指与掌部完整 |
| 16 | 祸乱鬼魅 | 黑曜巨石柱 | `obsidilith_trophy` | 200 | 完整露出地面 |
| 17 | 祸乱鬼魅 | 暗夜巫妖 | `night_lich_trophy` | 200 | 自然悬空，保留装备 |
| 18 | 祸乱鬼魅 | 虚空之花 | `void_blossom_trophy` | 200 | 花瓣展开 |
| 19 | 铁魔法 | 死者之王 | `dead_king_trophy` | 150 | 普通苏醒形态，保留装备 |
| 20 | 铁魔法 | 原初受火者 | `fire_boss_trophy` | 200 | 普通战斗形态，红色兜帽、板甲、右手持镰 |
| 21 | 铁魔法附属 | 黑暗二重身 | `dark_doppelganger_trophy` | 1000 | 保留原始黑暗外观，按整合包隐藏最终 Boss 定价 |
| 22 | Mowzie 的生物 | 钢铁守护者 | `ferrous_wroughtnaut_trophy` | 50 | 苏醒持巨斧，背插钻石剑，红眼常亮 |
| 23 | Mowzie 的生物 | 霜冻巨兽 | `frostmaw_trophy` | 50 | 睁眼，不显示冰霜结晶 |
| 24 | Mowzie 的生物 | 雕刻家 | `sculptor_trophy` | 50 | 通臂大师本体与代表性装备 |
| 25 | Mowzie 的生物 | 太阳鸟 | `umvuthi_trophy` | 50 | 乌姆武提的面具和羽饰完整 |
| 26 | 传奇怪物 | 云筑魔像 | `cloud_golem_trophy` | 500 | 第一阶段普通形态，待机第 1 秒 |
| 27 | 传奇怪物 | 堕落圣骑 | `posessed_paladin_trophy` | 500 | 第一阶段扛巨剑，待机第 2 秒，不带攻击专用的翅膀与盾牌 |
| 28 | 传奇怪物 | 湮灭构造体 | `the_obliterator_trophy` | 500 | 第一阶段带甲，保留待机第 0 帧 |

## 3. 既有奖杯的改版前价格与评价（历史快照）

整合包文件为 `kubejs/data/beloong/beloong/treasure_growth/other_treasure.json`，沿用 `other_treasure` 中的 `block`、`value`、`limit`。按原 ID 更新，保留其他所有财宝条目。金银分类指暮色自身的奖杯材质，与新增物品的金色名称无关。

| 奖杯 | 现有方块 ID | 原值 | 当时单价 | 上限 |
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

**当时的评价（已失效）**　前期每两座 Mowzie 奖杯合计 100 点，暮色至逆卡巴拉形成 250/300、400、500、600、700 的阶段梯度，隐藏最终 Boss 与预留终局奖杯同为 1000。暮色合计增加 1280，逆卡巴拉合计减少 900，成长收益向中期提前。只摆三座逆卡巴拉的既有收藏区会少 900 点，未触及上限时相当于少 9 级效果。

**旧公式（已失效）**　当时 40 座奖杯按 14,550 点、每 100 点一级估算为 147 倍。成长改版已移除 TOML 中的财宝配置，使用随成长值变化的正方体范围和累进门槛。现行结果见[满级路线](2026-12-19-treasure-growth-design.md#712-满级余量与摆放空间)。

## 4. 静态 A+ 模型与展示

1. 优先复用安装模组提供的模型和贴图。针对原版 ModelPart、Bedrock/GeckoLib 几何和特殊 Java 模型分别取出几何、UV、骨骼父子关系及装备层。上游源码只读，按实装版本核对。需要独立制作的资源先核对授权。
2. 在制作或资源烘焙阶段选定单一姿态，合成骨骼变换并固定顶点。按 Boss 调整朝向、中心、离地高度、比例与物品视角。无法通用转换的模型单独适配，仍输出静态几何。保留完整身体和静态发光部件，不附带战斗粒子、光束、血条、音效或名称牌。
3. 放置后走普通方块模型和区块网格。无底座、无动画、无自动旋转、无右键动作、无 LOD。无常驻展示实体、方块实体、独立逐帧实体渲染器或服务端 Tick。参考逆卡巴拉的展示效果，避免引入其动画系统依赖。
4. 每种共享烘焙模型，优先复用贴图。只移除能确认不可见、退化或重复的面，合并时保持 UV、材质、光照和法线。保留透明边缘和发光遮罩，避免整座全亮。核查方块图集新增显存、区块顶点开销及资源重载后旧缓存释放。
5. 占一个方块，水平四向，默认面向玩家。所有奖杯沿用完整一格的碰撞箱、选取框，保留非遮挡属性。以主体占满展示空间为目标，底部高度固定，翼、尾、武器等可以超出方块。紧邻陈列可能穿插。
6. 背包、快捷栏、JEI 沿用各自奖杯的图标尺寸和位置。原初受火者在 rev 3 按新握镰姿势重新居中。第一及第三人称左右手、展示框、掉落物均使用放置模型的 50%，继承同一个 `beloong:block/trophy_display` 父模型。使用完整三维模型，无专用二维图和低模。允许掉落物原版展示动作，模型自身无骨骼动画。
7. 新增奖杯每组 64，默认物品名统一金色 `ChatFormatting.GOLD`，中英文同步。黄色 UNCOMMON 和紫色 EPIC 均不符合要求。金色只用于物品名，Boss 维持原配色。正常生存挖掘完整回收一座，无需精准采集，不提供合成配方。

### 修订 rev 2（2026-12-19）

作者实测第一版后确认外观，认为主体和物品偏小。按作者裁定，取代第 4 节第 5、6 项原尺寸及逐个定制碰撞箱的方案。不再为各手持视角和掉落物单独定倍率。以下 size 表示烘焙后包围盒最长边，单位为格。保留姿态、底部偏移、贴图、发光和掉落逻辑。

| 样板 | 原 size | 放置放大倍数 | 新 size | 非 GUI 物品最长边（不含相机变换） |
|---|---:|---:|---:|---:|
| 末影龙 | 1.70 | 1.70 | 2.890 | 1.445 |
| 焰魔 | 1.42 | 1.35 | 1.917 | 0.9585 |
| 死者之王 | 1.12 | 1.30 | 1.456 | 0.728 |
| 雕刻家 | 1.04 | 1.50 | 1.560 | 0.780 |

## 5. 奖杯分发与掉落展示

**每次符合条件的目标战利品表结算，额外生成对应奖杯 1 座。** 公共表由全队共享。个人表随每位合资格玩家的奖励结算。容器表在容器生成战利品时结算。雕刻家的击杀和试炼各有独立入口。玩家可以重复挑战，抢夺和幸运不增加奖杯数量。

| 玩家经历 | 应获得的奖杯 |
|---|---|
| 三人共同击败原初受火者 | 公共奖励共 1 座，个人钥匙等原奖励照常发放 |
| 三人都有永恒星光奖励资格并分别领取 | 每人 1 座，不另在 Boss 脚下生成 |
| 成功通过雕刻家试炼，后来又击杀雕刻家 | 两次各 1 座，物品相同 |
| 击败下界铁掌或黑曜巨石柱 | 分别从奖励箱或柱顶潜影盒领取，死亡点不再额外掉落 |

### 5.1 整合包数据包

全部新增分发文件放在 `D:/BeLoong/.minecraft/versions/BeLoong/kubejs/data/`。使用 NeoForge 21.1.236 内置的全局战利品修改器。保留上游战利品表、权重、经验、进度和个人奖励。无需 JS、核心内置分发数据或专用 Mixin。

| 相对路径 | 职责 |
|---|---|
| `neoforge/loot_modifiers/global_loot_modifiers.json` | 以 `replace: false` 合并本包的修改器 ID，保留其他来源的条目 |
| `beloong/loot_modifiers/trophies/<入口>.json` | 用 `neoforge:add_table` 和 `neoforge:loot_table_id` 精确匹配下表的一张目标表，附加入口特有的条件 |
| `beloong/loot_table/trophies/<奖杯路径>.json` | 每座奖杯一张附加表，独立池抽取一次，只有对应奖杯一件。雕刻家的两个入口共用一张附加表 |

29 个入口分别命名修改器，引用 28 张附加表。仅匹配表中所列完整 ID，不向公共子表、同一 Boss 的其他奖励池或容器方块的破坏掉落表重复追加。若上游因游戏规则、撤退、挑战失败等原因未执行目标表，核心不补发。普通死亡奖励沿用 `doMobLoot`。非玩家击杀只要正常执行目标表且满足该入口条件，也可获得奖杯。

### 5.2 完整奖励入口

序号对应第 2 节。表内 ID 为原模组实际读取的战利品表。除 24a、24b 同属雕刻家外，每个序号恰有一个入口。

| 序号 | Boss | 目标战利品表 ID | 领取方式 |
|---|---|---|---|
| 01 | 末影龙 | `minecraft:entities/ender_dragon` | 与龙鳞同次结算 |
| 02 | 凋灵 | `minecraft:entities/wither` | 普通死亡掉落 |
| 03 | 监守者 | `minecraft:entities/warden` | 普通死亡掉落 |
| 04 | 守门人 | `eternal_starlight:bosses/the_gatekeeper` | 个人箱或袋，挑战次数至少 1 |
| 05 | 月藤巨物 | `eternal_starlight:bosses/lunar_monstrosity` | 个人箱或袋 |
| 06 | 星光傀儡 | `eternal_starlight:bosses/starlight_golem` | 个人箱或袋 |
| 07 | 下界合金巨兽 | `cataclysm:entities/netherite_monstrosity` | 普通死亡掉落 |
| 08 | 末影守卫 | `cataclysm:entities/ender_guardian` | 普通死亡掉落 |
| 09 | 焰魔 | `cataclysm:entities/ignis` | 普通死亡掉落 |
| 10 | 先驱者 | `cataclysm:entities/the_harbinger` | 普通死亡掉落 |
| 11 | 利维坦 | `cataclysm:entities/the_leviathan` | 普通死亡掉落 |
| 12 | 远古遗魂 | `cataclysm:entities/ancient_remnant` | 普通死亡掉落 |
| 13 | 咒翼灵骸 | `cataclysm:entities/maledictus` | 普通死亡掉落 |
| 14 | 斯库拉 | `cataclysm:entities/scylla` | 普通死亡掉落 |
| 15 | 下界铁掌 | `bosses_of_mass_destruction:chests/gauntlet` | 死亡演出后生成的箱子 |
| 16 | 黑曜巨石柱 | `bosses_of_mass_destruction:chests/obsidilith` | 黑曜石柱顶的潜影盒 |
| 17 | 暗夜巫妖 | `bosses_of_mass_destruction:entities/lich` | 普通死亡掉落，奖杯位于圆心 |
| 18 | 虚空之花 | `bosses_of_mass_destruction:entities/void_blossom` | 普通死亡掉落 |
| 19 | 死者之王 | `irons_spellbooks:entities/dead_king` | 铁魔法公共奖励 |
| 20 | 原初受火者 | `irons_spellbooks:entities/fire_boss` | 铁魔法公共奖励 |
| 21 | 黑暗二重身 | `darkdoppelganger:entities/dark_doppelganger` | 仅本体死亡掉落 |
| 22 | 钢铁守护者 | `mowziesmobs:entities/ferrous_wroughtnaut` | 普通死亡掉落 |
| 23 | 霜冻巨兽 | `mowziesmobs:entities/frostmaw` | 普通死亡掉落 |
| 24a | 雕刻家（击杀） | `mowziesmobs:entities/sculptor` | 普通死亡掉落 |
| 24b | 雕刻家（试炼） | `mowziesmobs:entities/sculptor_test` | 试炼成功时随原奖励发放 |
| 25 | 太阳鸟 | `mowziesmobs:entities/umvuthi` | 普通死亡掉落 |
| 26 | 云筑魔像 | `legendary_monsters:entities/cloud_golem` | 普通死亡掉落 |
| 27 | 堕落圣骑 | `legendary_monsters:entities/posessed_paladin` | 普通死亡掉落 |
| 28 | 湮灭构造体 | `legendary_monsters:entities/the_obliterator` | 普通死亡掉落 |

### 5.3 特殊领取规则

- **末影龙**　追加到原版末影龙实体表，跟随龙鳞产出时机。铁魔法的 `additional_dragon_loot` 是其私有附加表，奖杯不依赖龙鳞是否实际抽中。不等待返航或最终移除，不复制龙鳞粒子、颜色或附近实体扫描。
- **永恒星光**　宝箱和战利品袋均按领取人读取对应的 `bosses/` 表。不向空的实体表或 `bosses/boss_common` 添加奖杯。守门人入口额外检查 `eternal_starlight:boss_challenge_count`，指定 `boss_id` 为 `eternal_starlight:the_gatekeeper`，`min_inclusive` 为 1。使用奖励中保存的挑战次数，排除零记录的免战袋。该条件只能判定已有挑战记录，不能追溯每个袋子的获取过程。
- **铁魔法**　按 B 方案只追加公共基础表。不祥状态也会抽取此表。`_ominous`、`_per_player`、`_per_player_ominous` 均不追加。死者之王尸体和灵魂不发奖。原初受火者由上游在死亡演出结束时释放准备好的战利品。
- **黑暗二重身**　实装 3.4.0 的 `summonMinions()` 创建独立仆从，`darkdoppelganger:entities/dark_doppelganger_minion` 保持空表。只匹配本体表，去掉核心的 `isClone` 判断。验收时同时检查阶段切换和召唤物。
- **雕刻家**　试炼使用原生成功奖励表。通过一次和击杀一次可以各领一座。失败、中断或开始试炼均不发奖，不通过 Java 监听试炼。
- **祸乱鬼魅容器**　下界铁掌和黑曜巨石柱分别依赖 `spawnAncientDebrisOnDeath` 和 `spawnPillarOnDeath`。实装配置均已启用。容器被其他模组接管时按实际开箱结算，需验证 Lootr 是否改变多人领取次数。

### 5.4 核心只处理已有掉落物

所有奖杯沿用 `Item.Properties.fireResistant()`，由原版处理火焰和岩浆。方块挖掘回收表随核心保留，仅用于取回摆放的手办。Boss 奖杯的分发与挖掘回收相互独立。

| 来源 | 核心处理 |
|---|---|
| 普通实体死亡，含末影龙和雕刻家击杀 | 只处理本次死亡掉落集合里已存在的奖杯。原版描边、无重力、零初速度及常规伤害保护各设置一次 |
| 暗夜巫妖 | 沿用普通保护，奖杯放在圆心，其余物品沿圆周排列 |
| 永恒星光个人奖励、铁魔法公共奖励、雕刻家试炼、祸乱鬼魅容器 | 保留上游发放、归属、运动、寿命与保护规则，核心不额外干预 |
| 主动丢弃、拾取后重丢、挖掘回收 | 仅保留物品自身的防火属性，按普通掉落物处理 |

- 普通保护只在 `LivingDropsEvent` 中识别已有奖杯，使用 `setGlowingTag(true)`、`setNoGravity(true)`、`setDeltaMovement(Vec3.ZERO)` 和 `setInvulnerable(true)`。不创建物品，不改变数量，不维护 Boss 到奖杯的发奖映射。悬浮不锁定坐标。
- 暗夜巫妖沿用 [LichLootFloatHandler](../../src/main/java/com/zonlong/beloong/compat/bomd/LichLootFloatHandler.java#L84)。圆心为死亡点上方 0.2 格，半径 2 格。奖杯不占圆周名额，其他物品按掉落物实体数等角排列并保留原有轻微下沉。只有一个普通掉落物实体时也放在圆周上。只有奖杯时仅摆圆心。没有奖杯时保持原有布局。
- 核心不延长寿命、不拦截自然消失，不用全局物品生成监听、每刻扫描或持久化标记。保留原有取舍，不做虚空救援、防卡方块、抗流体推动或第三方清理拦截。

### 5.5 迁移与验收（已部署，待实机复验）

核心移除 `ESBossMixin` 及其注册、`onStarlightVictory`、末影龙和原初受火者的移除发奖、普通死亡事件中的物品创建及分身分支。保留永恒星光模型烘焙所需的依赖。新核心和整合包 JSON 同批切换，避免旧代码和新数据包同时发奖，或只更新核心造成漏发。

| 编号 | 验收场景 | 通过条件 |
|---|---|---|
| 1 | 核心单独加载、整合包完整加载及资源重载 | 核心仍可获取、放置和回收奖杯。只有加载分发数据后才由对应奖励表产出。29 个入口各注册一次，重载不叠加 |
| 2 | 普通死亡、抢夺、多人、非玩家击杀、关闭生物战利品 | 目标表正常结算时共 1 座。未执行目标表时无额外奖杯。原有战利品和经验保持原行为 |
| 3 | 末影龙首次及复活击杀，分别覆盖空中和停栖致死 | 随原版战利品生成 1 座，返航和移除不再发奖 |
| 4 | 永恒星光多人分别开箱、开袋，守门人免战袋及重复挑战 | 每份合资格奖励 1 座，挑战次数为零的守门人袋无奖杯。无额外公共掉落 |
| 5 | 两位铁魔法 Boss 的普通、不祥、多人结算 | 每次公共奖励各 1 座，个人池和不祥附加池不重复发奖 |
| 6 | 雕刻家试炼及击杀，黑暗二重身各阶段及仆从 | 成功试炼和击杀各 1 座，试炼失败、阶段切换和仆从无奖杯 |
| 7 | 下界铁掌箱子与黑曜巨石柱潜影盒，两名玩家先后开启 | 对应容器表每次结算 1 座，死亡点无额外奖杯。记录 Lootr 是否接管、容器实际可领取次数 |
| 8 | 暗夜巫妖圆环、普通掉落保护、主动丢弃与回收 | 奖杯居中，普通物品不与其重叠。拾取后重丢或挖掘不会继承高亮、悬浮及无敌 |

### 修订 rev 3（2026-12-20）

整合包作者裁定将全部 Boss 奖杯分发交给整合包数据包，取代第 1 节原分工和第 5 节原有的统一死亡发奖、每场全队仅一座及普遍附加保护规则。保留 rev 2 的模型和展示标准。此前遗漏的两种祸乱鬼魅容器奖励已纳入本版。

为减少核心对第三方结算的干预，放弃核心直接发奖、胜利 Mixin、特殊移除补发和整表覆盖。铁魔法采用公共池，永恒星光保留个人领取，雕刻家增加和平试炼入口。由此接受上游领取资格、发放时机和掉落保护的差异。

作者实测原初受火者与本体不符。修复沿用普通战斗形态，按铁魔法的持镰姿势和物品变换烘焙。旧版误将灵魂阶段的头顶火焰序列帧作为全身发光遮罩，已移除。此项取代第 4 节中该奖杯旧图标的取景，其他奖杯的资源与尺寸不变。

## 6. 核对依据

- 整合包根目录 `D:/BeLoong/.minecraft/versions/BeLoong`，查 `config/ftbquests/quests/chapters/bosses_flight.snbt`、`config/ftbquests/quests/lang/zh_cn.snbt`、第 3 节列出的财宝 JSON 及服务端配置。
- [财宝计数和倍率](../../src/main/java/com/zonlong/beloong/treasure/TreasureValueCalculator.java#L19)、[封顶与休息判定](../../src/main/java/com/zonlong/beloong/treasure/TreasureGrowthHandler.java#L49)、[暗夜巫妖掉落](../../src/main/java/com/zonlong/beloong/compat/bomd/LichLootFloatHandler.java#L84)、[死者之王状态判定](../../src/main/java/com/zonlong/beloong/compat/ironsspellbooks/DeadKingAdvancementHandler.java#L90)。
- 参考源码根目录 `D:/Minecraft/开源模组参考文件`。暮色分类见 `TwilightForest-1.21.1/src/main/java/twilightforest/enums/BossVariant.java:14–22`，已对照实装 4.8.3345 JAR。逆卡巴拉见 `FDBosses-master/src/main/java/com/finderfeed/fdbosses/BossClientModEvents.java:312–340,416–482`。守门人见 `eternal-starlight/common/src/main/java/cn/leolezury/eternalstarlight/common/entity/living/boss/gatekeeper/TheGatekeeper.java:530–545`，已对照 0.9.2-hotfix 字节码。
- 本地 NeoForge 21.1.236 源码根目录 `build/review-src/neoforge-21.1.236/net/minecraft/`。查 `world/item/Item.java:472`、`world/entity/Entity.java:1165,2402,2681–2698`、`world/entity/item/ItemEntity.java:203–210,288–302`、`client/renderer/chunk/SectionCompiler.java:77–90`。本地构建目录不入库。

### 6.1 分发规则的核对依据

第 5.2 节的 29 个表 ID 已对照本机 Minecraft 1.21.1 资源与整合包实装模组 JAR，28 个奖杯注册路径已对照已部署核心。以下路径相对于上文的参考源码根目录，实装行为以整合包版本为准。表存在只能证明入口名称正确，实际结算次数和多人行为仍按第 5.5 节验收。

- **NeoForge 21.1.236**　见本地 `build/review-src/neoforge-21.1.236/net/` 下的 `minecraft/world/level/storage/loot/LootTable.java:126–136`、`neoforged/neoforge/common/loot/AddTableLootModifier.java:59–65` 和 `minecraft/world/entity/LivingEntity.java:1462–1475`。
- **铁魔法 3.16.3**　见 `irons-spells-n-spellbooks/src/main/resources/data/irons_spellbooks/loot_modifiers/entity_drops/ender_dragon_modifier.json`。同项目 `src/main/java/io/redspace/ironsspellbooks/` 下查 `item/DragonskinItem.java:23–29`、`loot/BossLootHandler.java:53–131`、`entity/mobs/wizards/fire_boss/FireBossEntity.java:838–857` 和 `entity/mobs/dead_king_boss/DeadKingBoss.java:483–489`。
- **永恒星光 0.9.2-hotfix**　见 `eternal-starlight/common/src/main/java/cn/leolezury/eternalstarlight/common/` 下的 `entity/living/boss/ESBoss.java:250–312`、`entity/living/boss/gatekeeper/TheGatekeeper.java:468–481`、`block/entity/LootChestBlockEntity.java:93–107`、`item/misc/LootBagItem.java:31–47` 和 `item/loot/BossChallengeCountCondition.java:35–47`。
- **祸乱鬼魅 1.3.3**　见 `Bosses-of-Mass-Destruction-FORGE/Common/src/main/java/com/cerbon/bosses_of_mass_destruction/entity/custom/` 下的 `gauntlet/ServerGauntletDeathHandler.java:35–62` 和 `obsidilith/ObsidilithUtils.java:49–82`。容器开关见整合包 `config/bosses_of_mass_destruction.json5:43,52`。
- **Mowzie 的生物 1.8.2**　见 `MowziesMobs-Public/decompiled-1.21.1/com/bobmowzie/mowziesmobs/server/entity/sculptor/EntitySculptor.java:896–898,1592–1623`。
- **黑暗二重身 3.4.0**　直接查实装 `darkdoppelganger-3.4.0-1.21.1.jar` 中的 `net.bandit.darkdoppelganger.entity.DarkDoppelgangerEntity#summonMinions()` 及 `data/darkdoppelganger/loot_table/entities/dark_doppelganger_minion.json`。

### 6.2 原初受火者外观的核对依据

铁魔法 3.16.3 的参考目录为 `D:/Minecraft/开源模组参考文件/irons-spells-n-spellbooks/src/main/`。对应实现见 [GeoPoses.tyros](../../src/main/java/com/zonlong/beloong/client/trophy/GeoPoses.java#L162)。

- 在 `java/io/redspace/ironsspellbooks/entity/mobs/wizards/fire_boss/` 下，`FireBossEntity.java:481–483` 指定普通主手镰刀，`FireBossModel.java:31–39,60–70` 指定常态贴图与右臂、右手旋转，`FireBossFlameLayer.java:33–56` 仅为灵魂形态头部绘制八帧序列中的一帧。已对照实装 JAR 的模型和火焰层字节码。
- 同一 `entity/mobs/` 下，`abstract_spell_casting_mob/AbstractSpellCastingMobModel.java:121–139` 提供双臂静止时的姿势，`HumanoidRenderer.java:138–153` 指定右手变换。按 GeckoLib 4.9.6 的 `GeoEntityRenderer.renderRecursively` 和 `BlockAndItemGeoLayer.renderForBone` 顺序应用骨骼与握点矩阵。
- `resources/assets/irons_spellbooks/models/item/decrepit_scythe.json` 的第三人称模型使用 `template_verylarge_sword.json`。烘焙时读取实际物品模型和变换，保留刀柄、刀刃的轮廓与厚度。


### 修订 rev 4（2026-12-20）

作者确认第 2、3 节的价格作为历史记录保留，现行定价统一引用财宝设计第 7 节。第 4 节补充黑暗二重身的皮肤适配。它的双臂和袖层按 3×12×4 展开，沿用施法姿势、肩轴和原材质。原 4 像素粗臂会让手底及背面采到透明区。本次只修复该奖杯，其他模型问题见[专项审查](../reviews/2026-12-20-trophy-model-review.md)。

### 修订 rev 5（2026-12-20）

[模型审查与修复对照](../reviews/2026-12-20-trophy-model-review.md)保留修复前记录和同视角对照图。沿用原有物品变换、摆放方向、碰撞箱和财宝数值。

- 采集每层时记录不透明面围成的边界。若薄片仅有一面可见，或镂空外壳能看见内侧，则补反向顶点、对应 UV 和法线。材质层保留自己的亮度和偏移。同层已有独立正反材质的面不重复添加。堕落圣骑头饰一处误采相邻纹路的背面改用正面图案。
- 钢铁守护者采用苏醒姿势。背剑使用剑关节与剑柄两个挂点，仅眼部使用全亮。霜冻巨兽选用持有冰晶的苏醒造型，冰晶在闭口静态姿势下前移至胡须前方。先驱者采用激活造型，在原有挂点显示下界之星。三个挂件使用原物品精灵生成正面、背面和侧边，不计入躯干的缩放基准。
- 下界合金巨兽保留第一层亮纹并加入第二层固定发光遮罩。上述变化都在资源烘焙时完成。保持静态陈列，不加入战斗特效或每帧渲染逻辑。

### 修订 rev 6（2026-12-20）

按整合包作者反馈调整第 2 节的五座奖杯展示规则，取代 rev 5 的霜冻巨兽带晶造型和堕落圣骑展翼造型。保留第 4 节的静态烘焙方式。采样时选择原模组的待机关键帧，陈列时没有循环动画。第 0 帧以外的取样时间由本次实现选定。

| 奖杯 | 现行姿势与依据 |
|---|---|
| 守门人 | 保留右手挂点和握柄深度。剑贴图从左下指向右上，绕 Z 轴转 −45° 后绕 Y 轴转 90°，使剑尖指向本地 −Z。摆放时与整个模型一起转向。 |
| 云筑魔像 | `CloudGolemAnimations.idle` 取 1000 ms，符文和手臂略倾。选普通未破损的 `cloud_golem` 本体和普通分支使用的 `cloud_golem_angry_glow4` 静态亮纹。 |
| 堕落圣骑 | `PossessedPaladinAnimations4.newIdle` 取 2000 ms，保留第一阶段头饰、披风、巨剑和眼部亮纹。攻击状态 0 下没有盾、翼、匕首或三叉戟。保留头饰 UV 修正。 |
| 湮灭构造体 | 作者指定保留 `TheObliteratorAnimations.idle` 第 0 帧。沿用第一阶段装甲、原比例和 GUI 变换。 |
| 霜冻巨兽 | 保留睁眼姿势，隐藏口部与手部的冰晶挂点，移除冰晶物品层。 |

#### 传奇怪物源码依据

参考目录为 `D:/Minecraft/开源模组参考文件/Legendary-Monsters-1.21.1-NeoForge/src/main/java/net/miauczel/legendary_monsters/entity/`。对照实装 `legendary_monsters-2.2.4 MC 1.21.1.jar` 的三个模型及圣骑装备条件。各模型的 `setupAnim` 在攻击状态 0 下使用以下待机动画。固定平视、无步幅条件，用原版 `KeyframeAnimations.animate` 按模型自己的 `root()` 解析骨骼。

- 云筑魔像见 `AnimatedMonster/IAnimatedBoss/CloudGolem/Cloud_GolemEntity.java:330,419–421`、`client/Model/Cloud_GolemModel.java:88–95`、`animations/CloudGolemAnimations.java:12` 和 `client/Render/Cloud_GolemRenderer.java:40–74`。
- 堕落圣骑见 `AnimatedMonster/IAnimatedBoss/PossessedPaladin/PossessedPaladinEntity.java:270,1357–1371`、`client/Model/NewPossessedPaladinModel.java:217–229`、`AnimatedMonster/Animations/PossessedArmor/PossessedPaladin/PossessedPaladinAnimations4.java:1656–1698` 和 `client/Render/PossessedPaladinRenderer.java:26–42`。盾只在状态 25 显示，双翼只在 37 显示，匕首对应 15 和 28，三叉戟对应 37 和 38。
- 湮灭构造体见 `AnimatedMonster/IAnimatedBoss/TheObliterator/TheObliteratorEntity.java:387`、`client/Model/TheObliteratorModel.java:278–282`、`AnimatedMonster/Animations/TheObliterator/TheObliteratorAnimations.java:9–48` 和 `client/Render/TheObliteratorRenderer.java:36–49`。
