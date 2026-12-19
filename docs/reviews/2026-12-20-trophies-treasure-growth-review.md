# 化龙核心 · Boss 奖杯与财宝堆成长加速代码审查

2026-12-20 · **严重 0 项，重要 3 项，可选 5 项，已知取舍 3 项**。审查结束，待作者裁定。只新增本报告，未改实现、设计、配置、存档或部署产物。

**结论**　作者已确认整合包实测正常。按当前模组组合和财宝表，未发现阻断正常游玩的缺陷。三项重要问题分别需要变更依赖或资源、叠加外部同名效果、使用自定义小数单价才能触发。第 3 项已用编译后的核心类复现，第 1、2 项通过代码路径确认，未在游戏内复现。

## 范围与证据

- 基线为 `2244a38 精简agents.md`，终点为 `346fcb4 全新财宝堆成长加速机制`。基线之后依次为 `c974dbf`、`8105f31`、`7a8b361`、`11121d8`、`346fcb4`。审查开始时核心工作树干净。最终差异共 155 个文件，含 30 个 Java 文件、118 个资源文件、构建与模组清单及 5 份文档。以最终代码为准，已撤销的中间发奖逻辑不计为现有问题。
- **分工**　主审对本人参与实现的财宝系统做自审，另复查奖杯及两系统交界。三名子代理独立检查财宝系统、奖杯服务端与注册、奖杯客户端与模型。主审逐项核对后合并，奖杯两路均指出第 1 项。依据为[奖杯设计 rev 3](../plans/2026-12-19-boss-trophies-design.md)、[财宝设计 rev 3](../plans/2026-12-19-treasure-growth-design.md)及各自的实施记录。
- **整合包仅作只读验证**　实例 `D:/BeLoong/.minecraft/versions/BeLoong`，核对部署 JAR、依赖、注册 ID、数据数量和日志，未审查整合包实现、任务和奖励表逻辑。实例 `mods/beloong-1.1.3.jar` 与核心 `build/libs` 产物的 SHA-256 均为 `431154df1aa393172f67fe405a62971941a020f899bf95dad7d4f5b361a46d62`。本次变更的 118 个资源文件逐个与部署包比对一致。
- **核心证据**　28 种奖杯的物品和方块、四向状态、模型父级、双语键与回收表均对应，55 个不同纹理引用均能在实例中找到。已有 `run/logs/debug.log` 记录 28 种各烘焙 5 次，同种面数一致。`build/r3-reload.log:5685–5768` 记录此前开发专服验证 29 个入口、23 条死亡路径。实例中能对应 28 张附加表和 29 个修改器。正式分发由数据包负责，核心保留展示保护与回收。
- **本轮检查**　实例 `logs/latest.log:3654,3682` 记录 13 条物种曲线、6+84 条规则展开到 6+94 个方块。28 座核心奖杯均有独立的限量 1 规则，90 条规则达到上限共 239,870 点。用 JDK 21 JShell 调用与部署包字节一致的 `TreasureProgress.class`，全部 256 个门槛及各自低 0.5 点的等级通过。`git diff --check 2244a38..346fcb4` 通过。

下文核心 Java 路径相对 `src/main/java/com/zonlong/beloong/`。原版及 NeoForge 源码行号以本项目开发依赖 `build/review-src/neoforge-21.1.236/net/` 下的文件为准，实例使用 NeoForge 21.1.268。行号均指审查时的版本。

## 严重

未发现会在现有配置下阻止启动、破坏存档或造成稳定重复发奖的核心代码路径。

## 重要

### 1. 缺失可选模组时，已摆放的奖杯可能变成隐形实心方块

**位置**　`client/trophy/TrophyGeometry.java:36–45`、`trophy/BossTrophies.java:25–39,47–59`、`item/ModCreativeModeTabs.java:61–62`、`block/TrophyBlock.java:11–32`。

**触发与影响**　例如在没有永恒星光的环境中加载已有守门人奖杯的存档，或直接取得 `beloong:the_gatekeeper_trophy`。核心仍注册方块与物品，创造栏仅过滤条目。烘焙时却从 `body` 纹理的命名空间推断模组是否存在，未命中便直接返回。丢失所有可见面后，方块仍占完整一格，背包也可能看不到图标。依赖齐全时，资源包若把模型的 `body` 改到独立的资源命名空间，也会误触发。

**复核**　`neoforged/neoforge/client/model/geometry/SimpleUnbakedGeometry.java:26–35` 仍调用构建器。`minecraft/client/resources/model/SimpleBakedModel.java:188–201` 不要求面数非零。`minecraft/world/level/block/state/BlockBehaviour.java:361–366` 保留默认整格碰撞。当前整合包相关依赖均在。

