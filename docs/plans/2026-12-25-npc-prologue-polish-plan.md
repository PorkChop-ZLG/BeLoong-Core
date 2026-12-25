# 化龍序章体验打磨技术实施计划

**现行 rev 2 · 2026-12-25 · 1.1.6 已实现，验证结果见验收记录**

[体验设计与分幕时间表](2026-12-25-npc-prologue-polish-design.md) · [验收清单](2026-12-25-npc-prologue-polish-acceptance.md) · [交互审查](../reviews/2026-12-25-npc-prologue-interaction-review.md) · [上一轮计划](2026-12-25-npc-prologue-finale-plan.md) · [NPC 系统总设计](../NPC系统总设计.md)

**交付目标**　沿用已走通的 56 幕，在同一非和平生存新档内连贯完成 13 处调整。作者只需发布后正常通关一次。开发侧负责故障复现、隔离验证、部署和证据，Git 由作者提交。第 1–11 节保留实施顺序和原始检查标准。实际落点与追加的五项优化见第 12 节。

## 1. 基线、职责与实施顺序

| 缩写 | 工作区与基线 |
|---|---|
| C | `D:\Minecraft\BeLoong-Core`，master，`196b858`，核心 1.1.5，Java 21，开发 NeoForge 21.1.236 |
| J、R、T、P | `C/src/main/java/com/zonlong/beloong`、`C/src/main/resources`、`C/src/test/java/com/zonlong/beloong`、`C/src/test/python` |
| N、L | `J/npcstory`、`J/client`。下文类名对应所在目录的同名 .java 文件 |
| I | `D:\BeLoong\.minecraft\versions\BeLoong`，dev，`6d94231b`，Minecraft 1.21.1，NeoForge 21.1.268 |
| D、S、A、Q | `I/kubejs/data/beloong`、`D/beloong`、`I/kubejs/assets/beloong`、`I/config/ftbquests/quests` |
| 依赖 | Dragon Survival 2.0.78、ChatBox 1.1.6.4、Advancement Plaques 1.6.8。开发依赖沿用远程 Maven，实例 JAR 只读核对 |

| 顺序 | 反馈 | 范围 | 开发验收 |
|---|---|---|---|
| P0 | 全部 | 固定样本、回归基线、留存旧档副本 | B01–B03 |
| P1 | 1、5 | 每幕双倍时钟与共眠交接 | T01–T06 |
| P2 | 2、3、4、7、8 | 两次飞行、商店、起身、青年进度 | H01–H10 |
| P3 | 9 | 先复现退屏与容器残留，再修正关闭与交谈 | I01–I06 |
| P4 | 5、10 | 玩家先开口的面对面交谈 | D01–D04 |
| P5 | 11 | 场中确认、统一粒子、重试与取消 | G01–G06 |
| P6 | 6 | 演出中的进度通知及提示音 | C01–C05 |
| P7 | 12、13 | 末句、字幕与跨维收尾 | E01–E05 |
| P8 | 全部 | 自动化、隔离新档、构建、部署和回退 | R01–R06 |

## 2. P0 · 固定输入与对照

1. 复核两仓分支、工作树和部署版本。当前 `I/mods/beloong-1.1.5.jar` 的 SHA-256 为 `826d72c05d211b2e6e1297ec89336999cc203227b88ff2a1ce83356a8e691d47`。实施前重取哈希。遇到作者后续修改，逐文件合并。
2. 在 `C/build/polish-evidence/<批次>/before` 留存当前核心、受影响实例文件、相对路径、缺失项和哈希。单独留存 Q、两种语言、按键配置、模组版本、光影与窗口设置。隔离实例使用独立的存档、日志、配置和模组目录，禁用会写穿正式数据的目录链接。保存青年前、战后、试炼前和撤离前的隔离快照。
3. 用旧包记录天空、两次飞行、技能页退屏与 F 的对照。先跑 P3 的复现矩阵，再改关闭逻辑。保留真实按键路径和有无暂停两个维度。正式存档不注入进度。
4. 输入数据以 `S/npc_script/{prologue,mo}.json`、`S/tutorial/prologue/`、`D/chatbox/dialogues/prologue/`、`A/lang/{zh_cn,en_us}.json`、`A/opening/epilogue.json` 为主。执行时核对实际语言键归属。保持 56 个幕 ID、顺序和原事件不变。FTB 沿用已部署的四项修改，本轮 Q 预期零差异。

