# 化龍序章 N18–N22 技术实施计划

**现行 rev 2 · 2026-12-25 · 核心 1.1.5 与实例数据已实装，验证范围见验收清单**

[设计与逐句映射](2026-12-25-npc-prologue-finale-design.md) · [验收清单与证据](2026-12-25-npc-prologue-finale-acceptance.md) · [上一轮计划](2026-12-24-npc-prologue-arena-plan.md) · [NPC 系统总设计](../NPC系统总设计.md) · [龙宫维度总设计](../龙宫维度总设计.md)

**交付目标**　非和平生存新档从 N00 连续玩到主世界。玩家以人类形态手持存有自身以太龙的龙魂，正常通关后个人重生点位于主世界默认出生点。提前跳入龙宫虚空的玩家只走跳关结局。两条路线均无需领取任务奖励。

## 1. 基线、职责与实施顺序

作者已验收 N00–N17。本轮由主负责人独立实施、验证、部署并记录证据，作者只需在发布后完整游玩一次。Git 由作者提交。本文件是后续实施说明。下文标为拟定的类、字段、脚本和命令参数在实施时建立，当前没有测试通过记录。

| 缩写 | 工作区或版本，2026-12-25 只读观察 |
|---|---|
| C | `D:\Minecraft\BeLoong-Core`，`master`，`e412125`，核心 1.1.4，Java 21，NeoForge 21.1.236，对话注册版本 8 |
| J、R、T、P | `C/src/main/java/com/zonlong/beloong`、`C/src/main/resources`、`C/src/test/java/com/zonlong/beloong`、`C/src/test/python` |
| I | `D:\BeLoong\.minecraft\versions\BeLoong`，`dev`，`a911ebe5` 加工作树。Minecraft 1.21.1，NeoForge 21.1.268。包含作者未提交的剧本和其他模组、配置变化 |
| D、S、A | `I/kubejs/data/beloong`、`D/beloong`、`I/kubejs/assets/beloong`。实例承担剧情、路线、教学、ChatBox、语言和进度配置 |
| Q | `I/config/ftbquests/quests`。FTB Quests 2101.1.39，四个任务均在 `chapters/loong_palace.snbt` |
| DS | 实例 Dragon Survival 2.0.78，另有 ChatBox 1.1.6.4、LockDown 1.1.1。依赖按现场实际版本重核，第三方源码与 JAR 仅作只读比对 |

选择在已有剧本上顺序追加，战斗重试留在本幕，两个结局共用一次服务端收尾。这样只需解决重试入口和跨维提交两个局部问题。另建任务状态机或交给 FTB 控制推进，都会引入两套进度以及队伍、领奖顺序对个人剧情的影响。本期不采用。无需引入新依赖、配置开关、地图工程、Blender 工程或新的过场系统。

| 阶段 | 负责内容 | 可进入下一步的依据 | 验收编号 |
|---|---|---|---|
| P0 | 确定输入、保留基线、隔离环境 | 已能还原已有 46 幕、任务和版本 | B01–B03 |
| P1 | 追加剧本、解析校验、会话边界 | 主线与条件段可达，坏数据被拒绝 | B04–B05 |
| P2 | 成长、诅咒面板与经验 | 正常和提前达标都能进入考验 | G01–G05、K01–K05 |
| P3 | 召唤、观战、代杀与重试 | 玩家击杀与末代杀结果可区分 | T01–T08 |
| P4 | 交付、收纳、号角、两段黑屏 | 原生收纳到达撤离选择，字幕按段衔接 | L01–L06 |
| P5 | 正常离宫与虚空跳关 | 同一人只有一个结局，重生点可核实 | E01–E07 |
| P6 | FTB 四处最小调整 | 领取全部奖励不改变结局或多发龙魂 | Q01–Q05 |
| P7 | 正式数据、语言、跨功能回归 | 原文、资源、旧幕、恢复与多人分开核验 | B04–B05、R01–R05 |
| P8 | 构建、隔离验证、发布与记录 | 版本、哈希、证据和未测项齐全 | D01–D04 |

## 2. P0 · 固定输入与可复现样本