**建议**　按奖杯对应的实际模组 ID 检查依赖，保留注册 ID，缺失时输出核心自带的可见替代模型。分别验证缺模组、跨命名空间换肤和恢复依赖后的四向方块及背包显示。

### 2. 财宝效果降级时会连带删除被覆盖的外部成长效果

**位置**　`treasure/TreasureGrowthHandler.java:35–53`。

**触发与影响**　先执行 `/effect give @s beloong:growth_acceleration 600 0`，在 25 点财宝处休息获得 II 级，再由另一名玩家取走财宝降至 10 点以下。预期外部 I 级仍保留剩余时长。当前处理器会删除整个效果，外部 I 级也随之丢失。当前核心常规玩法未找到第二个同名效果施加点，此项影响命令和扩展模组联动。

**复核**　`minecraft/world/entity/LivingEntity.java:975–985,1031–1041` 在原对象上合并同类效果，移除时删掉整条记录。`minecraft/world/effect/MobEffectInstance.java:144–162,230–234` 将较长的弱效果保存在 `hiddenEffect`，正常到期才会恢复。因此 `active == supplied` 只能确认当前对象相同，无法证明里面的效果全由财宝提供。

**建议**　区分财宝贡献与原有同名效果，撤销时只移除财宝层，保留有效的隐藏效果及剩余时间。回归时同时检查降至 I 级、降至零、自然离开、外部再次施加和主动清除，避免把已清除的效果重新施加。

### 3. 自定义小数价格在整级边界少算一级

**位置**　`treasure/TreasureValueCalculator.java:56–65`、`treasure/TreasureProgress.java:12–25`、`treasure/TreasureGrowthHandler.java:92–102`。

**本轮复现**　5 层铜财宝堆加 25 个单价 8.7、上限至少 25 的自定义方块，数学合计为 220，刚好达到 VIII 级。用相同乘加顺序调用核心类得到下表。

| 项目 | 预期 | 实际 |
|---|---:|---:|
| 传入等级判定的总值 | 220 | 219.99999999999997 |
| 效果与倍率 | VIII，9.0x | VII，8.0x |
| 一位小数显示的价值及差额 | 220.0，50.0 | 220.0，0.0 |

**建议**　保留先判级再格式化的规则，在按规则限量之后使用十进制精确乘加，并按同一精度比较门槛、计算差额。避免直接把总值四舍五入到一位小数后判级。当前 90 条规则的单价均为整数或半点，可精确表示，现有定价不会触发该例。

## 可选

### 4. 重登后立即休息，旧加速可能短暂与动作栏不符

**位置**　`treasure/TreasureGrowthHandler.java:39–50,61–78,110–123`。

退出或跨维度会清掉 `RESTS` 中的来源信息。以重登为例，`minecraft/server/players/PlayerList.java:369–373` 在登出事件后保存玩家，`minecraft/world/entity/LivingEntity.java:725–730,753–760` 会存取未过期的效果。若重登时还剩 5 tick，同级休息首次检查会跳过续期，下一次检查还要等 20 tick。换到低价值堆也可能短暂保留旧强效果，最长受 40 tick 时长限制。普通起身时的自然消退符合设计。

**建议**　与第 2 项一起处理。在登出前安全结束财宝层，或保留可跨状态识别的来源。分别验证重登、跨维度后立刻在原等级和低等级区域休息。

### 5. 财宝堆标签混入普通方块时，提示和计价会分歧

**位置**　`treasure/TreasureGrowthLoader.java:66–94,113–119`、`treasure/ClientTreasureCache.java:17–25`、`treasure/TreasureValueCalculator.java:42–49`。

例如扩展包把普通铜块和 DS 铜财宝堆放进同一个 `dragon_treasure` 标签，单价设为 5。服务端只对 `TreasureBlock` 统计层数，普通铜块仍按另一类规则计 2 点，但客户端优先保留财宝堆规则，显示 5 点。若普通表没有对应条目，则实际计 0 点。当前正式数据没有这种混用。

**建议**　绑定财宝堆分类时过滤不支持层数的方块，记录文件、标签和被跳过的 ID。计价与同步沿用过滤后的同一份索引。若同一个真正的 DS 财宝堆有意同时配置在两类中，应按独立计数规则展示两份贡献。

### 6. 数据包里的非整数半径和上限可能被静默截断

**位置**　`treasure/TreasureRangeLoader.java:27–31`、`treasure/TreasureGrowthEntry.java:13–18`。