## 3. P1 · 连续的个人天空

### 3.1 数据与时钟

- 在 [StoryTimeData](../../src/main/java/com/zonlong/beloong/npcstory/StoryTimeData.java) 的幕级 `environment.time` 增加可选的 `rate: 2` 和相对日 `day`。沿用 `value` 表示 0–23999 的当日上限。示例 `{"value":1500,"day":1,"rate":2}`。只在指定双倍模式的幕解析相对日，拒绝负日期、未知倍率、真实时间与双倍并用、非零固定过渡与双倍并用。旧数据、指令预览、其他剧本与 CG 时间点保持原语义。
- 按[设计 §1.1](2026-12-25-npc-prologue-polish-design.md)展开到剧本的每一幕。首幕直接锁定满月午夜。到 `newborn` 为第 0 日，`flight_intro` 至 `bed_rest` 为第 1 日，共眠结尾锚定第 2 日 1000。去掉旧 `newborn`、飞行、战后等固定过渡，检查场景页时间覆盖。用绝对值比较上限，渲染时才对 24000 取模。
- 在 `N/StoryProgress.move` 迁移同一轮的个人时间锚点，原函数每次新建 CompoundTag。保存起点、目标与累计有效游戏刻。每有效刻推进 2，取当前上限与计算值中较小者。相同轮次的较低上限以当前位置停住，禁止倒转或擅自加一天。切幕先结算旧位置，下一幕立即接续。无须等时钟才能推进剧情。
- 服务端以本人在线、维度匹配、剧情有效为累计条件。在 StoryTime 的服务端逐刻入口累计，不能用每 5 刻的交谈扫描次数计时。每个逻辑刻至多计一次，重复 `sync`、预览、读状态不得推进。原生单机暂停和离线不累计，重登不按墙钟或离线世界差补算。旧档没有锚点时按该幕原可见目标一次初始化，明确验证当天边界。重开序章清旧值。放假后 `naturalTime`、跳关、正常离宫和真实时间恢复仍优先。

### 3.2 同步和共眠

1. `N/StoryTime`、`N/StoryTimePayload`、`L/StoryTimeClient` 和 `L/storytime/StoryTimeController` 分别负责选幕、传起点与上限、本地接收和采样。只在登录、切换有效目标、恢复、重载或必要校正时发锚点。去重比较稳定的幕与锚点标识，禁止把逐刻变化的当前位置放入每刻比较的包。连续切幕从屏幕当前值衔接，客户端按未暂停的游戏刻推进，封顶即停。
2. `sleep_cg` 去除入幕强设 14500。保持进入时的天色直到原 CG 第 60、180、260 刻时间点，分别前进到 18000、22500、1000，保留原 52、80、40 刻演出时长。快速流程可能尚未跨午夜，首段从可见时间平滑到当夜，不额外绕日。确认结束后再交给清晨锚点。中断重播不让旧会话回写。
3. 保留原渲染作用域、Iris 兼容、满月与服务端日夜规则。独立预览只覆盖显示，结束后回到剧情时钟。补纯逻辑测试，覆盖 22500 经 200 刻到 22900、跨午夜、封顶、重复同步、暂停、重登和快慢两条路线。用实际画面确认变化速度，`/beloong storytime` 仅核对来源与目标。

## 4. P2 · 教学与动作结果

### 4.1 飞行和路线

