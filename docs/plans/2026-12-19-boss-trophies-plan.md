# Boss 战利品奖杯实施与验收计划

2026-12-20 · 依据[设计 V1 修订 rev 3](2026-12-19-boss-trophies-design.md)。作者已实测全部奖杯，反馈原初受火者外观异常。分发改版与外观修复已部署，待实机复验。第五至七节保留旧版本记录。第八节取代旧版发奖方式和原初受火者的模型数据。

## 一、核对来源并制作样板

- [x] 原版、永恒星光各三位，作者确认，合计 28 座。
- [x] 按实装 JAR 逐个记录实体类型、代表姿态、贴图与发光层、装备、最终结算入口及可选依赖。依赖通过远程 Maven 解析。可选模组缺席时不得导致类加载崩溃，公共代码不引用客户端模型类。
- [x] 在核心既有注册体系加入共享奖杯方块、物品及客户端静态模型烘焙逻辑。已完成四座样板及开发客户端首次加载验证。资源重载、普通区块渲染、发光、方块四向、回收、名称与手持视角待作者实机验收。

| 样板 | 首要验收点 |
|---|---|
| 末影龙 | 颈尾姿态、展翼、相邻区块边界与物品栏裁剪 |
| 焰魔 | 武器、盾牌、亮纹，特殊 Java 模型静态化 |
| 死者之王 | 普通苏醒姿态、装备、两种本体共用同一奖杯 |
| 雕刻家 | 多层骨骼变换、装备与遮挡，试炼和击败分别验证 |

- [x] 记录作者对样板的实机反馈，再逐项完成其余 24 座。无法完整还原的部件单列，不用头颅、二维图片或动态实体渲染替代。

## 二、模型、物品与结算

- [x] 按设计逐项核对注册、双语名称、金色名称、64 堆叠、方块状态、采集掉落与完整三维物品模型。检查同类模型共享与缓存释放。
- [ ] 实机按设计第 5.5 节复验每次合资格结算各一座，抢夺不增量。公共奖励、个人奖励与容器开箱分别计数。检查原有战利品、经验、进度和个人奖励。
- [x] 只对普通死亡掉落中已有的奖杯一次性设置高亮、无重力、零初速与常规伤害保护。统一使用原版防火属性。个人奖励、特殊发放和容器取物保留上游寿命与保护。
- [x] 编译、打包和开发客户端启动分别记录结果。若涉及 Mixin，核查本次 `run/logs/debug.log` 的实际混入记录。检查成品 JAR 中资源和类，验证专服不加载客户端代码。

## 三、整合包财宝接入

- [x] 在整合包 `kubejs/data/beloong/beloong/treasure_growth/other_treasure.json` 中按正式注册 ID 增加 28 项，修改暮色五金三银和逆卡巴拉三项，保留任务羊 50。每种上限 1，不写预留项。
- [ ] 核对 JSON 可解析、ID 唯一、其他条目未改变。当前清单新增价值 10,150，旧奖杯调整后 4,400，总计 14,550。验证同款第二座不加值，移除最后一座后扣除相应价值。比较休息区内外、重载前后、客户端提示与服务端实际计算。
- [x] 不调整 FTB。待奖杯完成后另行确认任务修改内容和时机。

## 四、实机验收清单（rev 3 待复验）

