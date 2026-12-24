# 化龍序章与通用教学系统技术实施计划

**rev 2 · 2026-12-24 · 开发记录见第 12 节，待作者验收**

[设计与节点定义](2026-12-24-npc-prologue-tutorial-design.md) · [验收清单和交付记录](2026-12-24-npc-prologue-tutorial-acceptance.md) · [总设计](../NPC系统总设计.md)

**交付目标**　核心主分支、Blender 角色资源和化龍实例联动，正常新档可从 N00 走到 N13 的 `arena_hold`。开发方负责全部实现、自动化、兼容验证、实机回归和部署。作者只验收一次正常游玩。当前文档仅规定后续动作，所有新类、测试、资源和命令示例均须在对应任务实际建立并核验。

## 1. 执行约定

| 缩写 | 根路径 |
|---|---|
| C | `D:\Minecraft\BeLoong-Core`，`master` |
| J | `C/src/main/java/com/zonlong/beloong` |
| R | `C/src/main/resources` |
| T | `C/src/test/java/com/zonlong/beloong`，拟建 |
| I | `D:\BeLoong\.minecraft\versions\BeLoong`，`dev` |
| D | `I/kubejs/data/beloong` |
| A | `I/kubejs/assets/beloong` |
| B | `D:\Blender\BeLoong_Portraits`，`main` |
| REF | `D:\Minecraft\开源模组参考文件`，只读 |

每阶段开始比对实际 Git 工作树、版本与用户新改动。用 Java 21 和 C 自带 Gradle Wrapper，远程 Maven 依赖优先 CurseMaven。实际 JAR 只供只读核查，不作为构建依赖。多仓分开构建，遵守各自 AGENTS，Git 提交留给作者。保留既有玩家存档与个人设置。禁止借机改动 FTB、上游源码、音乐、旧 NPC 分支或无关配置。

### 1.1 组织与依赖

总负责人负责公共 API、跨阶段衔接、合并、构建、部署、QA 和回填记录。建议每批最多两名并行子代理，按文件归属派工。发生交叉时由负责人合并，共享文件只指定一个写入人。代理不直接覆盖整合包、不自行提交或同时启动同一实例。

| 批次 | 负责人 | 子代理 A | 子代理 B | 准入条件 |
|---|---|---|---|---|
| 基线 | P0 契约、版本、测试样本 | 核实模组事件与端隔离 | 核实模型、模板、路线 | 样本独立，实测风险有复现方法 |
| 基础 | P1 剧本、对话、公共注册 | P2 开场渲染及交接 | P4 路线与动画 | 协议、资源 ID、接入点先冻结 |
| 教学 | P3 公共状态与同步、P1 接线 | P3 客户端界面和控件适配 | P5 服务端交易、行为事件 | P1 最小会话与测试通过 |
| 内容 | P7 实例与数据集成 | P6 Blender、美术资源 | P6 ChatBox 及白龙 CG 适配 | 教学格式稳定，资源交接有清单 |
| 交付 | P8 串行构建、联调、部署 | 只读核对测试结果或独立回归 | 独立核对资产与实例差异 | P1–P7 分项有证据 |

计划编号代表交付依赖。P2、P4 的局部工作可与 P1 并行，P6 资产可提前制作。共用 `BeLoongCore.java`、`BeLoongCoreClient.java`、`NpcScripts.java`、`StoryProgress.java`、`build.gradle`、`beloong.mixins.json`、语言文件和实例数据由负责人统一接入。出现版本变化就复核对应签名和样本，保留已通过成果。

### 1.2 自动化与证据

