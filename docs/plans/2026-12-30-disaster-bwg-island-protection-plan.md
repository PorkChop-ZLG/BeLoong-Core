# 天灾空岛与 BWG 繁茂巨石共存实施计划

现行版本为 rev 1（2026-12-30）。依据[设计文档](2026-12-30-disaster-bwg-island-protection-design.md)和[天灾维度总设计](../天灾维度总设计.md)第 4.7 节。用户已批准第 1、2 项并要求重新构建和替换实例 JAR。岛屿高度重算和逐岛校准延期。

## 准备工作 · 开发依赖

已按 Minecraft 1.21.1 NeoForge 整合包核对 BWG 及其四项必需前置。使用 `build.gradle` 中的远程 CurseMaven 坐标。BWG 在核心清单中声明为 required，BWG 与 CorgiLib 使用 compileOnly 和 localRuntime，以便调用生成配置和曲线接口。原有群系启用状态的反射读取保持不变。

| 模组 | 实例版本 | CurseMaven 文件 ID | 本轮处理 |
| --- | --- | --- | --- |
| Oh The Biomes We've Gone | 2.6.4 | 9839882 | 从 9114631 更新 |
| Oh The Trees You'll Grow | 5.3.6 | 9467823 | 从 9113653 更新 |
| CorgiLib | 5.0.0.10 | 9113612 | 已一致 |
| TerraBlender | 4.1.0.8 | 6054947 | 已一致 |
| GeckoLib | 4.9.6 | 9939003 | 已一致 |

本轮核对基准为整合包 `mods/` 中的文件和 BWG 的 `META-INF/neoforge.mods.toml`。开发端 NeoForge 21.1.236 与实例 21.1.268 仍有差异，涉及原版生成阶段或私有成员的注入需要在两个环境分别核对。

## 1. B · 天灾维度内调整两类生成物

- [x] 以实际 JAR 的 `javap -p -c -l` 输出核对 BWG 的 `ArchStructure`、`ArchConfig`、`ArchPiece`、`RoundedRock` 与 CorgiLib 的曲线实现。参考源码在开源模组目录的 `Oh-The-Biomes-Weve-Gone/Common/src/main/java/` 和 `CorgiLib/Common/src/main/java/`。记录描述符、随机采样顺序和调用位置。
- [x] 追踪 1.21.1 的 `ChunkMap.java:189`、`ChunkGeneratorStructureState.java:52–92,186`、`ChunkGenerator.java:466–487,571` 及定位路径。确认维度键取得时机，在天灾的放置状态建立索引前替换目标放置参数，校验定位与实际候选相同。不要修改共享注册表中的对象。
- [x] 按设计第 3 节落实参数。规划与分区块重建共用同一曲线和端点修正，核对序列化往返。圆石柱的稀有度与尺寸分别在放置与配置路径调整。对同类的其他资源保持原行为。
- [x] 公共判据放在 `worldgen/`，BWG 注入放在 `mixin/biomeswevegone/`，必要的原版注入放在 `mixin/minecraft/`，同步 `src/main/resources/beloong.mixins.json`。按仓库约定显式设置 remap，核对实际声明类与签名。避免客户端专属引用。维度上下文优先显式传递，若需线程局部变量，处理嵌套调用和异常退出。
- [ ] 用样本半跨、整 8 格、略小于或大于 8 格、零长度验证进度、端点和包围盒。逐个测试保留曲线。对照主世界和天灾的同种子结果，检查定位、区块保存重载与并行生成一致性。

## 2. C · 保护 11 座首领空岛