1. 在两仓分别运行 `git status -sb`、`git rev-parse HEAD`，核对各自 AGENTS、Wrapper、`gradle.properties`、`I/BeLoong.json` 和实际加载的模组。保存相关原文件及 SHA-256 到本地构建目录。语言和剧本以磁盘现状为准，禁止用 HEAD 覆盖其他工作。
2. 读 `I/docs/story/main/ch00_prologue/游戏实装剧本.md` 第 417–543 行、小说第七八章、设计第 9 节。若剧本续写，先按节点与文字对齐。冻结 `S/npc_script/prologue.json` 的前 45 幕、N17 两个发奖动作、旧 `morning_hold` 入口、四项任务及其语言段落。保留一份修改前的可解析 SNBT 用于语义差异检查。
3. 复制当前实例到隔离目录，独立 `saves`、配置、日志、测试工具。核实 LockDown 新世界确实使用已清理的龙宫模板，`(0,65,203)` 可召唤，财宝堆、南门与观战点无碰撞。保留完整非和平新档、自然成长、战斗超时、普通跳关、晚期跳关五种样本，专项可从隔离副本分叉。
4. 先运行 P8 已有六项检查，记录原有失败。分阶段在 `T/npcstory` 增加判定测试，拟用 `FinaleRulesTest.java` 覆盖成长优先级、经验去重、战斗到期、两条出口及重复回执。先证实对应旧行为不满足新预期，再做小范围实现和复验。界面、传送、击杀归属和原生物品另看实际游戏。

## 3. P1 · 剧本数据和推进约束

### 3.1 追加方式

