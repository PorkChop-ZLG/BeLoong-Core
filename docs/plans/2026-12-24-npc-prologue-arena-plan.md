# 化龍序章 N14–N17 技术实施计划

**现行 rev 2 · 2026-12-24 · 已实现，部署与分项证据见 §12 和验收表**

[设计、分幕和台词](2026-12-24-npc-prologue-arena-design.md) · [验收与交付记录](2026-12-24-npc-prologue-arena-acceptance.md) · [基线总设计](../NPC系统总设计.md) · [上一轮计划](2026-12-24-npc-prologue-tutorial-plan.md)

交付目标为一个正常非和平生存新档从 N00 连续玩到 N17 清晨。开发方承担实现、资产、自动化、实机、整合包部署与复核。作者只需要走一次主线。当前三份文档由主负责人独立编写，**实施阶段才派子代理**。下列新字段、代码类名、测试和命令标为拟建的部分须在对应阶段落地，不能当作已存在的 API 或通过记录。

## 1. 交接基线与分工

| 缩写 | 路径及编写时观察 |
|---|---|
| C | `D:\Minecraft\BeLoong-Core`，master，`7f855f6`，N00–N13 已由作者验收 |
| J、R、T | `C/src/main/java/com/zonlong/beloong`、`C/src/main/resources`、`C/src/test/java/com/zonlong/beloong` |
| I | `D:\BeLoong\.minecraft\versions\BeLoong`，dev，`2482c373`。剧本和地图已在工作树内。实例有其他会话的语言、进度、结构效果、配置和变更日志修改 |
| D、S、A | `I/kubejs/data/beloong`、`D/beloong`、`I/kubejs/assets/beloong`。双层 beloong 用于核心数据目录。ChatBox 和进度放 D 下 |
| B | `D:\Blender\BeLoong_Portraits`，main，`f181a8e`。已有未提交的白龙、末 blush 及工具变更，按工作树继续 |
| DS | `D:\Minecraft\开源模组参考文件\DragonSurvival\src\main\java\by\dragonsurvivalteam\dragonsurvival` |
| FD | `D:\Minecraft\开源模组参考文件\FDLib\src\main\java\com\finderfeed\fdlib` |

Java 21。C 用项目 Wrapper，NeoForge 21.1.236。I 为 Minecraft 1.21.1、NeoForge 21.1.268。核心现为 1.1.4，交谈协议 7。编写时 I 有 Dragon Survival 2.0.78、FDLib 1.0.9、ChatBox 1.1.6.4、东方秘术 1.1.5、LockDown 1.1.1、Iris 1.8.14-beta.1。启动实施时以磁盘为准，现场记实际版本。参考源码只读，实际 JAR 供只读核查。构建依赖必须经远程 Maven，优先 CurseMaven。禁用本地 JAR 依赖。三仓 Git 由作者提交。

### 1.1 实施顺序

负责人先固定输入、定义公共接口、分配独占文件。建议每批最多两名子代理。总工独占公共注册、网络协议、剧本解析、共享语言和最终实例写入，负责跨模块验收。代理只改分配的文件，保留其他人的工作，不相互回退，不同时操作同一实例或抢构建目录。

| 批次 | 主负责人 | 实施代理 A | 实施代理 B | 出口 |
|---|---|---|---|---|
| P0、P1 | 版本、判据、数据契约、基线样本和测试 | 暂不派 | 暂不派 | 明确共同输入输出、异常边界 |
| P2–P4 | 剧情衔接、注册、共享类、路线采样、索敌 | P2 技能服务与 DS 面板、对应测试 | P3 战斗会话、实体和标识、对应测试 | N14、N15 单幕可跑，失败循环可测 |
| P5、P6 | StoryTime、CG 生命周期、真实玩家、物品动作 | P5 末的三段动画与骨骼检查 | P6 Blender 清晨立绘、源工程和新导出文件 | 360 tick 试拍，早餐发奖对齐 |
| P7、P8 | 合并实例数据、构建验证、正式部署和记录 | 按实测问题复测所辖部分 | 按实测问题复测所辖部分 | 新档走到清晨，报告缺项，等待作者验收 |

P2 和 P3 只通过 P1 的技能查询及重试恢复接口互相调用。P4 先具备场内坐标才能实跑 P3。P5 的镜头依赖动画长度、R8 落点和状态入口。P6 可先用工作树资源验证页面，交付前换为新图。避免将全部数据推迟到最后，每项用隔离测试实例的小样验证，P7 汇总为正式数据。

## 2. P0 · 固定基线与测试样本