| 编号 | 场景 | 通过判据 |
|---:|---|---|
| 1 | 白天、黑暗、开启及关闭光影 | 身体、装备、发光部件齐全，无底座、动作、名称牌、粒子或全身异常发亮 |
| 2 | 四向放置、相邻密集摆放、跨区块观察 | 面向正确，模型无意外消失，正常选取和挖掘，生存回收一座 |
| 3 | 背包、JEI、左右手第一和第三人称、展示框、地面 | 三维完整，比例自然，无遮挡主体或明显越界 |
| 4 | 普通死亡掉落，高空击败、普通攻击、爆炸、仙人掌、火和岩浆 | 首次掉落高亮且悬浮，无随机抛飞。常规伤害不销毁，仍能拾取 |
| 5 | 玩家按 Q、拾取后再丢弃、挖掘回收 | 普通有重力掉落，无描边、无继承的额外无敌，仍防火和岩浆 |
| 6 | 在加载区内分别保留三类掉落物至正常寿命结束 | 均按实例正常规则过期，无永久实体 |
| 7 | 28 个不同奖杯、100 个混合奖杯、500 个复杂奖杯 | 固定场景和视角，用空场及相同布置对照，分别记录开关光影时的帧时间、内存、显存、区块重建和 spark 数据，检查重复重载后有无持续增长 |

收尾分别记录编译、打包、开发端、整合包部署、作者验收和两仓 Git 状态。不得用编译或离线检查代替实机验收。

## 五、首批执行记录 · 2026-12-19

已部署到整合包，等待作者验收。仅涉及四个样板和相应掉落。其余 24 座、财宝 JSON 和 FTB 任务未动。

| 奖杯 | 获取命令 | 单个朝向烘焙四边形数 | 优先检查 |
|---|---|---:|---|
| 末影龙 | `/give @s beloong:ender_dragon_trophy` | 373 | 眼睛、翼膜、腿部和尾弧，返航死亡演出结束后只掉一座 |
| 焰魔 | `/give @s beloong:ignis_trophy` | 464 | 正面剑盾与光照，第一人称持物比例 |
| 死者之王 | `/give @s beloong:dead_king_trophy` | 105 | 普通形态亮眼和副手血杖，两种本体同奖杯 |
| 雕刻家 | `/give @s beloong:sculptor_trophy` | 410 | 开掌、背杖与衣物，试炼完成不额外发奖杯 |

- `BossTrophies` 通过现有方块、物品注册器注册。三种常规主体在 `LivingDropsEvent` 追加实体，末影龙仅在 `EntityLeaveLevelEvent` 的 KILLED 分支生成。均设置原版无重力、高亮、零初速和常规无敌，保留默认寿命。方块回收使用独立战利品表。
- `client/trophy` 使用临时顶点缓冲和普通静态烘焙模型，无常驻实体。按贴图透明区域剔除空面并剔除退化面。末影龙复用原版模型层，死者之王和雕刻家解析独立的 GeckoLib 几何。焰魔以灾变 3.33 的 `Ignis_Model.getAllParts` 顺序调整持盾分支，升级时复核 6、10、16、17 号部件和盾牌贴图。其原始渲染器采用方块光 15，本期沿用该值并保留方向明暗，未改变周围方块亮度。
- 首次编译的几何加载器泛型和法线参数错误已修复。临时离线预览发现的后腿、背杖位置及焰魔持盾姿态已调整，背包投影居中。改用原生 BufferBuilder 后 Sodium 顶点写入警告消失。已从源码及交付 JAR 移除临时导出逻辑。离线预览位于本机 `build/trophies-samples.png`，各图独立缩放，仅供外观参考。
- 21:39 执行 `.\gradlew.bat build --offline --console=plain --rerun-tasks --no-build-cache -I build/trophy-package.gradle`，用临时初始化脚本排除本地编辑器的根目录 `spyglass.json`。退出码 0，Gradle 报告 8 秒，编译警告 0，有弃用 API 提示和 Gradle 10 兼容提示，测试任务为 NO-SOURCE。双语脚本通过，418 键一致。
- 21:40 最终 `.\gradlew.bat runClient --offline --console=plain` 退出码 0，51 秒。开发端加载到着色器初始化完成后正常关闭。四种均各烘焙五次（四向和物品），奖杯相关警告和错误均为 0。开发端 latest.log 共 221 条 WARN、333 条 ERROR，其中 306 条为 FTB 实体图标设置，其余涉及声音、资源路径、GeckoLib 动画和 LowDragLib2。未进入世界，未验证掉落、光影表现、专服或性能。
- 核对 `build/libs/beloong-1.1.3.jar` 归档完整性、模型引用、上游贴图、四方向、回收表及双语键。相对实例原包新增 27 项、修改 5 项、无删除。备份于 `D:/Minecraft/tools/boss-trophies-20261219-2140/beloong-1.1.3.jar`。已更新整合包 `mods/beloong-1.1.3.jar`，SHA-256 与构建产物一致，值为 `E740667BE39BA36696C4BF6577A5DC948EE43BFB1F245D4287338073146E94CB`。核心 master 和整合包 dev 均未提交。