- [龙之生存飞行判断](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/server/handlers/ServerFlightHandler.java#L168)已经包含离地、非乘客和非水岩浆条件。服务端保留 `isFlying` 与 `isGliding`。共享一次状态判断，未展翼显示飞行切换键，`FlightData.isWingsSpread()` 且尚未飞起显示跳跃键，真实飞起才完成第一次教学。不得用按键包替代动作结果。
- 在 `S/tutorial/prologue/{flight,glide}.json` 加起飞步骤，绑定 `key.jump`。同步 `N/StoryTutorial`、`L/tutorial/TutorialOverlay` 里会覆写飞行提示的逻辑和 `GuideRenderer`。收翼退回 G，已飞起直接继续，改键与未绑定均按原键帽规则处理。
- `arena` 增加可选的起飞后启动路线标记，由 `N/NpcScripts` 限定只能和路线及滑翔教学组合。`StoryProgress.prepare` 允许教学进入 ready，暂缓 `setRoute`。`update` 等待时跳过针对已发路线的 guide 校验和到达判定。首次真实飞起再查演员、所有权和 `canMove`，绑定原 visit 并只发一次 R6。失败不记已发，重登按实际路线恢复。起飞后落地不重发。保留滑翔、末到达、玩家区域和石碑事件四项要求。R8、R9 与其他路线维持原有启动方式。

### 4.2 买卖与起床

1. 复用 `StoryTutorial` 的 `shop_done`、`sell_done`、`shops` 与 `TutorialBridge` 的窗口回执。改 `shop_buy.json`、`shop_sell.json` 和语言文本。`L/tutorial/ShopScreenGuide` 完成帧只画 Esc 键帽及完成文案，沿用实际商店识别。Esc 为固定关屏键，不能当作未绑定的普通键名。处理回执先后、JEI 往返及其他商店，真实返回世界后才结束本次教学。
2. 现有 `treasure_wake` 已读 `TreasureRestData.getData(p).isResting()`。核查共眠结束、首次下发、客户端淡出三个时点。已起身时直接完成并清掉旧提示，仍在休息才发 Shift。客户端已有可靠同步时抑制迟到的起床提示。禁止修改真实休息状态来制造判定结果。

### 4.3 青年只有一个条件

将 `growth.json` 的目标改为 `{"type":"growth","advancement":"beloong:beloong/young_dragon"}`，对应[实例进度](D:/BeLoong/.minecraft/versions/BeLoong/kubejs/data/beloong/advancement/beloong/young_dragon.json)。同步 `J/tutorial/TutorialDefinition`、`N/StoryTutorial.grown`、`growthGuide`、`StoryProgress.hints`、`N/FinaleRules` 和相关测试。缺失进度报数据错误。删除成长教学专用物种枚举、物品分支、100 刻拾取宽限及耗尽即放假逻辑。其他教学物品条件保持原样。

首次进入与等待期间都按本人进度判定，已达成不发提示。未达成只显示统一吸收说明。3600 有效刻后才可给一次放假对白，同刻获得青年优先。对白播放中获得进度时清除吸收引导，按现有会话正常收尾，随后可交谈。放假不授予进度、不扣材料、不重发早餐。

成长进度读取复用 `StoryProgress.earned`。保留 [NpcStoryHandler.java:120–126](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L120) 在进度授予、撤回时使缓存失效的逻辑。验收时覆盖上一刻读到未完成、下一刻刚获进度的情况。

## 5. P3 · 退屏后的交谈恢复

作者已采纳[第 9 项审查建议](../reviews/2026-12-25-npc-prologue-interaction-review.md)。已确认提示与服务端检查不一致。故障当时具体持有什么菜单仍需复现。按以下顺序处理。

1. **先观察。** 在 `N/InteractionPayload`、`N/ScriptTalk` 对实际拒绝的主动请求做限频 DEBUG 记录。区分目标失效、会话忙、容器占用、距离及资格，记录幕、F 或右键、菜单类型和编号。沿用英文日志格式，禁止逐刻刷屏或输出物品。隔离观察客户端是否真的发出请求。
2. **只跟踪已知路径。** 在 `L/TutorialBridge` 相邻的客户端事件处理代码跟踪龙背包打开、[标签切换](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/gui/widgets/buttons/TabButton.java#L57)、技能或种族等已核实的非容器龙族页面和回到世界的顺序。它在无教学的 `curse_talk` 也要运行。记住本人、世界、原 DragonContainer 对象和编号，避免长期持有已关闭 Screen。直接 Esc 保持原流程。仅暂停、窗口失焦、进 JEI 不算返回世界。
3. **一次关闭。** 只在切页链完整、界面已真正退出、玩家与世界没变且仍持同一对象和编号时执行一次原生 `player.closeContainer()`，先消费记录以防重入。换菜单、原生已关、切世界、死亡、登出或链路不明立即作废。原版关窗接收端未按编号保护后来打开的菜单，禁止延迟重发。若实测客户端对象已无法鉴别，采用带本次打开标识的服务端确认，验证玩家、菜单类型、编号及打开记录后走原生关闭。两种路径只允许一个实际负责关窗。
4. **合并现有补关。** `N/StoryTutorial.window` 原有技能槽和诅咒教学仍需消费 visit 与递增序号，只更新教学是否退屏，消除不限原菜单编号的重复补关。以正常关窗回收鼠标栈和 3×3 合成材料。禁止在 F 或右键请求里直接重置菜单、改剧情或解锁所有人。
5. **一致性。** `ScriptTalk.target/open` 共用空闲和容器资格。阻塞期间确保旧候选撤销，恢复后重发。保留客户端 `L/NpcInteraction`、服务端准星相关约束、实体身份、可见性、距离和村民原生右键。若现场失败时已经是 inventoryMenu，继续跟踪 busy、会话 token 与候选刷新，不把一次无法复现记作已修复。

## 6. P4 · 战后及最后一课改为 F

### 6.1 支持玩家先说话

当前 [NpcScripts.java:354](../../src/main/java/com/zonlong/beloong/npcstory/NpcScripts.java#L354) 拒绝空正文，[NpcDialogueScreen.java:154](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L154) 遇空页提前返回。为剧本节点增加可选的回复先行标记。仅标记的节点允许正文为空，必须有至少一个实际可见、可操作的回复。发包沿用 `J/dialogue/NpcDialogueOpenPayload` 的页与回复列表，明确区分普通空内容与剧本回复先行，必要时增加显式位。

客户端进入该节点直接呈现玩家选项，跳过正文索引、逐字打印与默认问候。回复可进入下一组回复，按一次只消费一句。检查 H 回顾、返回、关闭和键盘选择，空页不得越界。未标记节点、旧单轮 NPC 与普通末对话保持原样。服务端 `ScriptTalk` 校验当前 visit、绑定角色和实际下发选项，取消不提交结果。

### 6.2 数据迁移

| 幕 | `S/npc_script/prologue.json` | `S/npc_script/mo.json` |
|---|---|---|
| `dusk` | 移除必播 hint，改为等待本幕结果，保留时间上限 | 根节点 direct 入口。n16.line01–02 二选一，03–04 为末的原话，05 为玩家收尾，完成才走 R8 |
| `trial_intro` | 移除必播 hint，设独立结果。前幕仍须诅咒进度、凝神聚气 8 级及退出技能页 | direct 入口。n20.line01–13 按原说话人和顺序。10、11、12 逐句唯一回复，13 后接「走吧，跟我去演武场。」完成才走 R9 |

清查 `D/chatbox/dialogues/prologue/{dusk,trial_intro}.json` 的所有引用。移除失效入口和无人引用的专属配置。其余 GalGame 资源与对白不变。更新双语键及角色颜色，不再在财宝堆问是否准备。交谈重开不能重放战斗、发经验或提前派路线。

## 7. P5 · 确认开战与每次召唤

### 7.1 复用同一幕

- 在 `golem_trial` 内分开等待首次确认和 `trialRetry`。保留原 result `retry_trial` 的重试含义，拟给 `trial` 增加仅供确认的 `ready_result`。在 `N/NpcScripts`、`ScriptTalk.matches`、`StoryProgress.result` 共同校验。现有根节点 direct 去重按 story/stage，新增明确互斥的准备、重试条件后，可按 story/stage/试炼状态去重。验证两条入口和两条结果均可达，不放宽其他幕的结果校验。
- `N/GolemTrial` 先让末回到 R9 终点 `(-4.5,65,203.5)` 并落稳，玩家在场才可确认。问题和两个选项逐字采用设计 §4.1。「还没准备好」仅结束会话，不设结果、不退回默认菜单。取消、离开和重复交谈均可重新选择。「我准备好了」只在本人的有效会话内消费一次，进入召唤阶段。此时不能把整幕置为 answered。
- 既有 `beloong:beloong/combat_training` 胜利进度优先，取消待召唤，末落稳后接龙魂交付。旧存档的 `trialRetry` 仍走调侃分支。仅保存已有可恢复结果，不把未完成的延迟刷怪写入存档。

### 7.2 一个召唤入口

1. 给 `GolemTrial` 的 RETURN、FIGHT 之间加入等待与召唤。首次确认和调侃结束后的重新召唤都调用同一个方法。原 `retry` 清理旧对象时必须把本次重试意图交给新一轮，不能清掉标志后又回到初次确认。重试等末回位后直接播粒子。
2. [ScriptTalk.java:287–292](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L287) 的常规剧情更新每 5 刻执行一次，场景回执可能额外触发。以服务端游戏时间差推进 60 刻，不能累计 60 次检查。每一批粒子记录已发时段，同刻重复进入不再发。以 `trial.spawn=(0.5,65,203.5)` 为中心，前 20 刻浅金 `minecraft:dust` 成环，接下来的 30 刻内收并升起少量 `minecraft:end_rod`，末 10 刻闪亮。仅向挑战者分批发送原版粒子，限制每批数量，不加常驻实体、独立线程、每帧全场广播或倒计时。
3. 到期前复核玩家、幕、visit、演员、边界、轮次和胜利进度。仅当 `addFreshEntity` 成功才登记目标、指定攻击对象、记录游戏时间截止点 `now + 2400` 并升空观战。生成失败回到可准备状态，防止逐刻重复生成。保留一人一目标、归属、代杀俯冲、非致死保护、落地和原血量处理。
4. 离场、中断、死亡、换维度、跳关、重载、退出或演员失效均撤销待生成记录及关联目标。胜利与超时同刻按原胜利顺序处理。再次开战绝不沿用上一轮 deadline。原 30 级经验、胜利进度、龙魂均不由此入口发放。

## 8. P6 · 演出期间丢弃进度弹窗和声音

1. 以 `L/OpeningNarration`、`L/NpcClientSyncHandler` 的 CG 会话、`L/ScenePlayer` 持有的剧情与回顾、`N/PrologueExit` 和 `N/FinalePayload` 的正常撤离交接为依据。用同一客户端判定覆盖黑场、号角、跨维加载和落幕。正常撤离要在通关进度到达前建立交接标识，跨维仍继承，字幕接管后消费。普通跳关不建立。失败、超时及断线清理，旧 token 不能解除新演出。
2. 优先在 NeoForge 开发源 `ClientAdvancements.java:67` 提交原版 AdvancementToast 的调用点过滤，保留整个进度更新的其他逻辑。该处位于牌匾包装器分流前。若采用 Mixin，在 `J/mixin/minecraft/` 实施并登记 `R/beloong.mixins.json` 的 client 列表，遵循仓库 remap 规则并查实际混入。禁止专门修改牌匾模组。
3. 另测入场前已显示及排队的对象。检查原版 ToastComponent、实例包装器和播放声音路径。优先在公共绘制与发声入口按通知类型或确切事件过滤，已排队的进度通知要消费掉，避免出场补播。若发现牌匾私有队列绕过入口，先以实际调用栈验证公共扩展点和退场行为。不能仅凭新通知不再提交，就认定旧队列已处理。
4. 保留聊天、真实进度、事件、奖励及 FTB 检测。保留配方等其他通知、号角及普通界面声音。普通 F 和教学不受屏蔽。分别在原版通知路径和装有牌匾的隔离实例核实。

## 9. P7 · 末句与四页落幕

- `A/lang/zh_cn.json` 的 `beloong.prologue.n22.line12` 精确改为「快跳！」，保留 line13 和号角三行。同步英文、检查其他已存在的同键翻译。各语言不能回退成裸键。
- `A/opening/epilogue.json` 使用原时间线。line14 在分号处拆为同一页两行，整体居中。line15、16、17 各占一页。前三页依次约 4000、3000、3500 毫秒，淡出结束后下一页才淡入。第 4 页正文保持，随后在高度约 72% 水平居中淡入稍小的「【序章 龙宫化龙 完】」。必要时为字幕增加可选的相对纵坐标，旧 row 布局保持兼容。
- `L/OpeningNarration` 继续按可见、聚焦的有效时间推进。末页 `prompt` 维持空串，`promptAt` 覆盖完结提示完整淡入。仅在时间到且松开过后接受一次新的左键点击，按设计淡出再释放。不要重复传送、结算或吞掉下一次正常操作。原开场跳读、号角点击及跨维资格判定单独回归。

## 10. P8 · 测试、构建和交付

### 10.1 先补回归

| 位置 | 修改和证据 |
|---|---|
| `T/npcstory/FinaleRulesTest.java`、教学定义测试、时钟与召唤测试 | 先用旧行为验证测试能识别失败。覆盖进度独立性、时间锚点、重复提交、打断和到期边界 |
| `P/check_prologue.py`、`check_scenes.py`、`check_arena.py` | 删去对两段旧必播入口的假设，验证 56 幕、图可达性、玩家起句、两支均回到同一下一幕。继续检查其他 GalGame 和旧教学 |
| `P/check_flight.py`、`check_shop.py`、`check_rest_scene.py` | 增补实际键位、R6 等待、交易完成帧和休息交接。保留原商品、原版掉落与镜头验算 |
| `P/check_finale.py` | 当前脚本按旧设计逐句核对 72 条、旧材料目标和单屏字幕。保留原文基线，显式列出本次准许替换、迁移与新增的键，逐句核对角色、颜色、顺序和英文。原试炼、FTB 和打包检查继续运行 |
| `P/check_polish.py` | 独立读实际剧本、语言、时间线和主 JAR，覆盖设计时间表、旧入口残留、两处 F、确认与重试、四页交叠及新增网络注册。对已知错误样本分别证明会失败 |

### 10.2 命令和版本

使用补丁版本 1.1.6。P1 的包结构已变，统一把 [BeLoongCore.java:217](../../src/main/java/com/zonlong/beloong/BeLoongCore.java#L217) 的 dialogueRegistrar 由 9 升至 10，核对每个改动包实际归属及双端编解码，独立未变协议不升。禁止旧客户端误解新字段。先验证专用服务端不会加载客户端类。

从 C 执行。下列实例取隔离工作副本，实施时先准备该目录并确认已装入当次发布文件。每条命令检查退出码，失败即停，保留日志。末行是本轮要新增的检查。

```powershell
$instance = (Resolve-Path 'build/polish-lab/game').Path
$before = (Resolve-Path 'build/polish-evidence/old-quests').Path
.\gradlew.bat build --rerun-tasks --no-build-cache
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
$version = (Get-Content gradle.properties | Select-String '^mod_version=').Line.Split('=')[1].Trim()
$jar = "build/libs/beloong-$version.jar"
Get-FileHash -Algorithm SHA256 -LiteralPath $jar
jar tf $jar
python -B -X utf8 src/test/python/check_prologue.py --instance $instance --jar $jar
python -B -X utf8 src/test/python/check_scenes.py --instance $instance
python -B -X utf8 src/test/python/check_flight.py --instance $instance
python -B -X utf8 src/test/python/check_shop.py --instance $instance
python -B -X utf8 src/test/python/check_arena.py --instance $instance
python -B -X utf8 src/test/python/check_rest_scene.py --instance $instance --jar $jar
python -B -X utf8 src/test/python/check_finale.py --instance $instance --jar $jar --quests-before $before
python -B -X utf8 src/test/python/check_polish.py --instance $instance --jar $jar
```

- `check_finale.py` 需要上一轮**修改前**的任务目录。该目录中 `chapters/loong_palace.snbt` 当前 SHA-256 为 `5b84f3292912abf3534c6625cb5213dbd1774eb109d403a804fdf4c0d6a8b012`，实施前另存到本轮证据目录。若已被清理，从上一轮历史恢复并核对哈希。本轮另有英、越文翻译同步更新。历史变更先按原基线对照本轮开始前的任务快照，再以 `build/polish-evidence/localized-baseline` 仅匹配并行翻译，复查发布包的四项逻辑变更。另比较本轮 P0 的 Q，防止新增差异。
- 隔离副本不要求含 Git。带历史的商店检查另从正式实例执行 `python -B -X utf8 src/test/python/check_shop.py --instance 'D:\BeLoong\.minecraft\versions\BeLoong' --baseline eba87224`，与隔离结果核对。新增 Mixin 后必须实际执行 `.\gradlew.bat runClient`，在 `run/logs/debug.log` 核实该类 Mixing 记录和行为。已缓存依赖遇网络超时可用 `--offline`。
- 按作者追加决定，一并实施[性能审查](../reviews/2026-12-25-npc-resource-review.md)第 1–5 项。性能审查中涉及的缓存失效、候选同步与资源释放须维持。单独记录同一幕静止时的数据包计数，确认双倍天空未引入逐刻网络同步。

### 10.3 隔离、发布与回退

1. 跑专项、旧档恢复、无牌匾与有牌匾、两人隔离、专服加载、全新档正常通关及跳关。按[验收清单](2026-12-25-npc-prologue-polish-acceptance.md)记录已验证、未验证与需玩家判断的部分，注明所有辅助。移除探针后用最终 JAR 再跑自然流程，不能沿用旧包结果。
2. 记录构建时间、命令、Java、警告、退出码、测试数和哈希。查主包类、Mixin、元数据、语言、资源及临时驱动残留。部署前复核作者改动和正式游戏占用。仅替换对应核心、数据与资源，保留唯一核心 JAR。双端同版，整合包比较文件清单、哈希与 Q，两个仓库执行 `git diff --check`。
3. 失败时停止发布，按 P0 清单恢复相应文件，删除仅本轮新添且哈希仍一致的文件。保留作者后来编辑、正式存档及其他模组。核对原核心唯一性与哈希，修复后重跑失败项和受影响路线。
4. 完成后回填当前设计、计划、验收清单与系统总设计的新修订。区分构建、开发启动、隔离回归、部署和作者验收。Git 由作者提交。

## 11. 升级复查入口与修订

复查 DS 的飞行谓词、龙背包切标签与真实起床，ViScriptShop 的窗口层级，NeoForge 的进度提交和容器关闭，牌匾包装器、ChatBox 回顾及 Iris 视觉时间。更新依赖后复跑相应专项，保留实际版本与来源。

**rev 1 · 2026-12-25**　按作者 13 项反馈和对第 9 项审查的裁定建立。替代范围以[设计 §8](2026-12-25-npc-prologue-polish-design.md)为准。本版记录的是开发前基线。

## 12. 修订 rev 2 · 2026-12-25 · 实际落点

| 范围 | 实施结果 |
|---|---|
| P1 | `StoryTimeClock` 用书签保存起点、有效刻和上限。服务端仅在每刻末推进一次，客户端从最后一次本地显示值续走。共眠保留独立时间点，旧档可从旧值接续。变更后的对话注册协议为 10。 |
| P2–P3 | 两次起飞逐刻采样，DS 飞行状态成立后还需确认脚下 1/8 格内无方块支撑。客户端提示和服务端进度共用 TutorialFlight。商店在成交后切换 Esc 指引。清晨按真实休息状态决定是否引导，青年只查进度。客户端 `DragonMenuExit` 跟踪龙背包切到非容器标签页时的原菜单身份，回世界后最多执行一次原生关窗。交互校验仍在服务端。 |
| P4–P5 | `dusk` 与 `trial_intro` 改由面对面回复开场，撤掉旧 ChatBox 文件。首战在 `golem_trial` 等待选择，重试沿用调侃对话。`GolemTrial` 和 `TrialSummon` 统一负责召唤、粒子和中断清理。 |
| P6–P7 | `ClientAdvancementsMixin` 控制原版提交点。入场调用通知容器的清空入口，`ToastComponentMixin` 和 `ToastInstanceAccessor` 保留无关通知与槽位。跨维短暂交接由 `FinaleHandoff` 管理。独白、完结提示、淡入淡出和点击时机由时间线配置。 |
| 追加优化 | NPC 在服务端实体表确认身份后入索引。单段交谈保留最多 128 条回顾记录，按内容、宽度及语言缓存换行。公共演员的观察者快照仅在单次遍历内共享。进度缓存上限 4096 条，20 刻过期并支持事件失效。通关跳过教学查找，时间同步复用未变化的选择及已发包。 |

测试结果、实际执行命令和限制见[验收清单 §10.1](2026-12-25-npc-prologue-polish-acceptance.md)。本轮资源审查的第 6、7 项为已知取舍，保留原立绘释放策略和角色模型。