1. 三仓分别运行 `git status -sb`、`git rev-parse --short HEAD`，核对当前修改。记录 `gradle.properties`、远程依赖、实际 NeoForge、mods 文件名和 SHA-256。已有改动尤其是 `A/lang/{zh_cn,en_us,vi_vn}.json` 逐键合并，不能用 Git 里的旧文件覆盖。不要切回 NPC 工作树。
2. 复核 `I/config/lockdown.toml`、`I/template/dimensions/beloong/loong_palace/region/`。本次只读基线如下。若作者更新地图，按区块实物复测，不能直接恢复旧哈希。
   - `r.-1.0.mca` — `DFA91DC11DCDF8B33E3E0035F189DB1449186DA561825FF91F857A2DD81A1CD3`
   - `r.0.0.mca` — `8B8276E087135780A21ED0A23C2341DEAD9A765A559807584852CBFCEE3C7036`
   - 可复用 `C/src/test/python/check_flight.py` 的 Palace 离线读区块。查中心、信标、砂岩、两条路线和财宝堆的分层高度。旧刷怪笼、告示牌、命令方块及其方块实体均须不存在。新档看一次光照和地面。空开发龙宫不能用来判定场景。
3. 复制正式模组与新档模板到独立测试环境。保留正式选项、绑定、原存档、FTB、商店库存、个人文件。隔离世界覆盖非和平、默认生存、化为幼年以太龙。记录技能、快捷栏、目标进度、背包、维度和初始时间。取已验收的 N00–N13 作为回归基线。
4. 按验收 ID 先写失败用例或记录现版缺失行为。建议新建 `C/src/test/python/check_arena.py`、`check_rest_scene.py`，在 T 新建 `tutorial/ArenaLessonTest.java`、`client/tutorial/AbilityGuideTest.java`、`npcstory/StoryMorningTest.java`。纯逻辑测次序、判定和布局，真实 DS、FDLib、时间与光影以客户端结果为准。不要用源文本搜索代替行为证据。
5. 优先验证三个风险。在真实包中确认首次风息成功的服务端时点，确认第二槽移动的原生同步，确认真实幼龙在 FDLib 第三方镜头内可见且调整坐标后仍保持休息。用实际签名校验参考源码，必要时 `javap -p -c -l`。结果记录在 §12。

## 3. P1 · 数据结构、教学会话与剧情衔接

### 3.1 改动入口

| 路径 | 实施动作 |
|---|---|
| `J/tutorial/TutorialDefinition.java`、`TutorialRuntime.java` | 在原 goal、steps、guide、mode、timeout 上增量扩展。保留旧定义兼容和单玩家前台占用，战斗参数只跟对应目标走 |
| `J/npcstory/NpcScripts.java`、`StoryProgress.java`、`StoryTutorial.java` | 继续按顺序、visit、round、lessonDone、required hint 驱动。增加新目标判据和清理入口。保持剧本重载先校验再发布 |
| `J/npcstory/ScriptTalk.java`、`ScenePlayback.java`、`NpcActions.java` | 两个直接 F 结果、失败场景、开场选项和校验后的指定页动作。复用一次性发放记录 |
| `J/tutorial/TutorialPayload.java`、`J/client/tutorial/TutorialOverlay.java`、`GuideFrame.java`、`GuideRenderer.java` | 补技能 ID、槽位、两处高亮、箭头、标记归属和关闭回执所需的最少信息。旧商店和 JEI 引导保留 |
| `J/BeLoongCore.java`、`BeLoongCoreClient.java` | 统一注册。客户端控件、相机与渲染不从公共类直接加载。协议现为 7，若更改线上结构则集中升至下一未用版本，两端同步 |

### 3.2 拟定数据契约

新字段集中在现有教程和剧本，服务器拥有最终判断权。示例如下，方位边界由 P4 模板实测。例中 `goal` 只展示目标子对象，完整文件还需 steps、mode、guide、timeout。

```json
{
  "type": "arena_combat",
  "ability": "dragonsurvival:iss_jade3",
  "advancement": "beloong:beloong/wind_sword",
  "entity": "minecraft:creeper",
  "spawn": [0.5, 65.0, 203.5],
  "bounds": [-18, 63, 185, 18, 80, 221],
  "grace_ticks": 40,
  "retry_scene": "beloong:prologue/creeper_retry",
  "nonlethal_explosion": true
}
```

| 新目标类型（拟） | 输入 | 完成与保持 |
|---|---|---|
| `ability_cast` | `ability`，可选 `refresh` 和 `fallback_slot: 0` | 本人本幕真实释放后置位，跨幕不沿用旧标记 |
| `ability_slot` | `ability`、`slot: 1`、`wait_for_close: true` | DS 服务端槽正确与客户端已关窗同时满足。关闭快于同步时下一次检查重算 |
| `arena_combat` | 上例，猪使用 `minecraft:pig`、风息及猪进度，准备 0、非致死关闭、失败段 `pig_retry` | 入场、在场、失败后均只读本人已获进度。服务端保存本次尝试的归属与实体身份 |
| `treasure_rest` | 东南堆受限区域、财宝方块和真实休息 | 玩家站在目标堆且在休息 |
| `treasure_wake` | 已完成本次 CG 的书签、当前休息 | 有效完播转到 wake 且休息已结束，清晨目标已接管 |