- C 基线无 `src/test`。P0 先确认 Gradle 的 test 发现机制，为纯逻辑使用远程 JUnit 平台或等效隔离夹具。每项先建可复现失败的例子，再实现、复跑、跑相邻回归。测试数为 0、跳过或未执行不算通过。
- 下文 `U 名称` 表示从 C 运行 `.\gradlew.bat test --tests "*名称" --rerun-tasks --no-build-cache`。确立测试任务后据实回填实际命令及数量。纯逻辑不能验证模组注入、CG、区块、客户端 GUI 或交易，另有运行验证。
- `V` 代表执行 `.\gradlew.bat compileJava --rerun-tasks --no-build-cache`，`G` 代表 `.\gradlew.bat build --rerun-tasks --no-build-cache`。缓存齐全可加 `--offline`。新依赖先联网解析。
- `L` 代表用 `.\gradlew.bat runClient` 和隔离测试实例核日志及画面，`S` 代表独立服务端和两名独立玩家。涉及 Mixin 必须实启并核对 `run/logs/debug.log` 目标混入和实际行为。使用探针、短计时、调试命令限测试环境，打包前移除。
- 拟建可复用的静态检查 `C/src/test/python/check_prologue.py`，从 C 运行 `python -X utf8 src/test/python/check_prologue.py --instance $instance`（`$instance` 取 I）。用只读模式验证跨仓数据、压缩 NBT、PNG、路点、引用与语言键。测试依赖和用法随测试存档，不能只留在被忽略的 tools。实例临时工具归 `I/docs/tools`，实施报告归 `docs/plans`。

## 2. P0 先固定基线和高风险样本

- [ ] **P0.1** 记录 C、I、B 的分支、HEAD、`git status -sb`、脚本版本、核心 JAR 和商店文件 SHA-256。核 `C/gradle.properties`、`C/build.gradle`、`C/src/main/templates/META-INF/neoforge.mods.toml` 和实际 `I/mods`。禁止拿旧 NPC 分支包覆盖主分支。
- [ ] **P0.2** 抽取 I 的剧本、路线、`npc_story/mo.json`、CG 和商店清单。比较 `I/config/lockdown.toml`、模板和测试世界。以白龙、两碑、柜台、R3 终点为哨点，确认新档真有龙宫。记录当前 `templateVersion`，本任务不为已有白龙重复改模板。
- [ ] **P0.3** 建立四个小型实测样本。① 首屏与 CG 回执。② 商店与 JEI 的实际控件边界和具体 Screen 层级。③ 以太龙在满饥饿值下能否吃两种食物，盾牌如何被排斥、能否拾回并成功卖出。④ 室内起飞、速度切换和跨区块跟飞。先找能取得真实状态的事件，再决定是否必须使用 Mixin。
- [ ] **P0.4** 冻结数据结构及有效目标窗口，记录客户端、服务端、资源及协议交付人。测试目录建最小 `PrologueContractTest`，让坏引用样例先失败，修正后通过。执行 V、U PrologueContractTest 和验收 B01–B04。

## 3. P1 剧情、交谈和动作

| 工作项 | 改动面 | 验证出口 |
|---|---|---|
| P1.1 剧情入口 | `J/npcstory/NpcScripts.java`、`ScriptTalk.java`、`J/client/NpcInteraction.java`。新建角色阶段入口表，按实体和幕匹配直进节点、选择或动作，拒绝重叠。未匹配保留原根、交互方式和可见距离 | U TalkEntryTest。两人同 NPC 不同幕、右键与 F、无匹配回退 |
| P1.2 无回复收尾 | `J/dialogue/NpcDialogueOpenPayload.java`、`NpcDialogueReplyPayload.java`、`J/client/NpcDialogueScreen.java`、`ScriptTalk`。明确末页继续与中途取消，校验令牌及读完结果，不伪造第 0 个选项 | U TalkFinishTest、L。N02 连点不重复启动 R1，真实选项无变化 |
| P1.3 剧情条件 | `J/npcstory/StoryProgress.java`、`NpcActions.java`、`ScenePlayback.java`。新增教学引用、20 tick 等待、显式 hold、关店等待、实际台词位置一次动作；保存回执与动作下标。CG/路由/角色冲突重试而非越过 | U StageTransitionTest、U GrantOnceTest。重登、重置、错误引用、快进、并发及重入 |
| P1.4 激活和回收 | `J/npcstory/WaystoneObjective.java`、`NpcStoryHandler.java`、`PendingStoryRevoke.java`。复用现行点击和 API 验证，增加提前激活预检。切幕使旧路线、旧事件和 GUI 失效，不停租约 | U WaystoneObjectiveTest、L、S。N03、N13 及 R01–R06 |