[StoryProgress](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L233) 在宿主维度、轮次、演员和访问有效时更新。[NpcScripts](../../src/main/java/com/zonlong/beloong/npcstory/NpcScripts.java#L250) 要求每幕有推进目标，只有最后一幕可以停驻。本轮去掉末尾停驻，不再写临时 `hold`。

建议保留 45 幕再接以下 11 幕，共 56 个持久幕。`growth_rest` 是成长中的一次 GalGame，`trial_retry` 是战斗中的 F 交谈，`epilogue` 是成功跨维后的客户端字幕。三者不占用顺序幕号。下表是拟定数据契约，若实现调整命名，须同步引用、检查器、复现命令和本表。

| 幕 | 推荐入口与有效完成条件 |
|---|---|
| 46 `morning_hold` | `tutorial` → `beloong:prologue/growth`。DS 以太龙实际阶段达到青年 |
| 47 `curse_talk` | `S/npc_script/mo.json` 的直达交谈，结果 `learn_curse` |
| 48 `curse_lesson` | `enter` 一次性经验，`tutorial` → `beloong:prologue/curse_lesson`。进度已得且 UI 已关 |
| 49 `trial_intro` | `required` 对话 `beloong:prologue/trial_intro`，选择准备好 |
| 50 `walk_trial` | `route` → `beloong:mo_route_9`，`arrival` 与玩家在场 `area` 同时成立 |
| 51 `golem_trial` | 专用挑战目标，内部可反复等 F 重试。成功进度成立且末落地后退出 |
| 52 `soul_gift` | 本人 F 直达，第二句独立节点发奖。结果 `try_soul` |
| 53 `soul_use` | 实际完成空龙魂收纳，当前为人且持有封存的以太龙 |
| 54 `soul_change` | `required` 对话 `beloong:prologue/soul_change`，最后一句自动衔接 |
| 55 `alarm` | 三行黑屏显示完，当前访问的点击确认有效 |
| 56 `evacuation` | `required` 对话 `beloong:prologue/evacuation`，回答「好！」后由 P5 处理离宫，成功才写 `done` |

### 3.2 最小扩展边界

- `J/npcstory/NpcScripts.java` 与 `StoryProgress.java` 的 `prepare / update / complete / result / finish` 同步处理新目标。拟为 `Stage` 增加互斥的 `trial`、`soul_use`、`narration` 目标及只允许在本线末幕出现的 `evacuate` 标记。优先使用既有 `tutorial`、`required`、`enter`、`result`、`area`。不开放任意跳转、客户端命令或任意目标维度。
- `trial` 内保存实体 ID、进度 ID、召唤点、边界、观战点、落点、时限和重试结果。重试入口复用 `ScriptTalk`。旧 `result` 会置 `answered` 并完成当前幕，须给 `trial.retry_result` 单独做可达性校验和回调，不能把「再给我一次机会」当作挑战成功。其余交谈继续用原校验。
- `J/tutorial/TutorialDefinition.java` 的 `TYPES`、`Goal` 与解析只扩充成长和诅咒教学。`J/npcstory/StoryTutorial.java` 的 `current / reached / tick / window` 负责本人操作。演武和龙魂不塞假步骤。老 `arena_combat` 仍要求技能、失败 GalGame 和教学标识，不能直接把铁傀儡填进去。
- 数据重载时校验所有资源 ID、有限坐标、计时范围、交谈出口和条件场景。客户端资源由静态脚本与实际加载验证，专服不引用客户端类。原有 `event` 会撤销并重新监听隐藏进度，公开进度均只读达成状态，不能装入 `event`。
- 绑定当前玩家、轮次、`visit` 和适用的会话序号。对话沿用 `ScenePlayback`，客户端只能报告操作。重入、取消、断线、重载和旧回执不能推进新一幕。若新增字幕包或变更现有包结构，统一更新 [BeLoongCore](../../src/main/java/com/zonlong/beloong/BeLoongCore.java#L217) 的对话注册版本（当前 8，拟 9），双端同时更新。保持原开场及财宝等独立协议组不变。

## 4. P2 · N18 成长与 N19 诅咒

### 4.1 先查阶段，再查材料

- 新建 `S/tutorial/prologue/growth.json`。引用 `dragonsurvival:elder_dragon_bone`、`dragonsurvival:heart_element`，按当前手持优先、都有时默认龙骨、仅剩一种时提示该种。键名由 `key.use` 解析。采用居中文字，不强制背包、切槽或顺序。
- 每次进入及操作后先查 DS 以太龙实际阶段。已青年或以上撤提示并去 F 交谈。`young_dragon` 精确匹配青年，奖励 120 点由原进度处理。最后一份耗尽和阶段变化处于同一操作时，等待服务端收纳本次变化后再决定是否缺料，不能抢播放假对白。
- 仅幼年且无可用材料，或有效操作累计达到暂定 3600 刻时触发 `growth_rest`。核对满包时 N17 在脚边的掉落，不能在奖励还可拾取的瞬间判定永久丢失。沿用 `ScenePlayback.start` 及当前幕完成标记，播放中隐藏提示，段落读完再记已播。保留一条财宝休息提示，实测吸收速度后回填时间。自然长大、后来拾回材料再吸收均能通过。
- 正常路线从 `morning_hold` 至撤离保持清晨 1000。自然成长分支在本轮书签保留一个随真实时间的标志，`StoryProgress.move` 会新建幕数据，需显式带到后续幕或保存在本轮独立位置。`StoryTime` 选中该分支时显式用 `real` 时间和月相，不能靠省略字段继承根层午夜。离宫或新轮次清掉。保留 DS 真实休息、服务器时间和个人重生点，不复播共眠。

### 4.2 血脉交谈、经验及面板

1. 修改 `S/npc_script/mo.json`。`curse_talk` 从 F 直达，玩家开场用节点 `speaker` 与玩家页，自动续入末回应，不让末念玩家台词。两处二选一分别在原文 444、452 行合流。末最后一句自然结束，先写交谈结果再进入教学。
2. `curse_lesson.enter` 使用以下已有动作格式。`NpcActions.run` 在命令成功后才写独立 `once`。只在服务端对本人执行，提前升满也领一次。无需重置技能或循环补级。

```json
{"type":"command","value":"experience add @s 30 levels","once":"prologue_curse_levels"}
```

3. 新建 `S/tutorial/prologue/curse_lesson.json`。给 `AbilityScreenGuide`、`TutorialOverlay` 与 `TutorialBridge` 增加种族信息、诅咒区域、技能页、凝神聚气、升级、关闭的显示步骤。参考 DS 实例 JAR 下 `by/dragonsurvivalteam/dragonsurvival/client/gui/screens/DragonSpeciesScreen`、`DragonAbilityScreen` 与 `widgets/buttons/PenaltyButton`、`AbilityButton`。实施时先核实控件所属、裁剪、缩放和升级按钮的真实位置。只读活动控件，不模拟点击，不按固定像素定位。
4. 两类诅咒可见约 3 秒后指向技能页。隐藏或切屏时暂停可见计时，玩家已经进入下一步可直接跟进，不强制悬停。提前 8 级仍展示诅咒，但省去升级。重开时已完成的展示不反复等待。控件失配退回按键文字。`dragonsurvival:qi_concentration` 的 8 级与 `beloong:beloong/dragon_curse` 同步核查，保留原生花费和 150 点奖励。
5. [StoryTutorial.window](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java#L186) 原来只认商店及主动技能。同步扩展客户端界面上报与服务端类型检查，复用当前访问、单调序号和原生 `DragonContainer` 收尾。满级不能在未开过界面时直接误判关闭。先关窗后收到进度、先达标后按 Esc 均只启动一次 `trial_intro`。未满级关窗继续引导。

## 5. P3 · N20 铁傀儡实战

### 5.1 返回场内和召唤

`trial_intro` 由玩家开场。末答应召唤后等待「我准备好了！」。新增 `S/npc_route/mo_route_9.json`，从真实晨起位置出发，参考 R8 经南门回场，末站在中央侧面约 4 格。核对路径两端和玩家进场范围，不直接穿墙。等路线结束再切换飞行控制。

在 `J/npcstory/ArenaEncounter.java` 提取可共用的目标登记、边界和清理操作。拟新增 `J/npcstory/GolemTrial.java` 只管理这一场试炼。沿用 `beloong.arena_target` 的掉落、经验球和读盘残留保护。现有 `Encounter.valid()` 依赖教学会话，须让目标归属查询同时支持有效试炼，防止原有帧末清理误删。不得启动指定技能检查、金色教学标识、冷却刷新或原有自动失败 GalGame。

| 状态 | 入口动作 | 转出 |
|---|---|---|
| 到位 | 先查本人 `combat_training`。未获则在 `(0.5,65,203.5)` 生成一只普通 `minecraft:iron_golem`，登记后主动锁定本人 | 生成成功且能进攻时才开始计时。已有进度直接准备交付 |
| 观战 | 末按已有飞行状态升到距中心水平约 10 格、离地约 15 格的位置悬停。铁傀儡留在场内 | 每刻先看本人有效成功，再看 2400 刻时限。未升到位也可成功 |
| 胜利落地 | 停止飞行路线，回中央附近可交谈地面 | 真正落地且解除攻击后进入 `soul_gift` |
| 超时接管 | 固定该次失败，末飞向实际目标，近身用 `attack(target)` | 目标死亡后 `stopAttacking()`，解除例外并落地 |
| 等待重试 | 落地才开放当前玩家的 `trial_retry`。玩家连续回答，末说完最后一句 | 有效结果消费一次，重置本次目标与时限，回中央再召唤 |

### 5.2 归属和保护

- [NpcEntity](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L899) 的 `attack` 会清移动，先接近再下令。攻击与 `swing` 已联动。基础攻击力 100，按实际死亡判断，禁止强删冒充击杀。仅接管期间为该演员与该目标放行 `LivingChangeTargetEvent`。普通 NPC 和其他玩家仍受旧规则保护。
- 原版 `LivingEntity.getKillCredit` 优先近期攻击者。接管时先检查已经死亡、进度尚在同步的目标，保留 `ArenaRules` 的短结算窗口。仍活着才转代杀，在这一只目标上清除近期玩家归属（核对 `LivingEntity.setLastHurtByPlayer(null)`），阻止迟到的玩家、弹射物或持续伤害重新抢归属。实测末攻击后的真实进度与奖励。绝不全局修改击杀判定或事后撤奖励。若目标异常消失且未达标，清旧引用后回重试，不能算通过。
- `ArenaEncounter.limitBlast` 当前只防爆炸。铁傀儡直接伤害限定本人与本轮实体，复用 `ArenaRules.nonlethalDamage` 处理吸收与最低血量。击飞后只保护能归因于这次攻击的随即落地伤害，到着地、离场或中断即清，不为普通跌落和其他战斗开无敌。
- `ScriptTalk.matches` 在显示与提交时都核对失败、实际落地和归属。重试不得在观战中出现。断线关闭会话，回收活动怪与标识。恢复时先检查有效进度，再恢复待交谈或重新开一场，不持久化临时实体，不重复走 R9 或收经验。

## 6. P4 · N21–N22 龙魂、号角与字幕

### 6.1 交付和收纳

- F 交谈 `soul_gift` 先单独显示祝贺页，使用唯一自动续页进入第二节点。`ScriptTalk.show` 在展示节点之前执行 `node.enter`，把奖励仅放到第二节点，不能把前两句话合成同一节点再在进入时发物。使用 `give_item`、`dragonsurvival:dragon_soul`、`count: 1`、`once: prologue_empty_soul`。沿用满包落地处理，保留原物品数据，空状态无需另注册物品。
- `soul_use` 只等真实使用，无教学快照、选择菜单或自动使用。核对 DS `common/items/DragonSoulItem.finishUsingItem` 与 `registry/data_components/DragonSoulData`。服务端在本幕记录原生空龙魂使用完成，再于数据稳定后检查本人从以太龙变为人类且该次使用所得物品已含以太龙。读取实际手与背包，兼容副手。历史进度、其他人的物品、放塑像和单独 `dragon:false` 都不足以通过。
- 收纳已完成但下一段尚未开始时，保留本次完成事实供重连核对。不得要求玩家再次右键还原。通过后立即接 `soul_change`，保留玩家惊讶开场和原手持物。无复制、回滚龙种、强制还原或丢失补发。

### 6.2 玩家开场和连续回复

| 细节 | 实现办法 |
|---|---|
| N19 首句及 N20 失败交谈 | 面对面用已有 `speaker`、自动续页与独立回复。第 484、485 行按先后呈现，不能并排二选一 |
| 第 463、503 行 | GalGame 让玩家先说。优先用带玩家姓名的正文或只含玩家选项的首屏，不挂末的姓名牌，不重复打印同一句 |
| 第 472–474 行 | 保留三次先后回复。当前 `compat/chatbox/SceneScript.validate` 的空白选项页只认开头至少两个选项。若采用连续单选页，同时调整该校验与 `client/StorySceneScreen.choicesOnly`，只放行有有效选项、可推进的预期页面。普通空白页、锁死选项、无出口循环仍拒绝 |
| 第 507 行 | `StorySceneScreen` 在末页文本显示完约 0.5 秒后只发一次合法 `NEXT`。拦住本页自动、手动或快进重复提交，切换窗口时取消旧计时器。服务端 `ScenePlayback.step` 仍校验令牌、页序与合法出口 |

### 6.3 黑屏交接

1. 参考 `A/opening/narration.json`、`J/client/OpeningNarration.java` 的行布局、淡入与点击释放逻辑。拟新增 `A/opening/alarm.json`、`A/opening/epilogue.json`。复用绘制和按行时间，不发开场确认，不召唤登场 CG。三行先读完再确认，四行末尾无提示字样。
2. 在 `alarm` 进入时用现有 `sound` 动作对本人播放一次 `minecraft:item.goat_horn.sound.0`，音量和音调均为 1。服务端记录本次显示，客户端只接受当前段。读完后点击，服务端核实令牌与当前幕，再交给 `evacuation`。音效来源和行号见设计第 6.3 节。
3. `OpeningNarration.tickClient` 和 `ScenePlayer.Handoff` 遇到世界实例改变都会释放。拟由 `J/client/FinaleNarration.java` 管理结尾的短暂黑场与字幕，`J/npcstory/FinalePayload.java` 传段名和本次令牌。选择「好！」时就遮住画面，待 P5 确认本人的主世界已加载后开始计时，不能从网络等待时提前读秒。只允许期望中的龙宫到主世界切换延续遮罩。
4. 落幕点击只撤销当前字幕与输入限制。客户端按下、松开、再次按下分开处理，避免长按使用键、上一屏点击或跨屏连点穿透。断开、传送失败、失效访问或错误维度释放本人窗口并恢复原 HUD。保留实际加载界面的所有权，不能因缺少回执永久黑屏。

## 7. P5 · 两条离宫路径与个人重生点

### 7.1 先定原因，成功到达才结算

建议把两个调用点收在 `J/npcstory/PrologueExit.java`。调用方给出有限原因 `FINISH` 或 `SKIP`，服务端在龙宫内确认本人有有效且未结束的序章，快照玩家、当前轮次和访问。保持 `StoryProgress.finished` 对 `done` 的既有识别方式。

| 项 | 正常撤离 | 提前跳关 |
|---|---|---|
| 唯一入口 | `evacuation` 的受信终选「好！」 | `J/transport/DimensionTransportHandler.tryTransportToOverworldSpawn` 的真实龙宫 `Y < 0` 救援 |
| 传送 | `DimensionTeleport.toTarget` 配合主世界 `TeleportTarget.Spawn`，不要求人类能进龙门 | 复用原救援，无需开门或等待传送冷却。未参加序章者仍正常获救 |
| 进度 | `beloong:beloong/finish_beginner_tutorial` | `beloong:beloong/skip_beginner_tutorial` |
| 个人重生 | 只在这次正常抵达后设置 | 沿用原救援处理，不新增个人出生点写入 |
| 画面 | 只向本人投递四行落幕 | 直接交还操作，不显示落幕 |

1. 在 `StoryProgress.finish` 处理最后一幕时，先防止默认逻辑直接越过最后一幕写 `done`。跳关在救援成功路径复用同一提交函数。只认这两次受控操作的返回结果，通用维度事件只能用于验证到达。避免重复请求或同时命中两个入口。
2. 通过既有传送入口处理脱离坐骑、主世界安全扩散与清坠落距离。检查实际目标实体、维度和本次操作。失败释放短暂黑场，保留未完状态并允许恢复。绝不先给结局再尝试传送。
3. 传送后 `StoryProgress.update/active` 的龙宫限定已不成立。按传送前捕获的同一轮次与访问核实有效性，在到达回调内一次完成 `done`、`PendingStoryRevoke.setCompleted` 和个人结局进度。保留已完成记录，不再执行常规的 `move(next)` 或等龙宫演员回执。普通跨维、重新登录、到期回收和已结束玩家坠落均不新增结局。
4. 正常抵达时读取 `overworld.getSharedSpawnPos()` 及世界出生朝向，调用该玩家 `setRespawnPosition(Level.OVERWORLD, pos, angle, true, false)`。强制标志允许无床位置。不能传空位置、写扩散后的落点、执行 `setworldspawn` 或关闭 LockDown。实测记录该玩家维度、位置、强制标志与死亡实况，允许后来设置床覆盖。
5. 两个结局进度均为 `minecraft:impossible`，只授其中一个。`adventure_begins` 留给自然跨维。保留原进度经验 10／0／50 点与 `beloong:prologue/unlock_shop`，沿用已有龙种条件，不遍历强开，不要求任务书领奖。完成事实先于分身回收。额外检查同步回调不会再次结算。
6. 清本人 `StoryTutorial`、`ScriptTalk`、`ScenePlayback`、教学权限、HUD、路点和场内目标。`StoryTime` 离维恢复真实时间，不残留 `timeHold`。`S/npc_story/mo.json` 将 `lease.keep_after_finish` 改为 `false` 并订正旧说明，保留 72000 刻、续约与开场。用 `NpcStoryHandler` 现有完成回收保证只撤本人演员，未加载分身由既有对账处理。确认返回龙宫不会重播。

## 8. P6 · FTB 已确认的最小调整

**本阶段与新结局同步发布。** 只停用下列四个旧奖励入口，隐藏任务改为观察跳关进度。若先单独移除旧奖励，旧核心尚不能接手授予。若只上新核心，旧任务又会提前通关或重复给物。两端与任务配置在同一隔离样本验证。

### 8.1 精确修改范围

文件为 [loong_palace.snbt](D:/BeLoong/.minecraft/versions/BeLoong/config/ftbquests/quests/chapters/loong_palace.snbt#L708)。按对象 ID 定位，行号仅用于核查当前版本。保留章节、任务、依赖、位置、任务条件 ID、无关奖励 ID 与数值。

| 任务 ID | 唯一允许的任务结构变化 | 必须保留 |
|---|---|---|
| `60304C9009AEC933` 龙之诅咒 | 去掉自动执行旧刷怪笼 `data merge block 0 65 203` 的奖励 `27E39DE988D34A56` | `dragon_curse`、100 经验点、3 瓶不祥之瓶。瓶子不再是开战条件 |
| `3D74C6BF68CB4A92` 实战演练 | 去掉空龙魂奖励 `03E5068875A3B85C` | `combat_training`、100 经验点，空龙魂由末在第 496 行交付 |
| `294DCB1F2F69927E` 龙魂传承 | 去掉自动授 `finish_beginner_tutorial` 的奖励 `29DF8A62E564F2EE` | `dragonsurvival:use_dragon_soul`、100 经验点、原灵魂绑定永恒猪排及全部组件 |
| `7F6793C865F7784D` 隐藏跳关 | 去掉反向授 `skip_beginner_tutorial` 的奖励 `345C4E204B91CACF`。将任务条件 `51C247484A3AF4FF` 的 `dimension` 改成 `advancement`，删除旧维度字段 | 原隐藏、可选、无提示属性和 ID。条件只读 `beloong:beloong/skip_beginner_tutorial`，无奖励 |

第四项的新条件按本章相邻进度任务写法拟定。用真实 FTB 加载器核对，空奖励保持本章已有写法。

```snbt
tasks: [{
    advancement: "beloong:beloong/skip_beginner_tutorial"
    criterion: ""
    disable_toast: true
    id: "51C247484A3AF4FF"
    type: "advancement"
}]
```

### 8.2 文案与差异核对

- 仅调整 `Q/lang/zh_cn.snbt` 和 `vi_vn.snbt` 中实战演练与龙魂传承的冲突说明。前者改成末召唤、允许自由作战、失败后找末重试，去掉喝瓶、靠近刷怪笼、持铁锭过关等失效指令。后者保留原生储存和还原说明，把已完全结业的说法改为跟随末完成撤离。当前 `en_us.snbt` 未命中这四个 ID，不扩写无关语言键。
- 不重排任务，不改奖励经验、猪排、任务图标、团队规则、其他章节或存档。采用局部文本修改，用 SNBT 解析前后对象做差异白名单并复查原始 diff。检查被移除 ID 无悬挂引用，任务 ID 与依赖仍一致。以 FTB 实际任务界面、单人领取全部、同队两人不同结局及重登为最后依据。

## 9. P7 · 正式数据、语言和回归

| 位置 | 文件与核查内容 |
|---|---|
| `S/npc_script`、`S/npc_story` | `prologue.json`、`mo.json` 的剧情与交谈，另改 `npc_story/mo.json` 的完成回收。不要误写旧 `npc_dialogue` |
| `S/tutorial/prologue`、`S/npc_route` | `growth.json`、`curse_lesson.json`、`mo_route_9.json`。原 16 教学和 R1–R8 的来源及有效覆盖保持不变 |
| `D/chatbox/dialogues/prologue` | `growth_rest.json`、`trial_intro.json`、`soul_change.json`、`evacuation.json`。沿用 `beloong:gal/mo` 与私有演出限制。重试放在面对面交谈，不能自动弹出 |
| `A/opening`、`A/lang` | 两段字幕与 `zh_cn.json`、`en_us.json`。保留玩家回复着色、原姓名与键位占位符。既有越南语键保留。核心自带机制新增文案时同步 `R/assets/beloong/lang` 中英 |
| `D/advancement/beloong`、`D/function/prologue` | 只读对照六项进度和解锁函数，无重复进度、手发经验或龙种条件重写 |
| `Q` | 改动严格限定于 P6 表与冲突说明 |

更新 `P/check_prologue.py` 的旧 46 幕、末尾停驻、纯选项页及 F 结果遍历。`check_arena.py` 把 N14–N17 次序与时间表限定到该段，保留旧剧情、地图、65 条旧台词和进度检查。`check_rest_scene.py` 继续验证清晨与早餐奖励。不要仅删除旧终点断言。

拟新增 `P/check_finale.py`。从设计第 9 节与实例原剧本提取 65 条台词及选项和 7 行字幕，逐句验证角色、选择组、顺序、分支可达性、颜色、语言、原标点与两个奖励时点。并检查新幕、路线、时间、实际主 JAR 资源、结局与 FTB 允许差异。以 P0 备份的 `Q` 为比较输入。新增工具和测试只留在源码测试区或本地构建目录。若复用本机 SNBT 解析工具，记录实际依赖和命令。

## 10. P8 · 构建、隔离验证与正式部署

### 10.1 执行命令

在 C 根目录使用项目 Wrapper。依赖仅用远程 Maven，优先 CurseMaven，已有完整缓存可加 `--offline`。先把 `$instance` 指向隔离实例，发布复核时再切回正式路径。`$before` 是 P0 复制的任务目录，`check_finale.py` 及其参数已实现。分步运行，逐条核对退出码，构建失败时不得使用旧包。

```powershell
$instance = 'D:\BeLoong\.minecraft\versions\BeLoong'
$before = 'build/finale-evidence/before/quests'
.\gradlew.bat build --rerun-tasks --no-build-cache
$version = (Get-Content gradle.properties | Select-String '^mod_version=').Line.Split('=')[1].Trim()
$jar = "build/libs/beloong-$version.jar"
Get-FileHash -Algorithm SHA256 -LiteralPath $jar
python -B -X utf8 src/test/python/check_prologue.py --instance $instance --jar $jar
python -B -X utf8 src/test/python/check_scenes.py --instance $instance
python -B -X utf8 src/test/python/check_flight.py --instance $instance
python -B -X utf8 src/test/python/check_shop.py --instance $instance --baseline eba87224
python -B -X utf8 src/test/python/check_arena.py --instance $instance
python -B -X utf8 src/test/python/check_rest_scene.py --instance $instance --jar $jar
python -B -X utf8 src/test/python/check_finale.py --instance $instance --jar $jar --quests-before $before
```

`check_shop.py` 依赖实例 Git 历史。隔离副本没有 `.git` 时由检查器从正式仓库只读取得历史基线，比较目标仍是隔离文件。改 Mixin 时必须运行 `.\gradlew.bat runClient`，查 `run/logs/debug.log` 实际混入再验行为。验证独立服务端不加载客户端 UI。

### 10.2 隔离、发布与交接

1. 检查主 JAR 条目、资源、注册、语言、协议、测试工具和旧包残留。用隔离副本先跑分段和故障样本，再跑无跳幕发布包新档。记录操作辅助、世界难度、窗口、按键、模组版本、日志时间与截图。辅助测试和作者正常游玩分开。
2. 发布前停止测试工具，清除仅本轮添加的临时探针，重新构建受影响产物。复核两仓最新改动，保留作者文件，核对正式客户端占用。只替换本轮核心与已核验数据、任务和资源，不覆盖个人设置、存档、无关模组或其他章节。
3. 若部署失败，用部署前本批涉及文件的逐项备份保持核心、剧本与 FTB 一致，避免混装。正式 `mods` 仅一份核心。校验 SHA-256、全套数据与资源，再从实际发布内容做新档回归。记录未测、部分和失败项，不能用现有 N17 证据替代。
4. 回填本轮三份文档及 `C/docs/NPC系统总设计.md`、`C/docs/NPC剧本使用与验收.md` 的相关修订。核对 Git，不提交。作者验收后记录原话覆盖的范围。

## 11. 升级复查入口

| 变化 | 重点复核 | 清单 |
|---|---|---|
| DS 或以太龙配置 | 阶段排序、被动消耗、页签、可见控件、龙魂组件、斥候号角。任何依赖私有字段的定位记录类名与真实版本 | G、K、L |
| NeoForge、原版、NPC | 近期伤害归属、伤害事件和击飞、飞行落地、`setRespawnPosition`、跨维回调时序 | T、E |
| ChatBox、客户端 | 空白选项页校验、末页快进、黑屏鼠标松开、换世界清理和 HUD | L、R |
| LockDown、FTB、龙宫模板 | 新档初生、死亡兜底、南门与召唤点、任务加载和队伍奖励 | B、T、E、Q |

## 12. 实施记录

2026-12-25 · rev 1。作者确认 FTB 按四项最小范围配合结局调整。当时仅完成文档与基线核查。实施结果见下方 rev 2，测试和部署证据见[验收清单](2026-12-25-npc-prologue-finale-acceptance.md)。

### rev 2 · 2026-12-25 · 实施回填

1. P0–P2 保留前 45 幕与原 16 份教学，按第 3.1 节的 11 个 ID 接续。早餐后用可选提示进入放假对白。种族页、技能页和升级控件按 DS 2.0.78 读取，继续使用现有窗口回执。服务端核对进度、技能等级和关窗。新对话协议为 9。
2. P3 采用独立的 `GolemTrial`。与 `ArenaEncounter` 共用目标标签、掉落拦截、非致死计算和 `ArenaRules` 的击杀延迟判定。末的下落由飞行位置与实际着地共同控制。初测在地面上方 2.24 格悬停，原因是飞行导航可提前 1.5 格停下。已拆分收翼与落地判断，加入坐标回归用例。
3. P4–P5 在现有 `OpeningNarration` 分段显示字幕，未另建第二套播放类。`FinalePayload` 传递访问令牌，`PrologueExit` 负责核对实际收纳、撤离与救援。点击撤离后先交给原版跨维加载画面，到达主世界再开始落幕字幕。两个结局独立授予，末的租约配置同步更新。
4. P6–P8 修改四处 FTB 奖励和一个隐藏任务条件，更新中越说明。新增 `FinaleRulesTest` 和 `check_finale.py`，按原文、角色、选项、任务基线和 JAR 复核。第 10 节命令保留，构建使用 `--offline`。实际样本、部署和限制见[验收记录](2026-12-25-npc-prologue-finale-acceptance.md#81-实施与验收记录)。