- 原生技能 ID 必须可解析，槽位 0–3，实体须是可生成生物，区域六个有序有限数，出生点位于区域，准备 tick 非负。进度、路线、CG、对话、选项出口、翻译键和目标唯一可解析。非法数据明确报文件与字段，不能替换正在用的有效剧本。按现有加载期能取得的注册表分层校验。
- `NpcScripts.java:243–259` 限定 `hold` 只能在最后一幕，`event` 只收隐藏进度。`StoryProgress.java:161–195,262–338` 会重置隐藏事件并在阶段结束时顺序前进。两项公开击杀进度走教学只读查询，**不得填入 event，不得撤销或手工发放**。无需递归重进整幕或新增通用跳转语言。
- 教学沿用 `StoryTutorial.current` 和 `TutorialRuntime.Session`。所有回执以本人、当前 visit、有效剧情和必要的序号为准，客户端只报告界面、操作与已有演出回执。隐去教学时移除标记。主线 hint 与战斗失败回调互斥。旧 visit、目标或窗口回执一律忽略。
- N16 玩家先开口的特殊页见 P6。N17 奖励只由服务端确认页面后执行。故障时不能直接用 ChatBox 指令推进、授予进度或发奖。

## 4. P2 · 忘忧露、施法与原生技能面板

1. 从 `J/item/effect/WorryFreeDewItem.java:147–222` 抽出公共刷新服务。保留补全、等级刷新、校验、正在施法时延后同步逻辑。物品继续自行处理反馈与瓶子，剧情静默调用。第一次入口先查目标，再刷新，最后校验第一槽。原本就在任一槽时不搬动。
2. 核对 `DS/registry/attachments/MagicData.java:93–128,310–361,588–596,635–652`。`validateHotbar` 不补回主动移出的技能。必要时经 `moveAbilityToSlot` 放回 0，确认无重复、未装备状态的 `NO_SLOT` 语义及最终数据包。原槽技能仍可从技能库取用。不能写死重建四槽。
3. 从 `DS/network/magic/SyncBeginCast.java:29` 追到 `MagicData.attemptCast` 和 `DS/registry/dragon/ability/DragonAbilityInstance.java:160–210`。当前风息为持续型，施法时间 1，持续消耗 0，冷却 0。按服务器进入有效默认动作的首个 tick 记一次成功。优先用现有可观测状态或事件，确认不会把起手失败、蓄力中断误算。若需最小注入，限服务器玩家、当前教学、匹配技能，禁止按伤害命中判定首口。
4. 拟建 `J/client/tutorial/AbilityScreenGuide.java`。读 `DS/client/gui/screens/DragonAbilityScreen.java:89–94,255–269` 的滚动组件和热栏按钮，`widgets/components/AbilityColumnsComponent.java` 的裁剪区、`widgets/buttons/AbilityButton.java:131–188` 的拖动、松手与 `SyncSlotAssignment`。两处 widgets 均相对 `DS/client/gui/`。仅观察当前实例的可见控件，关闭、缩放时清坐标，图标与快捷槽不能混淆。复用现有定位失败降级路径。
5. 全屏压暗层留两个窗口。箭头沿起终点中心方向绘制，避让图标和卡片。拖动时以光标和槽为参照，失败恢复。滚轮小动画只在需翻页时出现。按键取 `key.inventory`、`dragonsurvival.keybind.next_ability`、`dragonsurvival.keybind.use_ability`、`key.use`、`key.sneak` 及既有 F 绑定。关窗按实际返回游戏判定，技能面板可能不切换服务端容器，不能单凭 `containerMenu` 判断。
6. 用实际玩家验证第二槽（索引 1）有其他技能、目标原在第三槽、已在第二槽、先关再开和错误拖动。确认装备触发的是揭秘 GalGame，禁止新增施法任务。输出 K01–K07 的证据。

## 5. P3 · 演练会话、目标与 HUD

拟在 `J/tutorial/` 建立 `ArenaEncounter` 和服务器事件适配，`J/client/tutorial/` 增加 `ArenaTargetRenderer`。只保存当前玩家、visit、尝试号、目标 UUID、准备或结算截止刻和所处步骤。复用书签和教程会话，临时实体不实现跨版本持久化。