实现时同时更新对话协议（现行 6，变更线格式统一升级），保留旧版数据语义。客户端与专服一起发布。服务端日志采用 ASCII 和 `[BeLoong]` 前缀，记录阶段、进入原因、轮次、结果与失败位置，避免每 tick 输出。

## 4. P2 开场与 CG 衔接

- [ ] **P2.1** 在 `J/npcstory/NpcPrologueHandler.java`、`J/client/NpcClientSyncHandler.java` 分离开场资格、旁白、确认后预备和 CG 已开播。追踪 `NpcClientReadyPayload`、`NpcOpeningPreparePayload`、`NpcOpeningSignalPayload`、`NpcOpeningReleasePayload` 在所有入口的用途，移除过时输入和延迟分支及专用失效注册，保留其他 CG 需要的同步。
- [ ] **P2.2** 拟增 `J/client/OpeningNarration.java` 与开场意图、确认载荷。实现屏幕首帧覆盖、键鼠隔离、淡入时间轴、释放后第二击、失焦和无限等候。复核 `J/cg/CgCompletionHandler.java`、`J/cg/instances/MoEntrance.java`，保障根进度与 CG 完播分离。开场旧选项有引用时先标注兼容，禁止新增配置节。
- [ ] **P2.3** V、U OpeningTimelineTest、U OpeningSessionTest、L。逐帧取证首屏、长停、慢客户端、双击、超时、断线和两种入口。验收 N00–N01、O01–O05。

## 5. P3 教学运行时和 UI

1. **P3.1 定义与重载**　拟建 `J/tutorial/TutorialDefinition.java`、`TutorialRegistry.java`。通过 `BeLoongCore.addServerReloadListeners` 与 `NpcScripts.Batch` 共用一次有效数据发布，支持 `hint / guide / strict` 与有序步骤、最终目标、超时、控件名和按键名。直接单独启动不依赖末或序章。U TutorialDataTest。
2. **P3.2 运行与同步**　拟建 `J/tutorial/TutorialSession.java`、`TutorialService.java`、`TutorialPayload.java`。分离持久化行为记录与当前可观察状态，补全初始化、轮次、完成、恢复、失效和清理。先检查最终目标，再选择当前提示。客户端不能直接宣称交易、形态或领取成功。U TutorialSessionTest、S。
3. **P3.3 HUD**　拟建 `J/client/tutorial/TutorialOverlay.java`、`KeycapRenderer.java`，复用已有交互提示的绑定解析。按设计第 4 节制作键帽、动效、淡入淡出、文字换行、输入未绑定说明和前台优先级。`R/assets/beloong/textures/gui/tutorial/` 存轻量通用资源。U TutorialLayoutTest、L。
4. **P3.4 GUI**　拟建 `J/client/tutorial/ScreenGuide.java`、`TargetLocator.java`、`TutorialInput.java`。定义屏幕标识、可见目标矩形、允许操作、说明卡片和降级状态。先验证 NeoForge 渲染与输入事件能否覆盖 JEI、LDLib2，再做必要的专用适配。覆盖按键、鼠标、数值输入、拖动、翻页、返回、关闭、滚动和坐标换算。U TutorialInputTest、L。
5. **P3.5 DS**　拟建 `J/tutorial/DragonObjectives.java` 和 `J/client/tutorial/DragonScreenGuide.java`。对照 `ServerFlightHandler.isFlying/isGliding`、龙形与食用实际回执；抓实际化龙流程的 GUI，避免依赖不存在的按钮。N08 与 N13 要能在合法空中状态立刻完成。U DragonObjectivesTest、L。验收 T01–T08。

## 6. P4 路线、飞行和滑翔