- [ ] 按设计第 4 节在整合包维护结构标签。核心从注册表读取标签，不复制一份硬编码名单。检查空标签、失效起点、可选条目缺失和标签重载。
- [x] 明确结构信息可读时机。对照 `ChunkPyramid.java:11–38`、`WorldGenRegion.java:113–131`、`StructureManager.java:50–74` 和 `ChunkGenerator.java:357,396`。在建立结构起点时不能假定邻区块已有全部起点。区分当前阶段的可读半径和可写半径。
- [ ] 检查邻区块引用指向的真实起点是否在依赖范围内。例如中心可读半径为 8 时，邻区块引用再偏 8 可能需要读到第 9 圈。不能依赖越界调用传入 false 就返回空值。对超大结构、负坐标和边缘无引用场景做专门测试。信息不足时采用设计中的保守处理，记录触发次数，防止大面积误杀。
- [x] 圆石柱在第一次写入前按完整形体检查所有相关区块。拱门核对直接写入区块的路径，拦截保护范围内的两轮写入。按实际目标方块及三维包围盒判断，保持无关生成物和岛下有净空的地貌。
- [ ] 用临时诊断记录生成来源、起点、目标区块、尝试写入与拦截数量、保护结构 ID。单独检查 FDBosses 自身地形改动，验证完移除诊断。不得通过清理既有方块模拟保护成功。

## 验收与回退

| 场景 | 判据 |
| --- | --- |
| 同种子新世界对照 | 分开统计拱门候选、成功起点、圆石柱筛选次数及实际放置数。核对参数生效且没有重复降密。保留繁茂石林景观。 |
| 强制构造碰撞 | 11 个目标分别覆盖拱门、圆石柱两种来源。测试岛心、六面边界、留空区、岛下、邻区块与负坐标。保护盒内两种来源成功写入数均为零，确认有真实尝试被拦。 |
| 王国竞技场与悬炉岛 | 复查王国竞技场跨区块石柱样式及开放战斗区。检查悬炉岛入口、锚点、炉体与底部，核对无拼图缺件或整区块切面。旧档只作取证。 |
| 维度与并发 | 同一进程交替生成主世界与天灾。多次改变区块进入顺序，在整合包并行生成环境复测，检查越界、卡死、跨维度污染和随机结果漂移。 |
| 存档兼容 | 覆盖仅保存起点、部分区块已生成、完全生成三类样本。旧起点重建无越界或新增接缝，已完成区块不被回写。 |

实施后执行 `./gradlew.bat build --rerun-tasks --no-build-cache`，核对 JAR 和 Mixin 清单。再运行 `./gradlew.bat runClient`，从 `run/logs/debug.log` 核实实际注入及功能表现。另记整合包实机结果。回退时配套恢复原核心和整合包标签，已落地的区块只能通过原存档备份恢复。

## 实施记录 · 2026-12-30

- 已完成依赖同步和方案文档。Gradle 的 `dependencyInsight --configuration runtimeClasspath --dependency oh-the-` 与 `writeClientLegacyClasspath --rerun-tasks --no-build-cache` 均退出 0，有 Gradle 弃用提示。两个新坐标的远程 JAR 与实例文件逐字节相同，其余三项前置的 SHA-1 与 Gradle 缓存一致。
- 第 1、2 项的生成逻辑和结构标签尚未实施。未构建或部署核心 JAR，未启动游戏。后续实施时补记构建、实机验收与计划外变化。

## 实施记录 · 2026-12-31

本次按用户授权落地第 1、2 项。上方 12 月 30 日记录仅反映当时的文档阶段。

| 路径 | 实现和升级时的检查点 |
| --- | --- |
| `DisasterChunkMapMixin`、`DisasterStructureStateAccessor`、`DisasterRandomStateMixin` | 在 `ChunkMap` 创建状态时检查真实维度键，标记该维度独有的 RandomState。替换该状态中繁茂拱门的结构集放置参数。升级核对 `ChunkMap.java:189` 和 `ChunkGenerator.java:144,273,472` 中生成和定位使用的索引。 |
| `ArchStructureMixin`、`DisasterArch`、`ArchPieceAccessor` | 保留原群系检查、结构注册身份、区块分件、材料与噪声。按 XZ 起点、高度、X 半跨与符号、Z 半跨与符号依次取样。拱顶至两端各自沿真实水平向量插值，末段截到终点，三维细分间距不超过配置步长。检查 BWG 的 `ArchConfig.GenerationConfig.generate` 和 `ArchPiece` 构造器。 |
| `ArchPieceMixin` | 在 `postProcess` 调用 `ArchGeneratorConfig.generate` 时过滤坐标，再进入两轮方块处理。新分件保存 `beloong:bounded_arch_v1`。无标记分件依靠原点所在区块的结构起点识别归属，保留旧曲线。 |
| `DisasterRockRarityMixin`、`RoundedRockMixin` | 对原版 `RarityFilter.shouldPlace` 的 chance 读取和 BWG `RoundedRock.place` 的 height 读取分别处理。圆石柱预检从原点向下 5 格、向上 35 格、水平向外 14 格。 |
| `DisasterIslandGuard` | 在地物阶段查目标区块引用和对应起点，不抢先读取未生成邻区块。拱门按分件逐坐标避让，当前阶段无法安全获取整座拱门覆盖的全部起点。可能在保护盒边界看见断面，需实机观察。 |