1. 入口先读本人进度。进度为真即完成，尚未完成则检查人在场内、无演出、前置路线已到站。按配置播放粒子并产生唯一目标。标记主人和尝试，复用原版实体与行为，限制活动边界、自然消失、经验和掉落。目标选择只跟本次学员关联，其他玩家不显示标识。多个玩家同场先做真实交互回归，不建维度副本。
2. 活跃时按前台访问更新目标和 HUD，不逐 tick 扫描整个维度。目标标记数据只发给所属玩家，按实体 ID 加 UUID 校验，复用已有网络清除路径。倒三角取 `R/assets/beloong/textures/gui/` 下的新纹理，检查视角、距离、深度和 Iris。战斗引导按技能选择、冷却、可用魔力设置第二行。技能值以实例数据为准，当前云龙剑冷却基值 140 tick、初始消耗基值 3，实际随等级变化。
3. 苦力怕生成之初暂停追击与引信，保留可受击，40 tick 后恢复原生 AI。自爆可能直接移除实体，不能只等死亡事件。跟踪爆炸源，区分自爆、死亡及普通清理。仅对匹配的教学爆炸与本人在最终扣血前限伤，以剩余 1 点生命为建议下限。原生命值已不足 1 时不再扣血，不额外回血。留意实际伤害顺序、吸收和同 tick 清理。其他伤害不改。复用 `J/compat/ftbchunks/LoongPalaceProtectionHandler.java:142–148` 对场地的已有处理，实施时实测原有攻击限制是否会拦截 DS 和东方秘术的技能。
4. 本人已取得公开进度永远优先。目标死亡或自爆后先撤标记，约 20 tick 后再读进度。失败则经 `ScenePlayback.start` 打开 `retry_scene`，有效条件包含当前 visit 和本次尝试。失败对白期间没有活动目标。选择「好的。」再次核进度，只有仍需重试才按最大生命、DS 当前上限、对应技能冷却 0 恢复并同步，再生成。一次回答最多恢复一次。当前段落被关闭时从头恢复失败段。
5. 目标非死亡失踪、重登仅检查是否需补目标，不补资源。注销、切幕、离维、会话失效、重载、超时清除自己创建的目标和客户端标记。选择不会在卸载后成为永久野怪的实体生命周期，不能仅读取一个可能复用的数字实体 ID。沿用分身回收，不为极端情况加扫描器。和平难度不处理通关，避免无间隔重复召唤。
6. 自动化覆盖重复事件、自爆先移除、当刻或次刻获进度、错误访问、恢复一次、普通怪不变。实机分别完成原生风息击杀猪、云龙剑击杀苦力怕，实测错误击杀和自爆均可重试。对应 M01–M08。

## 6. P4 · 基类中立与两条路线

- `J/entity/NpcEntity.java:824–835,897–928,2181–2183` 与 `J/entity/ai/NpcAttackGoal.java:43–49` 已有攻击命令与目标。以实际参战为放行条件。优先使用 NeoForge 目标变更事件和原版可选敌谓词，必要时在基类覆写最小可见性判断。已有目标需在停战时失效。验证主动选择、受击反击和持续追逐，禁止把 `isAlliedTo` 全局改成真或给所有 NPC 加无敌。战斗指令、玩家交谈、末的寻路和默认待机保持。
- 在 `S/npc_route/mo_route_7.json` 和 `mo_route_8.json` 沿用现有 `ground` 路线格式。实测 R7 起点、入口台阶、观战点、可触发区。R8 从观战点走到东南堆边，给主角留出站位。记录每个点与 AABB 采样。确保不穿砂岩楼梯、装饰、灯笼，无超长跨点。沿用已有小跑触发和地面到达判据，结束或中止时清掉 R7 的临时速度，R8 普通步行。
- `walk_ring` 同时配置 route、arrival 与 area，进入 `pig_drill` 后再召唤。若首次进入已越过猪教学，仍接讲剑与面板。R8 到达转入 F，保留自动交谈提示。实际站位、视线和交谈距离须实测。完成 B02、R01–R04。

## 7. P5 · 睡姿、真实玩家共眠与时间

### 7.1 动画