- [ ] **P4.1** 在 `J/route/NpcRoute.java` 的 Codec 中增加可选运动模式、空中速度倍率、起降与切换点。校验正有限倍率、路点索引、完整高度与顺序。保留 `arrival_radius`、`end_emote`、旧地面路线与默认值。地面用 XZ 到达语义，空中要检查 Y 和真实运动结束，防垂直路段被当作已到达。U RouteCodecTest。
- [ ] **P4.2** 修改 `J/entity/ai/NpcRouteGoal.java`、`NpcFlyingPathNavigation.java`、`J/entity/NpcEntity.java`。路线拥有者与 visit 绑定，清理临时飞行属性，切幕时迟到的到站信号无效。结束降落必须触地。验证断线、退出、强制中止、卸载和重进的速度恢复。U FlightRouteTest、L。
- [ ] **P4.3** 在 `NpcEntity.registerControllers` 选择飞行姿态时比较同步属性与基值，延续走跑方式，提供可覆写的普通飞行回退。`J/entity/MoEntity.java` 指定滑翔和振翼，导入 `R/assets/beloong/animations/mo.animation.json`，不覆盖原有轨道。读取原模 `main.animation.json` 与 `controller_ender_dragon.json`，把计次逻辑放入兼容控制器。U FlightPoseTest、L。
- [ ] **P4.4** 以设计第 6 节的关键点生成 `D/beloong/npc_route/mo_route_{4,5,6}.json`，新路线先在隔离样本预跑。对照 R1、R2 核心默认数据与实例 R3。采样实体净空、地毯、围栏、柜台、灯笼及石碑屋顶，再跑多人实机。复核旧路线不因新增校验失效。验收 F01–F07。

## 7. P5 商店、合成与排斥

| 工作项 | 实现与依据 | 通过条件 |
|---|---|---|
| P5.1 交易 | 在 `J/compat/viscriptshop/` 新建 `ShopTutorialEvents.java`、`ShopStageAccess.java`，沿用 `ShopCompat`、`ShopRefresh`、`ShopWorldReload`。交易前按人核目标与余量，成功后一次落账。核 `ShopServerEvent`、`AggregatedResources.PurchaseEntry` 和实际 JAR 字节码 | U ShopProgressTest、S。混单、超量、余额不足、合单、分购、再次开店无重复计数 |
| P5.2 GUI | `J/client/tutorial/ShopScreenGuide.java` 对接 ViScriptShop/LDLib2 控件树、分类、购买卡片、商品数量、购物车、结算和返回。白龙 F 仅在目标幕直开。成功与关店允许任意网络到达顺序 | U ShopGuideTest、L。两种交易都不抢关界面，完成后旧输入层清除 |
| P5.3 JEI | `J/client/tutorial/JeiScreenGuide.java` 只依赖可用版本的 JEI API / 兼容层。从实际屏幕获取搜索框、盾牌条目、配方和 `+`。核 `REF/DragonSurvival/.../compat/jei/JEIPlugin.java` 与 `DragonInventoryGUIHandler.java`。优先 DS 已注册的 `DragonContainer.craftingSlots`，不模拟服务端塞入材料 | U RecipeGuideTest、L。转移失败保留手摆，快捷取出通过。若需 JEI 新编译依赖按 Maven 规定加并验证无客户端类加载 |
| P5.4 合成与持盾 | `J/tutorial/ShieldObjectives.java` 从采购达标起捕捉本人真实制作与 N12 排斥。对照 DS `registry/dragon/penalty/ItemBlacklistPenalty.apply` 的移除与掉落实例；旧 `item_restriction.json` 拾取条件不可代替。若无可靠事件，再对实际类最小注入并验证版本。每次有效排斥只计一次 | U ShieldObjectiveTest、L。捡回可出售，Q、其他物品和他人拾取均不误判，意外丢失保留重制路径 |
| P5.5 重开恢复 | 已发食物、交易、合成、排斥、售出分别留事实回执。正常重登续用，不让旧 visit 的网络消息推进新轮。超时重开可重播台词，重用已完成目标前先核持有或下游已完成的事实；缺料时只引导重新取得缺件，不重发 100 币或重置库存。卖出已成功但未关店时优先恢复售后 | U ReplayLedgerTest、L。旧临时阶段不残留、不因个人库存为 0 卡死，不刷币、不吞盾 |

依赖定位以 `REF/ViScriptShop/src/main/java/com/viscriptshop/` 下 `network/c2s/BuyMerchantPayload.java`、`gui/data/ShopDisplayEntry.java`、`util/ViScriptShopServerUtil.java` 及实例实际 1.2.5fix 为准。锁逻辑、事件参数、LDLib2 结构、JEI 控件、DS 菜单与惩罚方法在升级时全部复查。完成 C01–C09、J01–J08。