## 六、样板尺寸复验 · 2026-12-19 修订 rev 2

作者实测第一版后认可外观，提出统一完整方块碰撞并放大摆放、掉落和手持模型。已按设计第 4 节执行，保持 ID、姿势、底部偏移、贴图与战利品逻辑不变。第二轮已部署，等待实机复验。

- 删除逐个设置的宽高与形状，继承完整方块选取和碰撞，保留非遮挡渲染。末影龙、焰魔、死者之王、雕刻家依次放大 1.70、1.35、1.30、1.50 倍。
- 新增共享父模型 `beloong:block/trophy_display`。掉落物、左右手两种视角与展示框统一为放置尺寸的 50%。每种 GUI 以旧缩放除以放大倍数，并按底部锚点与俯角补偿位移。用新旧 JAR 的模型变换比较，按 16 像素图标计算的包围盒角点误差均小于 0.00001 像素。
- 22:27 执行 `.\gradlew.bat build --offline --console=plain --rerun-tasks --no-build-cache -I build/trophy-package.gradle`，退出码 0，24 秒，编译警告 0，保留弃用提示。测试任务为 NO-SOURCE。新旧 JAR 比对仅新增共享父模型，更新四个模型和三个相关类文件。
- 22:27 至 22:29 执行 `.\gradlew.bat runClient --offline --console=plain`，退出码 0，84 秒。四种模型各烘焙五次，面数同第一版。开发客户端日志 `build/trophy-resize-client.log` 有 221 条 WARN 和 333 条 ERROR，奖杯相关均为 0。开发端加载检查未进入世界。
- 22:33 第一版备份到 `D:/Minecraft/tools/boss-trophies-20261219-before-resize/beloong-1.1.3.jar`。整合包 `mods/beloong-1.1.3.jar` 已替换，SHA-256 与新构建一致，为 `B0FAF3AF00B6B451DB3135B6DFA1EE0CC5192A2782FC49D14F5B7E10279F9D9C`。两仓均未提交。
- 复验沿用第五节命令。检查能否站在整格顶面、边角能否选中、相邻方块是否缺面。重点查看末影龙翼尾和焰魔剑盾的越界展示、手持遮挡、地面掉落及展示框比例，确认背包和 JEI 的图标保持第一版效果。

## 七、全量实施（2026-12-20）

作者确认第二轮样板后，同意按原标准补齐剩余 24 座。样板的四份模型 JSON 与共享展示变换保持不变。所有奖杯都使用完整方块碰撞、静态烘焙、无底座和统一非 GUI 展示比例。新增 GUI 参数按所选角度的顶点投影计算，武器外缘以物品轮廓为准。