- 只读 `I/kubejs/assets/dragonsurvival/animations/mo.animation.json` 的 `sleep_left`，初查 SHA-256 `C7AFB0409C0F5BC806EA7EA39DA453CF5E7671C56423A123A8CC9021FE5FEFEC`。如上游再修复，按最新修正版核对。禁止改用原始 YSM。对照 `R/assets/beloong/geo/mo.geo.json` 和 `animations/mo.animation.json`，检查 228 条轨道名称、层级、单位、旋转方向、时间表达式、根骨与身体位移。原有 8 条动画全部保留。
- 向 NPC 主动画追加 `sleep_start`、`sleep`、`sleep_end`。按设计 §6.2 制作 2.6 秒新躺下、4 秒循环、2.4 秒新起身，检查 60/112/300/348 tick 的接缝。循环后半段转起床时采样相位。末和主角的姿势各自独立。不得用单一根骨旋转代替屈膝和支撑。
- `J/entity/NpcEntity.java` 只提供受控姿态入口与退出，`J/entity/MoEntity.java`、`J/client/model/MoModel.java` 和对应动画控制器处理能力映射。锁定只在本次角色身上，暂停头部跟随与冲突表情，结束清除。检查地面待机、飞行、滑翔、对话表情不退化。

### 7.2 睡眠入口与真实角色

- `DS/common/blocks/TreasureBlock.java:94–118` 校验脚下同种方块并可能设置重生点。`DS/common/handlers/DragonTreasureHandler.java:84–115` 处理移动、挖掘、潜行、受伤中断。`DS/mixins/SleepStatusMixin.java:13–16` 与 `ServerLevelMixin.java:19–32` 涉及统计与睡醒效果。`J/treasure/TreasureGrowthHandler.java:61–88` 已读真实休息。只观测这些机制，保留重生点、睡眠统计、真实跳夜与伤害。不要改上游。
- 选东南财宝块实际碰撞面获取玩家位置、末的脚点和相机。玩家可自由选择该堆入睡点。黑场内同维挪至预设点并固定朝向，优先用同一休息面上的最短调整，避免 DS 误认持续移动。核对服务端状态与客户端伏姿。正常落点要保证真实休息，若当次失败则解除接管并回到入睡引导，不强伪造休息、复制玩家、上隐身或长期锁输入。
- `J/npcstory/StoryCutscene.java:12–38` 原本过滤私人 NPC 并投影白龙。新 CG 走明确的当前所属末分支，按本轮演员 UUID 取真分身，禁止在场景中扫描并使用别人的末。拟新增 `J/cg/instances/MoTreasureRest.java`，注册 `mo_treasure_rest`。使用现有 `CgAnimation`、`CgContext` 的镜头能力，观察者隐身时长为 0。保留白龙公共投影原路径。
- `J/cg/CgCompletionHandler.java:58–67,353–360,380–429,455–506` 现有完成回调依赖投影。为本场真实演员接入同样受会话有效性保护的完成回调，不授进度。校验当前玩家、演员、维度、visit、CG id，正常完成才写 `cgDone`。所有结束路径释放姿势、相机和朝向锁。中断后在当前 CG 入口重新检查休息，必要时再提示入睡，无需回放晚安或新增帧级存档。
- `FD/systems/cutscenes/CutsceneCameraHandler.java:61–86` 区分 PLAYER 与 AUTOMATIC。`FD/mixin/KeyboardInputMixin.java:15–21` 接管键盘。`J/client/NpcClientSyncHandler.java:96–115` 已区分多镜头串联和结束。沿用自动结束、实际 360 tick、只发一次结束回执，不制作跳过功能。检查潜行在正常 CG 期间无提前起床，交回时不残留输入。无音乐。

### 7.3 时钟交接

`J/npcstory/StoryTimeData.java:22–47,146–184` 已解析阶段、页和 CG 时间。`StoryTime.java:116–118,143–159` 按根和当幕取目标。`J/client/StoryTimeClient.java:32–54,74–96` 播放本地 cue，结束时清除局部值。按设计 §5 为每一幕填表，不能只改每个节点的第一幕。CG 的相对 tick 从同一次会话实际开始计时，跨镜头不重置。

```json
{
  "id": "sleep_cg",
  "cutscene": "mo_treasure_rest",
  "cutscene_actor": "beloong:mo",
  "environment": {"time": {"value": 14500, "transition": 0}},
  "cg_time_cues": [
    {"cg": "mo_treasure_rest", "tick": 60, "time": {"value": 18000, "transition": 52}},
    {"cg": "mo_treasure_rest", "tick": 180, "time": {"value": 22500, "transition": 80}},
    {"cg": "mo_treasure_rest", "tick": 260, "time": {"value": 1000, "transition": 40}}
  ]
}
```

上例展示时间字段，实际入口仍检查归属、休息与堆区。`wake` 至 `morning_hold` 均显式 1000。重点验证本地 cue 清空至服务端下一幕同步之间的帧。出现夜色回闪时，将末帧清晨目标保留至同一 CG 的下一幕同步或在黑场内完成交接。取消、离维、断线清理该临时状态。避免修改天空盒或强行设置服务器时钟。完成 S01–S09。

## 8. P6 · 玩家先开口、清晨立绘与奖励