## 8. P6 角色、美术及连续演出

- [ ] **P6.1** B 内先读 `README.md` 和 `06_Tools/README.md`。以 `01_Characters/mo/v2_1/mo_portrait_v2_1.blend`、`06_Tools/mo_v2.py` 为参考，检查现有手调工程，不用重建命令覆盖。新增 `01_Characters/white_dragon/` 与相应姿态、渲染、交付、预览目录及 `06_Tools/white_dragon.py`。以 `R/assets/beloong/geo/white_dragon.geo.json`、`textures/entity/white_dragon.png`、主与额外动画为模型依据。白龙角色工程单独管理，不复制末的脸和灯光参数了事。
- [ ] **P6.2** 末微红脸与白龙表情出接触表和 1024 终图。使用 `D:\Blender\blender_4.5\blender.exe` 后台模式，记录实际脚本命令、EEVEE 64 采样、文件散列、透明边和角色锚点。拟定新脚本可通过 `& $blender -b --factory-startup --python-exit-code 1 -P 06_Tools/white_dragon.py -- sprites` 在 B 独立出图。检查原 12 张无无关覆盖。
- [ ] **P6.3** `R/data/beloong/chatbox/theme/gal/white_dragon.json`、`R/assets/beloong/textures/chatbox/gal/white_dragon/`、末现有主题与新增立绘、`.mcmeta`。逐张校验显示名牌、对话框、选项、快进、自动、日志按钮及 hover，正文不挡面部。按动作台词分组复用。
- [ ] **P6.4** `J/client/ScenePlayer.java`、`StorySceneScreen.java`、`J/compat/chatbox/SceneScript.java`、`ChatBoxBridge.java`、`J/npcstory/ScenePlayback.java`。连续两段共享前台，保留 ChatBox 原生功能、私有会话和大图回收。对白禁止裸命令。核 `J/cg/instances/WhiteDragonEntrance.java` 和 `CgCompletionHandler` 的观察者隔离、柜台遮挡、CG 失败恢复。U SceneChainTest、L、S，完成 G01–G06。

## 9. P7 整合包数据实装

| 顺序 | 文件与操作 |
|---|---|
| 1 | 比较 `D/beloong/npc_story/mo.json` 的有效覆盖、`R/data/beloong/beloong/npc_story/mo.json` 的默认值。保留必要的旧进度注册，修正旧告别说明，确保 hold 时不触发旧完成判定 |
| 2 | `D/beloong/npc_script/prologue.json` 编排 N00–N13。`mo.json`、`dihuang_loong.json`、`other.json` 分管末、帝、白龙。替换旧内容时先列出所有被引用的 stage、result、event、history、mirror、once，修正失效边，保留周边非剧情交互 |
| 3 | `D/chatbox/dialogues/prologue/` 更新 `awakening / waystone / assistance`，新增池畔、新生、飞行成功、寻白龙、初见、龙币、合成、合成兜底、售后与滑翔招呼。对照剧本逐段核选项、实际结局和翻译键。开场字幕独立于旧水声旁白 |
| 4 | `D/beloong/tutorial/prologue/` 落地设计第 4 节 11 份教学；`D/beloong/npc_route/` 接入 R4–R6；`D/advancement/story/stone_use.json` 保留旧碑，新建 `arena_stone_use.json` 的普通碑维度、区域和上下半块验证 |
| 5 | `D/advancement/beloong/{finish,skip}_beginner_tutorial.json` 两个奖励指向 `D/function/prologue/unlock_shop.mcfunction`。经验原样，函数只授永久商店阶段。原有 FTB 任务与授予来源不修改 |
| 6 | 离线读 I 的 `ldlib2/assets/viscript_shop/shop/beloong.shop`，断言目标唯一，按全量现状计算白名单和差异。仅改锁定所需字段。用临时文件读回、语义比较、确认原件散列未变后替换。当前 8 类 520 条，预计改 36 条、余 484 条完整不动。若作者又更新，按最新文件重算，禁止覆盖编辑器中新改动 |
| 7 | 同步 `A/lang/zh_cn.json`、`A/lang/en_us.json` 与 `R/assets/beloong/lang/` 对应归属，核键帽占位符、特殊字符和缺键。`I/docs/story` 为台词依据，技术修订留在计划与设计，不擅自改原剧本 |