| 模组 | 展示取舍与结算 |
|---|---|
| 原版 | 凋灵三个头朝向略有差异。监守者保留触须、胸口与亮纹。两者走普通掉落，末影龙保留最终击杀移除判定。 |
| 永恒星光 | 复用 0.9.2-hotfix 的模型层及贴图。守门人持剑，月藤巨物睁眼，星光傀儡保留发光层。三者共用 `ESBoss.bossDefeat()` 最后一个返回点，跳过重复结算的提前返回。 |
| 灾变 | 利维坦尾部弯曲，咒翼灵骸收翼持双锤，斯库拉只保留手持锚。八座均走普通掉落。 |
| 祸乱鬼魅 | 暗夜巫妖实体路径为 `lich`，奖杯为 `night_lich_trophy`。持书执杖，虚空之花展开。四座均走普通掉落，在暗夜巫妖的普通掉落物布局完成后才追加奖杯。 |
| 铁魔法与附属 | 原初受火者持镰。其 `FireBossEntity.dropAllDeathLoot` 不触发普通掉落事件，改在 `tickDeath` 发放个人战利品后的 `KILLED` 移除发奖。黑暗二重身用原始黑色外观，固定施法姿势，不复制玩家装备。普通掉落中排除 `isClone` 分身。死者之王保留第一批行为。 |
| Mowzie 的生物 | 钢铁守护者苏醒持斧，霜冻巨兽睁眼，太阳鸟在面具后方挂点保留静态发光球，省去动态透明光晕。死亡演出后由上游发出普通掉落事件。 |
| 传奇怪物 | 云筑魔像采用战斗外观。堕落圣骑收翼持剑盾。湮灭构造体使用完整护甲形态。三座均走普通掉落。 |

模型来源、纹理及尺寸见 `src/main/resources/assets/beloong/models/block/*_trophy.json`，实体映射见 `trophy/BossTrophies.java`。临时预览与验证程序只用于开发环境，不随核心发布。

### 验证与部署

- 00:29 至 00:30 执行 `.\gradlew.bat runServer --offline --no-configuration-cache -I build/trophy-server.gradle --console=plain`。测试目录为 `build/trophy-dev`，独立临时世界，仅绑定本机。初始尝试受开发目录 Sodium 客户端引导和独立目录缺少 FTB 前置影响。后续在临时脚本中通过 FTB Maven 补齐 Library 和 Teams。最后一轮退出码 0，62 秒，46 条 WARN、35 条 ERROR，未见奖杯相关错误。验证代码在临时源码目录，正式 JAR 中已排除。
- `build/trophy-server5.log` 记录 28 种奖杯注册、完整碰撞、挖掘回收、防火、堆叠及结算检查。18 个普通目标直接调用死亡方法。原初受火者、黑暗二重身和 Mowzie 四个目标推进死亡计时，分别在 160、20、110、74、9、20 刻确认各掉一座。黑暗二重身另测未到终局阶段与分身事件，均不发奖。末影龙模拟击杀移除事件。永恒星光三个目标分别连续调用两次胜利结算，均只生成一座。验证不代替完整战斗、多人或整合包实机验收。
- 00:30 执行 `.\gradlew.bat build --offline --console=plain --rerun-tasks --no-build-cache -I build/trophy-package.gradle`，退出码 0，11 秒，零编译警告，保留弃用提示，常规测试任务 NO-SOURCE。核对成品 28 套四向方块状态、模型、物品与回收表，52 个图集来源，四个样板的 JSON 未变。双语检查通过，442 个键一致。
- 00:30 至 00:31 执行 `.\gradlew.bat runClient --offline --console=plain`，退出码 0，75 秒。28 座各完成四个朝向和物品共五次烘焙，单朝向合计 7743 个四边形。`run/logs/debug.log` 已确认 `Mixing eternalstarlight.ESBossMixin`。开发客户端有 221 条 WARN、403 条 ERROR，其中较四座样板增加的 70 条来自 FTB 地图缺少永恒星光实体图标设置，未见奖杯相关警告与错误。已检查多角度离线预览，未进入整合包世界。
- 00:30 至 00:31 部署到整合包 `mods/beloong-1.1.3.jar` 和 `kubejs/data/beloong/beloong/treasure_growth/other_treasure.json`，原文件备份在 `D:/Minecraft/tools/boss-trophies-20261220-before-full/`。部署后 JAR 的 SHA-256 为 `8570117A35385F3B33C01C8C7ACEEDD58D76D4581E22DEE9CB0BF87B2DCECE23`，与构建一致。财宝新增 28 项，调价 11 项，40 座合计 14550 点，每种上限 1，任务羊与所有非奖杯条目未变。FTB 未修改。
- 重启整合包后检查共享展示比例、特殊姿态、掉落和休息区计分。优先复验守门人二次挑战、原初受火者死亡演出、黑暗二重身分身及重复摆放。四座样板命令见第五节。