1. `J/compat/chatbox/SceneScript.java:69–104` 目前拒绝空正文。`J/client/StorySceneScreen.java:96–155,192–203` 负责头像、文本及选项。先在隔离包验证以现有 ChatBox 选项页开场。若原生必须有 dialogBox，令首页采用明确的「仅选项」表现，限定首组第一页、有效可选分支、无命令、无额外台词。保持常规空页非法、可达性和出口白名单，避免塞入假对白、可见省略号或零宽占位。首帧不显示末在说话，不出现空姓名框，不在快进中替玩家选。N15 无选项末页正常结束，两种情况分开验。
2. 在 B 复用 `01_Characters/mo/v2_1/mo_portrait_v2_1.blend`、`02_PoseLibrary/mo` 与 `06_Tools/` 工作流。拟增 `mo_morning_gentle.blend`、配套姿态和可重复渲染入口，导出 `04_GameAssets/mo/v2_1/morning_gentle.png`。N17 仅新增这一姿态。实测 1024² RGBA 透明、64 样本、双眼可见、头发和手指完整，保留 V2.1 肤色。原图 `gentle.png` 已在 awakening、newborn 等使用，核旧资源哈希不变。
3. 将新图与同规格 `.png.mcmeta` 放入 `R/assets/beloong/textures/chatbox/gal/mo/portraits/`。在 `R/data/beloong/chatbox/theme/gal/mo.json` 同锚点登记 `actor_morning_gentle`。核对关闭、重开和切图，保留白龙主题和 ChatBox 原生回收。
4. N17 整段从「起床了」开始。原 `Hint.enter` 早于第一句，不能在这里发早餐。拟为 `Hint` 增设 `page_actions`，沿用 `group/index` 指向当前已验证页面和既有 `NpcActions.run` 的 `once`。优先采用单一受限物品动作，限制物品 ID、正数数量和重复键。禁止任意页执行客户端命令。下例的 `meal/0` 是拟定的首个回复之后的目标页，以实际组名、翻译键与内容校验。

```json
{
  "chatbox": "beloong:prologue/breakfast",
  "required": true,
  "page_actions": [
    {
      "group": "meal",
      "index": 0,
      "actions": [
        {"type": "give_item", "value": "dragonsurvival:elder_dragon_bone", "count": 64, "once": "prologue_morning_bones"},
        {"type": "give_item", "value": "dragonsurvival:heart_element", "count": 50, "once": "prologue_morning_fragments"}
      ]
    }
  ]
}
```

5. `J/npcstory/ScenePlayback.java:91–118` 在有效 token、sequence、choice、当前幕和下一页校验后，由服务端推进页时调用。动作断点槽含 hint 和页标识。`NpcActions.java:22–40` 已有逐项 once，两个键同页分别幂等。每项按最大堆叠拆分，`Inventory.add` 后仅掉落剩余数量，刷新菜单。不要复用 `rations` 需要空格再给的行为。注入位置与普通阅读、快进、自动播放一致，客户端查看历史、预览命令、旧回执都不能领物。对应 G01–G05。

## 9. P7 · 正式数据与翻译

按[设计 §2、§5、§9](2026-12-24-npc-prologue-arena-design.md)逐条编辑，保持独立目录。以下是实施文件清单。

| 路径 | 操作 |
|---|---|
| `S/npc_script/prologue.json` | 保留 `arena` 与 `arena_hold` 的 ID，改掉旧 hold，添加其后 16 幕。新增的唯一 hold 为 `morning_hold`。N07 起逐幕填视觉时间。声明路线、区域、CG、教学和必读场景 |
| `S/npc_dialogue/mo.json` | 两个 F 入口及结果 `try_breath`、`goodnight`。保留两次晚安顺序、分支汇合与自然结束。遵循既有直接交谈优先级 |
| `S/npc_route/` | `mo_route_7.json`、`mo_route_8.json`。原有 R1、R2 来自 `R/data/beloong/beloong/npc_route/`，R3–R6 来自实例 S，校验合并后的有效路线，不复制旧文件 |
| `S/tutorial/prologue/` | 拟建 `breath_cast.json`、`pig_drill.json`、`sword_slot.json`、`creeper_drill.json`、`bed_rest.json`、`wake.json`。每步有翻译与真实绑定，重试文件由教学引用 |
| `D/chatbox/dialogues/prologue/` | `breath_tease.json`、`pig_retry.json`、`sword_intro.json`、`iron_magic.json`、`creeper_retry.json`、`dusk.json`、`breakfast.json`。末主题、正式标志、分支合流。无命令挂钩 |
| `A/lang/zh_cn.json`、`A/lang/en_us.json` | 逐条追加 N14–N17 双语键，按设计 §9 的 65 项校对。保证文字、身份、颜色、占位符与节点匹配。核心通用提示同步维护 `R/assets/beloong/lang/` 的两份语言文件，保留其他会话及越南语现有内容 |
| 只读对照 | `D/advancement/beloong/{wind_breath,wind_sword}.json`、`I/config/ftbquests/quests/chapters/loong_palace.snbt` 的两项引用、DS 物品及技能、`S/npc_story/` 租约。勿用旧注释中的 `5_1` 收尾 |