运行静态数据检查、U PrologueContractTest、V、L。依次跑节点片段，再不跳幕从新档完整走一轮。核 `/reload` 后同一角色的当前幕、控件和资源能重建，坏配置给出文件、资源 ID 与字段原因。验收 N00–N13、B03–B04。

## 10. P8 验证、部署与收尾

```powershell
Set-Location D:\Minecraft\BeLoong-Core
$instance = 'D:\BeLoong\.minecraft\versions\BeLoong'
git status -sb
git -C $instance status -sb
git -C D:\Blender\BeLoong_Portraits status -sb
.\gradlew.bat test --rerun-tasks --no-build-cache
if ($LASTEXITCODE -ne 0) { throw '测试失败' }
.\gradlew.bat build --rerun-tasks --no-build-cache
if ($LASTEXITCODE -ne 0) { throw '构建失败' }
Get-ChildItem build/libs -Filter '*.jar' | Select-Object Name,Length
Get-ChildItem "$instance/mods" -Filter '*beloong*.jar' | Get-FileHash -Algorithm SHA256
```

1. 构建前复核允许修改的仓库与文件。记录命令、时间、退出码、测试数、警告数和产物。用 `jar tf` 检查实际主 JAR，禁止误装 sources、测试模组、探针、调试指令或含本机硬路径的资源。
2. 在与真实实例隔离的配置和新世界测试，复用正确模板、KubeJS 数据、资源和版本。运行 L、S 与交付清单全部专项。多人至少观察两位玩家的私有剧情、共享白龙、商店、时间及独立恢复。无法实测的项目列为未验证，不能用单人模拟代签。
3. 在实例停止写入时将已验证的主 JAR 与配套数据同步进 I。以 mod ID 核对只留一个有效核心包，记录源和目标 SHA-256。确认商店启动重读且库存未重置。所有新物品阶段、脚本与字体更新以新档实测为准。不要直接接管正在游戏中的正式世界。
4. 实例启动后核 `logs/latest.log`、`logs/debug.log`、界面、断线恢复、主线与正常新档完整录像或关键帧。必要时看 `crash-reports` 首个相关异常。调试跳幕不能替代最后一次真实流程。失败回到有关阶段修复，重新打包、部署、复跑。
5. 清理本次临时测试资产和测试入口，不动玩家存档。恢复修改过的个人按键、显示和光影设置。复核三个 Git 工作树，记录新增与原有改动，不提交。回填本计划、验收清单、`C/docs/NPC系统总设计.md` 和 `C/docs/NPC剧本使用与验收.md`。提交给作者的说明只包含正常路径与已知限制。

## 11. 从剧本定位代码和回归

以 [游戏实装剧本](D:/BeLoong/.minecraft/versions/BeLoong/docs/story/main/ch00_prologue/游戏实装剧本.md) 为文本输入。遇到卡幕先查当前书签、会话和目标证据，再按下表定位。所有节点都需 P7 接入和 P8 在实例重跑。

| 节点 | 主要任务 | 核心自动化或专项检查 |
|---|---|---|
| N00 | P2.1–P2.3 | O01–O05、R06 |
| N01 | P1.3、P6.3–P6.4 | G01、G03、G06 |
| N02 | P1.1–P1.2 | G02、F01 |
| N03 | P1.4 | R01–R02、G01 |
| N04 | P1.1、P1.3 | F01、G01–G02 |
| N05 | P1.1、P4.1 | F01、G01 |
| N06 | P3.4–P3.5、P6.2 | T06、G01、G06 |
| N07 | P1.3、P3.5 | T06、G03 |
| N08 | P3.3、P3.5、P4.1–P4.4 | T01、T04、F02、F06 |
| N09 | P1.3、P3.5 | T07、J08 |
| N10 | P4.4、P5.1–P5.2、P6.1–P6.4 | F03、G04–G06、C01–C06 |
| N11 | P3.4、P5.3–P5.4 | T03–T05、J01–J04 |
| N12 | P5.1–P5.5 | J05–J08、C06–C07 |
| N13 | P1.4、P4.1–P4.4、P6.4 | F04–F07、R01、R03–R06、C09 |