### 新增 24 座验收命令

| 奖杯 | 获取命令 | 单朝向四边形数 |
|---|---|---:|
| 凋灵奖杯 | `/give @s beloong:wither_trophy` | 54 |
| 监守者奖杯 | `/give @s beloong:warden_trophy` | 77 |
| 守门人奖杯 | `/give @s beloong:the_gatekeeper_trophy` | 153 |
| 月藤巨物奖杯 | `/give @s beloong:lunar_monstrosity_trophy` | 60 |
| 星光傀儡奖杯 | `/give @s beloong:starlight_golem_trophy` | 82 |
| 下界合金巨兽奖杯 | `/give @s beloong:netherite_monstrosity_trophy` | 480 |
| 末影守卫奖杯 | `/give @s beloong:ender_guardian_trophy` | 192 |
| 先驱者奖杯 | `/give @s beloong:the_harbinger_trophy` | 256 |
| 利维坦奖杯 | `/give @s beloong:the_leviathan_trophy` | 521 |
| 远古遗魂奖杯 | `/give @s beloong:ancient_remnant_trophy` | 413 |
| 咒翼灵骸奖杯 | `/give @s beloong:maledictus_trophy` | 202 |
| 斯库拉奖杯 | `/give @s beloong:scylla_trophy` | 400 |
| 下界铁掌奖杯 | `/give @s beloong:gauntlet_trophy` | 252 |
| 黑曜巨石柱奖杯 | `/give @s beloong:obsidilith_trophy` | 38 |
| 暗夜巫妖奖杯 | `/give @s beloong:night_lich_trophy` | 1188 |
| 虚空之花奖杯 | `/give @s beloong:void_blossom_trophy` | 198 |
| 原初受火者奖杯 | `/give @s beloong:fire_boss_trophy` | 385 |
| 黑暗二重身奖杯 | `/give @s beloong:dark_doppelganger_trophy` | 58 |
| 钢铁守护者奖杯 | `/give @s beloong:ferrous_wroughtnaut_trophy` | 241 |
| 霜冻巨兽奖杯 | `/give @s beloong:frostmaw_trophy` | 312 |
| 太阳鸟奖杯 | `/give @s beloong:umvuthi_trophy` | 310 |
| 云筑魔像奖杯 | `/give @s beloong:cloud_golem_trophy` | 107 |
| 堕落圣骑奖杯 | `/give @s beloong:posessed_paladin_trophy` | 208 |
| 湮灭构造体奖杯 | `/give @s beloong:the_obliterator_trophy` | 204 |

## 八、分发改版与原初受火者修复（2026-12-20，rev 3）

### 实施范围

- [x] 整合包 `kubejs/data/` 新增一份全局列表、29 份战利品修改器、28 张附加表。雕刻家击杀和试炼成功共用一张表。监守者、末影守卫、焰魔、利维坦、咒翼灵骸原有的整合包表均保留。未改财宝和 FTB。
- [x] 核心移除永恒星光胜利 Mixin、主动创建奖杯、移除补发与分身条件。保留方块回收、物品防火和普通死亡掉落实体的展示保护。暗夜巫妖奖杯独占圆心。
- [x] 原初受火者恢复普通形态本体材质，去除错误的全身火焰遮罩。按右手骨骼与第三人称物品模型烘焙镰刀。保留主体高度 1.42 格与离地 0.02 格，按新轮廓重算 GUI 取景。

### 开发环境验证

均在核心仓库使用 `.\gradlew.bat`。开发端两组命令均带 `--offline --no-configuration-cache --console=plain`，使用临时测试源码。每轮退出码均为 0。日志位于本机 `build/`，临时探针未进入成品。