验数据时从起点逐幕遍历，收集主线 hint 和 `retry_scene` 两类引用。预计 46 幕、20 段 ChatBox（旧 13、新 7）、10 个面对面结果、8 条路线、16 份教学。数目用于查遗漏，需再核 ID、场景图、分支、正文、页动作和真实条件。原有商店、飞行、合成和时间功能全部回归。

## 10. P8 · 构建、部署与验收

### 10.1 代码和测试

- 补测试后按行为验证。更新 `C/src/test/python/check_prologue.py:43–46,66–109,138–142` 旧 30 幕和旧终点断言，保留 N00–N13 的原有条件与双语检查。加入失败场景遍历、玩家先开口、奖励页引用、任一阶段的最终时钟。对脚本里未列入常规 hint 的重试段同样检查主题、分支和文本。现有校验还要兼容 N16 首组选项页，继续拒绝其他空白页。保留旧商店对改动前基线的语义比较，先核实基线是否仍适用。
- 新建 `check_arena.py` 验证 R7、R8、模板、阶段和进度、教程参数。`check_rest_scene.py` 验证轨道、旧动画不变、新纹理、cue、奖励和实际 JAR。文件名和参数为计划接口，实现时同步调整下方命令。
- 修改 Mixin 必须显式 `remap = false`，客户端专用列在 `R/beloong.mixins.json` 的 client，走项目可选兼容规则，核对实际签名与注入位置。运行开发客户端并在 `C/run/logs/debug.log` 验证真正混入，再用游戏行为确认。不能以编译通过代替。

在 C 根目录运行。下面两个新脚本属于 P0–P8 拟建工具。依赖已缓存可加 `--offline`。有测试探针时最终必须去掉探针再构建和复验。

```powershell
$instance = 'D:\BeLoong\.minecraft\versions\BeLoong'
.\gradlew.bat build --rerun-tasks --no-build-cache
.\gradlew.bat runClient
$version = (Get-Content gradle.properties | Select-String '^mod_version=').Line.Split('=')[1].Trim()
$jar = "build/libs/beloong-$version.jar"
python -B -X utf8 src/test/python/check_prologue.py --instance $instance --jar $jar
python -B -X utf8 src/test/python/check_scenes.py --instance $instance
python -B -X utf8 src/test/python/check_flight.py --instance $instance
python -B -X utf8 src/test/python/check_shop.py --instance $instance --baseline eba87224
python -B -X utf8 src/test/python/check_arena.py --instance $instance
python -B -X utf8 src/test/python/check_rest_scene.py --instance $instance --jar $jar
Get-FileHash -Algorithm SHA256 -LiteralPath $jar
```

逐项检查退出码，失败定位后重跑，不沿用旧 JAR。构建记录编译警告、Gradle 提示和 JUnit 通过、失败、跳过数量。分清脚本数据、受辅助模拟与真实游玩。记录日期、世界、难度、版本、分辨率、绑定、光影、截图及日志时间。

### 10.2 实例与交付

1. 先按验收清单在同版本隔离环境跑专项。只允许测试环境加临时仪器、发进度、强制跳幕、缩短租约。确认真实模板复制、当前加载的已有进度和技能判据。成功路线必须包含原生施法、原生拖动、真实目标、两人入画和真实休息。模拟路径单列。
2. 核主包资源路径、双端注册与协议、所有新增动画、旧图和新图、物品数量、无探针。核对正式实例最新用户改动，游戏未占用时部署已验证的主 JAR 与相符的实例数据，确保只加载一个核心。构建失败、下载失败、数据重载失败时定位修复，不用旧包冒充。不要覆盖整个实例、个人配置和存档。
3. 目标包 SHA-256 与构建包比对，使用正式文件重跑数据验证。开发方按清单 D03 做全程非和平新档回归。N00–N13 看时间新变化和原功能，N14–N17 看原生操作和结尾。核实异常日志时间，修问题后回归受影响步骤。还原测试配置，不把实验室或探针塞入正式包。
4. 分别检查三仓差异。更新 `docs/NPC系统总设计.md` 的现行修订、`docs/NPC剧本使用与验收.md`、本轮三份文档和 B 的产物说明。单列未覆盖场景、作者验收状态。未通过项不能勾选。Git 全部由作者提交。