### 首次实现前要复核的接口

- 开场与投递顺序可从 `NpcPrologueHandler` 的确认处理路径、`NpcClientSyncHandler` 和 `MoEntrance` 的 `1_0` 结算追踪。实装按实际方法签名定位，删除旧输入检测时单独回归手动重开。
- `REF/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/` 下 `server/handlers/ServerFlightHandler.java` 第 168、346 行，`compat/jei/DragonInventoryGUIHandler.java` 第 38–48 行，`registry/dragon/penalty/ItemBlacklistPenalty.java` 第 49–94 行。先核对应版本实际 JAR。不能把普通拾取或玩家按下某个键当作判定来源。
- `REF/ViScriptShop/src/main/java/com/viscriptshop/` 下 `network/c2s/BuyMerchantPayload.java` 第 99–134、263 行和 `gui/data/AggregatedResources.java` 第 59–70 行。验证本人标记、有效分类、成功事件和实际数量；阶段命令参数看 `command/ShopCommand.java` 第 71–82、335–376 行。
- 两个进度奖励函数的玩家上下文见 `C/build/review-src/neoforge-21.1.236/net/minecraft/advancements/AdvancementRewards.java` 第 81–85 行。该目录是可再生参考产物，干净工作区以对应源码包为准。进度已有时不重放，FTB 隐藏奖励是否已领须另记。

## 12. 实施记录

| 阶段 | 负责人、起止、变更 | 命令、退出码、警告与证据 | 状态 |
|---|---|---|---|
| P0 基线 | 2026-12-24，核心 f7c4549、实例 eba87224、立绘 f181a8e | 当前作者快照为核心 07a1125、实例 438756de，立绘有未提交更改 | 已核对 |
| P1 剧情 | 直接入口、自然翻页、必读演出及显式留驻 | check_prologue.py，30 幕、8 个面对面结果，逐分支遍历 | 已实施 |
| P2 开场 | OpeningNarration、NpcPrologueHandler、CG 交接 | 新档分别在 2116 ms 与 12348 ms 首击，提前补全后需第二次点击 | 已实施 |
| P3 教学 | TutorialRuntime、TutorialDefinition、StoryTutorial、TutorialOverlay 与定位器 | JUnit 4 项，含键帽数据包往返、异常数据、重置和多缩放遮罩 | 已实施 |
| P4 飞行 | NpcRoute、NpcRouteGoal、NpcEntity、MoEntity 与两段动画 | check_flight.py，R4、R5、R6 共 55 个目标。真实模板实跑到站 | 已实施 |
| P5 交易制作 | 商店阶段、两项进度函数、成功事件、排斥注入 | check_shop.py 对 eba87224，实机超量拒绝，正常交易 100→90→100 | 已实施 |
| P6 演出 | 白龙投影、银蓝主题、4 张白龙立绘、池畔立绘和实体双颊 | check_scenes.py，客户端检查白龙登场、切换与柜台 | 已实施 |
| P7 实例数据 | 剧情、两种语言、两碑判据、旁白、教学、商店、路线 | 加载 1 条线、3 个角色和 6 条路线，核对资源及语言 | 已实施 |
| P8 交付 | 构建、隔离新档、发布包核验 | 执行记录与尚未覆盖条件见[验收清单](2026-12-24-npc-prologue-tutorial-acceptance.md) | 待作者验收 |

### 修订 rev 2 · 2026-12-24

实施中采用实际入口名。教学用核心模块和剧情适配器共用一个前台会话。增量日志由现有 story 查询返回。测试以 JUnit、实例数据脚本和隔离客户端探针为主。探针仅在构建目录的客户端副本使用，不是发布依赖。未实测的专项保留未勾选状态。首轮主线用模拟食用标记，不能作为进食有效证据。正式实例以最终发布包哈希为准。