整合包只新增结构标签和替换核心 JAR。核心不内置第二份名单。正式包未新增配置节、调试开关或持久化缓存。旧存档已写入的方块保持原样。

### 开发端验证

2026-12-31 两次执行 `./gradlew.bat runClient` 均退出 0。第二轮于 00:10:54 结束。开发端为 NeoForge 21.1.236，使用独立临时世界、种子 144615 和整合包标签的临时副本。已从 `run/logs/debug.log` 确认 8 个新增 Mixin 生效。以下为临时探针的结果，测试世界已移出开发存档目录。

- 天灾放置索引返回 16/6，共享注册表仍为 8/2，主世界 RandomState 未标记。用相同随机序列各做 4096 次稀有度判断，天灾通过 531 次，主世界通过 1075 次。每次结果分别与 1/8、1/4 阈值一致。这是筛选测试，不能推算最终地物数量。
- 四条曲线各测七种跨度，包含零、7.99、8、8.01 格和历史样本的半跨。28 例端点和高度检查通过。区块 (−2, −2) 的测试拱门有 45 个分件，包围盒 Y 为 20 至 138，写入、重读、重新编码的结构 NBT 一致。
- 标签实际解析出 11 个结构。逐个使用真实结构注册对象和同一测试分件构造跨区块引用，检查八角边界、圆石柱从邻区块放置、拱门写入。11 组全部通过。保护开启时测试区域非空气方块净增 0，撤去保护后同一拱门分件净增 10,513。独立圆石柱正常放置，中心列最高新增方块相对原点为 +25。
- 移除新分件标记模拟旧数据，成功识别所属起点并避开保护区。此项未读取玩家原存档。以上碰撞测试使用构造的包围盒，未逐座生成整合包定制建筑。

### 构建与部署

00:11:08 执行 `./gradlew.bat build --rerun-tasks --no-build-cache`，Gradle 报告耗时 20 秒，退出 0。102 项测试通过，失败、错误和跳过均为 0。无显式 Java 编译警告，存在过时 API 和 Gradle 弃用提示。两次开发启动均早于正式构建，构建前已移除临时探针和开发标签。

正式产物为 `build/libs/beloong-1.1.10.jar`，已替换客户端实例 `mods/beloong-1.1.10.jar`，两者 SHA-256 均为 `6517ee2c500c0b2deaff1a89f4c502d0aca767ec09b59ee896bd67f8d63d7374`。归档完整性正常，8 个 Mixin 和所需类均在，未包含临时探针、测试标签或 BWG 依赖副本。旧 JAR 已暂存到核心工程 `build/bwg-backup-20261231/beloong-1.1.10.jar`，清理 build 前如需保留应另行归档。

### 整合包验收待办

1. 在新世界或未生成区域进入天灾，执行 `/locate biome biomeswevegone:lush_stacks` 和 `/locate structure biomeswevegone:lush_arch`。观察是否仍保留繁茂地貌，有无异常冲顶、断面和跨区块接缝。
2. 分别执行 `/locate structure fdbosses:malkuth_arena`、`/locate structure cataclysm:soul_black_smith`。优先检查靠近繁茂石林的样本，观察战斗区、入口、传送锚点和岛底。自然山体与岛底接触仍属后续高度校准问题。
3. 旧档新旧区块交界、不同并行生成顺序、超大结构最远引用及其他模组地形干预仍需观察。未在正式实例中运行游戏，未变更服务端。