## 11. 升级复查入口

| 依赖 | 升级时必查 | 对应验收 |
|---|---|---|
| DS 魔法 | `MagicData` 的 0 基槽、施法 tick、冷却与魔力上限。`AbilityButton` 拖放同步、活动控件、滚动列裁剪、槽索引。对实际版本复核任何私有成员与注入 | K、M |
| DS 休息与渲染 | `TreasureBlock` 脚下方块、`DragonTreasureHandler` 中断、休息姿态、第一人称隐藏兼容、不同高度财宝层 | S |
| NeoForge | 选敌与反击、爆炸来源、实体移除、伤害结算顺序、进度时序、客户端世界标记渲染 | R、M |
| ChatBox | `SceneScript` 首组选项、结束白名单、`StorySceneScreen` 输入与版面、页回执次序、原生纹理回收 | G、D |
| FDLib 与 Iris | 自动停止、镜头链、输入恢复、相机计时、玩家可见性、视觉时间交接和光影 | S、D |

## 12. 实施记录与修订

| 步骤 | 验收 ID | 负责人填写日期、提交基线、变更与命令、退出码、证据及未覆盖项 |
|---|---|---|
| P0 | B01–B03 | 核心 master 7f855f6、Blender main f181a8e。实施期实例 dev 从 304fa812 更新至 9652c312，后者已包含部分序章数据。保留期间其他改动。复核真实模板、原进度、原始动画和新档。 |
| P1 | B03、G01、X01–X04 | 教学目标、协议 8、技能和槽位同步、页面动作与剧情时间已接入。核心解析一条主线、三种角色、八条路线。会话按访问和角色复核。 |
| P2 | K01–K07 | 抽出 DragonAbilityRefresh 供忘忧露与教学共用。微风之息按生效 tick 核验。AbilityScreenGuide 根据实际控件定位。实测第三槽拖到第二槽、Esc 返回、接铁魔法。 |
| P3 | M01–M08 | ArenaEncounter、ArenaRules 及本人标记已实现。分别以普通伤害杀猪和引爆苦力怕触发重试。两次重试后用原生施法获原进度，已有进度跳过战斗。 |
| P4 | B02、R01–R04 | 核心 NPC 仅在有效攻击指令期间参与索敌。R7、R8 按实际模板通过，落点见设计 §10。完整多人仇恨矩阵待测。 |
| P5 | S01–S09 | 使用实例 sleep_left，经 Blender 工作区脚本输出三个动作。两次按 DS 实际休息和真实演员播放，确认 360 tick、晨光和起床。按首次试拍调整近景机位。 |
| P6 | G01–G05 | 空白首屏选项显式触发原生 END。早餐以 start/1 服务端有效翻页触发。Blender 生成独立姿态与清晨图，原有动作和表情保留。 |
| P7 | B03、G01–G05、X04 | 整合包两次 F、七段 ChatBox、六份教学、两条路线和 65 对中英台词。核心 18 对提示。旧 FTB 和结局保持。双语选项与原剧情统一为金色。 |
| P8 | D01–D05 | Wrapper 离线清洁构建成功，13 项测试通过。六个 Python 脚本通过。实机分项、最终包和未测范围见验收表 §6。 |

**rev 1 · 2026-12-24**　作者定稿先做 N14–N17，文档阶段不派代理。下一轮按本计划实施。已完成的演武场模板独立于本计划，P0 只复核。计划有变时追加修订，保留决策人、原因、替代内容和重测范围。


### 修订 rev 2 · 2026-12-24 · 执行差异

技术负责人按作者方案执行。§1 版本表中的协议 7 是基线，实际使用 8。§3 的教学字段在现有 Goal 上扩充，技能 ID 与槽位共用一个编解码子项。§8 奖励采用 start/1，未另起 meal 组。玩家尚在技能窗口时不推进，回到世界后只收尾原生龙背包残留容器。实测发现仅写入对白结束标志会让主题选项保持隐藏，改为调用 ChatBox 的 setAllOver(true)，与原生 END 事件保持一致。对照来源为 `D:/Minecraft/开源模组参考文件/chatbox` 下的 DialogBox.java、ChatBoxScreen.java 和 ChatOption.java，及 DS 下的 `client/gui/widgets/buttons/TabButton.java`、`client/gui/screens/DragonAbilityScreen.java`。

核心和真实包运行分开。未改 Mixin，客户端运行覆盖采用正式模组组合的独立副本，未额外启动 Gradle 开发客户端。探针只在 build/prologue-lab，未加入 Gradle 依赖、正式模组或实例。测试产物和截图位于 build/arena-evidence，可被 clean 清除。仓库不提交这些产物。