| 本机时间 | 任务和日志 | 用时 | WARN / ERROR | 结果 |
|---|---|---:|---:|---|
| 01:37–01:38 | `runClient -I build/r3-client.gradle`，`r3-client.log` | 72 秒 | 220 / 403 | 导出烘焙网格，对照旧版和实装贴图检查 |
| 01:39–01:40 | `runServer -I build/r3-server.gradle`，`r3-server.log` | 55 秒 | 46 / 34 | 28 种奖杯、29 个奖励入口、23 种死亡结算全部通过 |
| 01:41–01:42 | 同一客户端任务，`r3-gui.log` | 69 秒 | 220 / 403 | 修改 GUI 后复测，放大图标无裁切 |
| 01:42–01:43 | 同一服务端任务，`r3-reload.log` | 65 秒 | 48 / 65 | 重载后重复全量检查，追加个人箱袋、公共奖励、容器、仆从及游戏规则检查 |

客户端 28 座各烘焙四向和物品，共 140 个模型，单朝向合计 7625 个四边形。原初受火者每个模型由 385 面降至 267 面。实际采样 `tyros` 和 `decrepit_scythe`。本机 `build/tyros-review.png` 上排为旧版，下排为修复版，各视角独立缩放。`build/tyros-gui.png` 为开发客户端临时绘制的放大图标与模型。已核对 `run/logs/debug.log` 无旧 Mixin。

服务端使用独立测试世界中的同一批 58 个 JSON。每张目标表用三组幸运值抽取，重载后无叠加。23 种死亡路径直接调用死亡方法，部分推进死亡计时。21 种普通掉落具有展示保护，两种铁魔法奖励沿用上游行为。另验空掉落集合不补发、挖掘回收、防火、堆叠、完整碰撞和暗夜巫妖圆心与 1 至 8 件环形布局。

- 两名模拟玩家分别走三种永恒星光奖励箱的待弹出物品列表及原生开袋流程。守门人挑战记录为零的袋子无奖杯，有记录时每人一座。
- 铁魔法公共池使用三个参与者 UUID，普通与不祥模式各一座。祸乱鬼魅两种容器表各用 12 个种子填充 27 格容器，每次一座。黑暗二重身仆从和关闭 `doMobLoot` 后的凋灵均无奖杯。
- 客户端错误主要来自 FTB 实体图标、音效与动画资源。服务端错误涉及开发端缺少的方块、配方、客户端类及生成位置注册，重载时部分重复。未发现奖杯、修改器或对应模型报错。

### 构建与部署

01:43:48–01:43:59 运行 `.\gradlew.bat build --offline --console=plain --rerun-tasks --no-build-cache -I build/trophy-package.gradle`。退出码 0，10 秒，编译警告 0，保留弃用提示，常规测试任务 NO-SOURCE。双语 442 个键、占位符和颜色码一致。与旧版比较，10 个 JAR 条目有变化，均在本次范围内。确认无测试类、旧 Mixin、分发 JSON 和 `spyglass.json`。

01:44 部署到 `D:/BeLoong/.minecraft/versions/BeLoong/`。核对 `mods/beloong-1.1.3.jar` 与构建 SHA-256 均为 `4F0AC0C421BCF5E495BFDF68895BC68B27197F67B35153D91ABE367331517E91`，58 个整合包 JSON 与测试数据逐文件一致。旧 JAR 与新增文件清单在 `D:/Minecraft/tools/boss-trophies-20261220-before-r3/`。两仓均未提交。

- [ ] 整合包完全重启后使用 `/give @s beloong:fire_boss_trophy` 检查兜帽、肩甲、握镰与图标，复验放置、左右手、掉落物和光影。
- [ ] 在整合包实际世界跑设计第 5.5 节的完整战斗与领取场景，特别是 Lootr 多人接管、末影龙返航、雕刻家试炼、永恒星光个人归属和暗夜巫妖圆环。开发端测试没有覆盖完整整合包环境。
