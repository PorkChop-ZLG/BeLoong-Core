# 白龙娘 NPC 接入方案

在化龙核心中新增公共 NPC `beloong:white_dragon`。中文显示名为「白龙娘」，英文显示名暂用 `White Dragon`。它沿用现有 NPC 基类的默认站桩和指令能力，可以通过 `/summon beloong:white_dragon` 或结构摆放。本轮范围包括实体、基础属性、模型渲染、动画、语言键和 NPC 标签。生成方式沿用「末」和「地黄龙」的惯例。剧情、对话、路线、进度、CG、分身、自然生成和刷怪蛋均留待有实际需求时再设计。

## 依据

- 「末」最初接入的提交是 `2672cbd`。现行的 `MoEntity`、`MoModel`、`MoRenderer` 和《末模型分析》记录了后续修正。白龙娘复用最小实体、模型和渲染器的结构。
- 本地 GeckoLib 参考源码在 `D:\Minecraft\开源模组参考文件\Geckolib`，分支 `1.21.1`，提交 `cce09809`。项目依赖的 JAR 声明版本为 4.9.3。
- GeckoLib 的 `GeoModel` 按代码指定的资源路径取模型、贴图、动画，再按动画名称查找。客户端重载会处理 `animations/` 下的 JSON。不存在的骨骼会在播放时跳过，非法表达式则会在更早的烘焙阶段使该条动画加载失败。模型尺寸和裁剪盒按实机观感确认。

## 1. 准备资源

源目录为 `D:\Desktop\白银城龙娘`，桌面源件保留。模型和贴图逐字节复制，动画在项目副本上做已批准的兼容调整。

| 源文件 | 项目内目标 |
| --- | --- |
| `white_dragon.geo.json` | `src/main/resources/assets/beloong/geo/white_dragon.geo.json` |
| `white_dragon.png` | `src/main/resources/assets/beloong/textures/entity/white_dragon.png` |
| `white_dragon.animation.json` | `src/main/resources/assets/beloong/animations/white_dragon.animation.json` |

几何为 1.12.0 格式，共 214 根骨骼，单根、无重名、无悬空父骨骼。PNG 为 512×512，与模型声明一致。项目副本只做以下处理：

1. `idle`、`run` 各有 8 处 YSM 翅膀跟随表达式。把对应角度分量替换为中性值 `0`，保留骨骼和普通关键帧。
2. `fly` 的 11 处 YSM 动态项同样取中性值，保留原表达式中的基础角度和其他可用关键帧。
3. `sneak`、`sneaking` 各有一条含非法赋值的 `molang3` 轨道，模型中没有这根骨骼，只移除这两条轨道。
4. `attack` 在 `RightArm` 上有依赖 `ctrl.run` 的三处角度，采用原动画已有的普通攻击分支。对其他缺失骨骼的轨道，沿用 GeckoLib 的跳过规则。
5. 移除 `attack` 和 `jump` 中普通 NPC 控制器不会执行的声音及自定义指令标记，骨骼动画保留。

已用项目 GeckoLib 4.9.3 的实际动画烘焙方法比较原件和临时适配稿。原件可烘焙 6/11 条，适配稿可烘焙 11/11 条。游戏内的姿势、翅膀表现和过渡还需验证。

## 2. 注册基础 NPC

- 新增 `src/main/java/com/zonlong/beloong/entity/WhiteDragonEntity.java`，继承 `NpcEntity`，沿用 `createNpcAttributes()` 和已有的 `idle`、`walk`、`run`、`fly`、`attack` 动画名。
- 新增 `src/main/java/com/zonlong/beloong/client/model/WhiteDragonModel.java` 和 `src/main/java/com/zonlong/beloong/client/WhiteDragonRenderer.java`。模型类绑定三条资源路径，渲染器继承 `NpcRenderer`。先以约两格高的人形为目标，碰撞箱从现有「末」的 `0.6 × 1.8` 起步。按客户端实测调整渲染比例、脚底位置和裁剪范围。
- 在 `registry/ModEntities.java` 注册 `WHITE_DRAGON`，在 `registry/ModAttributes.java` 挂接属性，在 `BeLoongCoreClient.java` 注册客户端渲染器。保持注册和物理行为与现有普通 NPC 一致。
- 在 `src/main/resources/data/beloong/tags/entity_type/npcs.json` 手动登记 `beloong:white_dragon`，在中英文语言文件中添加 `entity.beloong.white_dragon`。

## 3. 验证

1. 比对模型和 PNG 的 SHA-256，确认桌面原件和项目副本一致。确认项目动画的 11 个名称、保留轨道和已适配的值符合计划。
2. 用项目 Gradle Wrapper 执行 `./gradlew.bat build --rerun-tasks --no-build-cache`。核对 JAR 中的实体、模型、渲染器、三份资源和语言键，并检查 NPC 标签和双语键一致。
3. 在独立测试存档用 `/summon beloong:white_dragon` 召唤。核对中文名、材质、体型、脚底位置、站桩待机和重登后的存在性。用现有 NPC 命令检查走路、加速后的奔跑、飞行切换和攻击动画。移动镜头检查翅膀是否提前被裁剪，核对 GeckoLib 日志里有无该模型的资源或动画加载失败。