`Codec.intRange` 先取整数再检查范围。`radius: 16.9` 变成 16，`limit: 5.9` 变成 5，作者看不到数据写错的提示。依赖依据为 Gradle 缓存 `com.mojang:datafixerupper:8.0.16` 源码包内 `com/mojang/serialization/JsonOps.java:80–84` 和 `Codec.java:471–473,559–564`。

**建议**　先用原始数值验证整数性和上下界，再转换为整数。对非法半径跳过整条曲线，对非法上限跳过对应条目并记录错误，保留省略上限时的旧行为。

### 7. 奖杯设计中的旧数值仍被称作当前值

**位置**　`docs/plans/2026-12-19-boss-trophies-design.md:13,22–24,76–87`、`docs/plans/2026-12-19-treasure-growth-design.md:230,237,405`。

奖杯文档已有后续设计链接，但仍描述 40 座合计 14,550 点、固定范围、TOML 上限和 147 倍。财宝改版已覆盖旧定价，现为 184,800 点、257×，神龙吞噬者奖杯仍未正式定价。

**建议**　保留原始表和决策过程，将第 2、3 节标为奖杯分发改版时的历史快照，入口直接指向财宝设计第 7 节。运行数据无需调整。

### 8. 同一奖杯在一次资源加载中反复解析几何

**位置**　`client/trophy/TrophyGeometry.java:41–60`、`client/trophy/GeoPoses.java:35–38`、`client/trophy/TrophyMesh.java:125–148`。

已有开发日志中 28 种共烘焙 140 次。以死者之王为例，`run/logs/debug.log:8652,8781,8795,8824,8855` 各记录 105 个面。四向和物品需要分别烘焙，但当前每次都会从几何加载、骨架构建和姿态采集开始。这里只确认重复工作，未测得游戏帧率或重载耗时回退。

**建议**　仅在测得重载瓶颈后考虑复用同轮、同材质的未旋转姿态。第 141 行会原地改变顶点，复用前应改用独立输出，避免各朝向叠加变换。重载结束后释放临时缓存。

## 已知取舍

### 9. 核心只对死亡掉落做一次展示保护

`trophy/BossTrophies.java:62–79`、`compat/bomd/LichLootFloatHandler.java:96–118`、奖杯设计第 5.4 节。事件只看既有物品是否为核心奖杯，不负责生成和补发。暗夜巫妖奖杯居中，只有一件普通掉落时仍放在圆周，只有奖杯时不会执行除法。

此规则也覆盖未开启死亡保留且实际进入死亡集合的玩家背包奖杯。合并同种物品后，保护取决于保留的实体。依据为 `minecraft/server/level/ServerPlayer.java:724–725,1898–1905`、`minecraft/world/entity/LivingEntity.java:1462–1475`、`minecraft/world/entity/player/Player.java:693–698`、`minecraft/world/entity/item/ItemEntity.java:245–263,278–284`。建议维持作者裁定的一次性处理，若将来限定仅 Boss 战利品，再单独定义来源。

### 10. 展示几何可以越过一格碰撞箱

`block/TrophyBlock.java:11–32`、`client/trophy/TrophyMesh.java:82–84,125–131`、奖杯设计第 4 节。翼、尾和武器在紧邻摆放时可能穿插。作者已确认按一格碰撞和选取、主体放大、非 GUI 物品半尺寸展示。保留现状，与第 1 项完全缺失模型的情形分开处理。

### 11. 成长计价、回血和边框分别遵循各自范围与时序

`treasure/TreasureGrowthHandler.java:61–89`、`treasure/TreasureValueCalculator.java:19–38`、`treasure/TreasurePreview.java:26–79`。计价只访问已加载区块，首轮立即检查，后续每 20 tick 检查。DS 回血沿用原逻辑。边框只发给本人，10 秒后开始淡出，已生成粒子自然消散。墙体遮挡、粒子选项和两种范围不一致均符合设计，建议保持。

## 未验证事项

- 本轮未重新运行 Gradle 构建、游戏或专服。未用缺少可选模组的存档、跨命名空间资源包或外部效果叠加场景做游戏内复现。第 3 项复现到核心数值和格式化结果，未改实际数据包。
- 作者已反馈本轮整合包实测正常。未据此推断多人边框隔离、原回血范围对照、全部 Boss 的完整战斗和多人奖励领取均已逐一验收。既有独立世界与开发专服记录见[成长加速验收](../plans/2026-12-19-treasure-growth-plan.md)及[奖杯验收](../plans/2026-12-19-boss-trophies-plan.md)。
- 没有同场景 spark、帧时间或资源重载耗时的前后对照。本报告不评估整合包侧实现质量，也不提出整合包改动。
