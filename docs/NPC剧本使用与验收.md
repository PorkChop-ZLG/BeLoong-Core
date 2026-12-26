# 化龍 NPC 剧本使用与验收

2026-12-25 · 修订 rev 8 · N00–N17 已由作者验收。N18–N22 见[新档验收表](plans/2026-12-25-npc-prologue-finale-acceptance.md)。

## 一、先看玩家体验

完整重启整合包，新建非和平生存存档（建议普通难度），不需要命令。按键以控制设置为准。已有进度不会自动迁移。开发侧可用 `/beloong story @s beloong:prologue` 查看书签、目标回执和向导位置。

| 当前幕 | 怎么操作 | 应当看到什么 |
|---|---|---|
| `opening` | 等黑屏字幕完毕再点击。提前点一次只补全 | 黑场接末的登场 CG，开播后才创建根进度 |
| `meet` | 选择询问身份或地点，靠近末按 F | 末直接讲台阶和跟随，末句翻完即带路 |
| `stone`、`teach` | 激活龙宫石碑后按 F 找末 | 已激活跳过两段介绍。未激活时距碑 9 格内可听介绍，12 格内等待约 30 秒可见一次提示 |
| `walk_throne`、`audience` | 跟到王座前，按 F 找帝 | 末到站且自己进区才可觐见，两条分支以「我……我吗……」汇合 |
| `ask`、`walk_pool`、`pool` | 找末问路，跟到池畔 | 末跑到目的地、玩家到场后直接进入五轮问答 |
| `transform`、`newborn` | 入池化为以太龙 | 变身约一秒后，离开设置界面听末讲成长 |
| `flight_intro`、`flight`、`flight_success`、`fly_floor` | F 听讲，起飞并跟上末 | 已经飞行时直接夸奖。末落在二楼地毯 |
| `diet`、`food`、`treasure_intro` | F 领点心与早茶，手持任一长按使用 | 吃完后末带路去藏宝室 |
| `walk_treasury`、`white_cg`、`shop_dialogue` | 走到柜台前 | 白龙登场并自我介绍，切末到账 100 龙币 |
| `shop_buy`、`craft_dialogue`、`craft_shield` | F 找白龙，买 6 块橡木木板和 1 个铁锭，关店听讲后合成 | 成交后余额减少 10，JEI 或手摆都要取出盾牌 |
| `hold_shield`、`shop_sell`、`sale_dialogues` | 主手拿盾，被排斥后空手捡回，找末，再找白龙出售 | 售出一面到账 10，关店后看白龙与末的连续演出 |
| `glide_intro`、`arena`、`arena_hold` | F 找末，飞行时按住疾跑和前进，去演武场激活石碑 | 滑翔、末落地、玩家到场、本人激活均满足后，按 F 找末学龙息 |
| `breath_cast`、`breath_scene`、`walk_ring`、`pig_drill` | 切到微风之息，按住施法，听完评价跟末跑进场。用微风之息击杀有金色倒三角的猪 | 对空施放也能通过第一步。普通攻击杀猪会触发重试 |
| `sword_intro`、`sword_slot`、`iron_magic`、`creeper_drill` | 打开龙背包的技能面板，把云龙剑拖到第二个主动槽。关窗听末讲铁魔法，用云龙剑远程击杀苦力怕 | 装备即触发台词。自爆后读完对白重试。用非和平难度 |
| `dusk`、`walk_bed`、`bed_talk` | 二选一，跟末去东南财宝堆，按 F 交谈 | 末说完晚安自然结束，不再确认 |
| `bed_rest`、`sleep_cg`、`wake` | 站上该堆，对准脚下财宝按使用键，观看约 18 秒共眠镜头。清晨按潜行起身 | 幼龙和末同框，镜头自动归还。已经起来可直接继续 |
| `breakfast`、`morning_hold` | 回答第一句，看末递来早饭，读到「母亲……我一定要变强！」 | 收到 64 远古龙骨和 50 龙心碎片，余量落地。吸收到青年就可继续，已达标可直接找末 |
| `curse_talk`、`curse_lesson` | 按 F 找末，聊完打开龙背包，查看种族信息后进技能页 | 教学前加 30 级。凝神聚气升到 8 级后关闭面板 |
| `trial_intro`、`walk_trial`、`golem_trial` | 回答准备好了，跟末走回演武场，击败铁傀儡 | 末升空观战。两分钟后她会代杀，等她落地后按 F 重试 |
| `soul_gift`、`soul_use`、`soul_change` | 本人胜利，等末落地后按 F，收到龙魂后长按使用 | 第二句交付一枚龙魂。收纳以太龙后变回人类，立即进入惊变 |
| `alarm`、`evacuation`、`done` | 读完三行字幕后点击，回答「好！」，主世界四行字幕结束再点击 | 人形持龙魂，个人出生点为主世界默认方块，无需任务领奖 |

主世界落地时检查[序章和复活保护](plans/2026-12-26-npc-prologue-protection-plan.md)。正常结局和虚空跳关都从结算起计 1200 刻，黑屏时间包含在内。死亡复活另计 300 刻，保留红色 `/back` 提示。两种保护均应跨维度保留剩余时间，主动攻击解除，重登不续期。

商店验收时，木板、铁锭和盾牌收购在完成或跳过前开放，结算后带锁。提前买过只补差额，提前卖过无需重复出售。若在持盾排斥前卖掉唯一盾牌，须重新制作或取得一面盾牌完成持盾。普通商品在结算后开放。旧档登录自动补齐权限，仅撤销 NPC 剧情进度不会清除永久权限或交易记录。完整测试请使用无通关记录的新角色。详见[商店兼容验收](plans/2026-12-26-npc-shop-legacy-plan.md)。

### 专门验证旧问题

1. 用另一个新档，在第一次跟随前先用石碑、先到化龙池再回来。也可以在 `meet` 时用 `/advancement grant @s only beloong:npc/4_1` 模拟提前领到地点进度。末仍应只提供初次话题。进入 `stone` 后要核实 Waystones 个人激活记录，已有记录即可进入 `teach`。
2. 这次在末到石碑前抢先使用。应直接进入 `teach`，末抵达后不再补播石碑演出。操作后重登，书签不回到开场。
3. 在普通 NPC 交谈时用 A 切换自动翻页，H 打开或关闭回顾。自动播放应停在选择处。切换 GUI 缩放，检查半圆、图标、长选项换行与离开按钮。
4. 面向有交谈提示的白龙按 F 应打开对话。转身等提示消失后再按 F 应正常换手。在控制设置的「化龙核心 · NPC」中改键，提示也要改变。
5. 两个角色重叠时可设置「切换交谈对象」按键。隔墙、切维度、离开范围后不能与原目标继续交谈。白龙的商店按钮应打开原有商店。
6. 多人需要两端更新模组、服务端安装剧本。让两名玩家分别停在不同幕，确认队长翻页、选项、末的移动与通关互不影响。

### 开场专项回归

1. 旁白先于 CG，末首次开口显示「？？？」和龙翼姓名牌。尝试移动、攻击、打开背包和按 Esc，均不应离开演出或影响世界。左键补全或翻页，右键隐藏再恢复。检查回顾只读，自动和快进遇到选项停下。中途断线后应从本段第一句重播，读完后重登不重复。已确认过旧引导的存档沿用本幕记录，完整序章请用新档。
2. 按 F 找末，检查「沿着台阶往上走」直接出现。完成后末出发，F 不应闪回。点击「离开」或 Esc 时若话题仍然有效，应正常恢复交谈入口。换到石碑对话，检查「龙王」等局部着色。
3. 「石碑」阶段先双手空着潜行右键龙宫主殿石碑，退出编辑界面后应仍为 `stone`。站直再右键应进入 `teach`。另测提前激活过石碑后再正常使用上半块。在教学开始前抢先激活可跳过两段演出。仅听完解说不能过幕。
4. 手持雪球，近距离准星对准有话题的末点右键，应仅打开对话。按 F1 隐藏 HUD 后 F 应交换主副手。临时解绑交谈键，只有在原版交互距离内瞄准末才应显示右键提示，测完恢复绑定。
5. 末到化龙池后自己先留在区域外，查询为 `walk_pool` 且路线 `arrived`。执行下方重试命令，末应留在终点，自己进区才推进。用 `/reload` 重载完好的数据再查，幕名和路线不应倒退。

### 立绘验收

有命令权限时可以用以下任一条原生指令查看对应剧本，末尾的 `start` 是起始组。苏醒的第一张人物图在首句。示例仅供单段美术预览，正式演出的直接结束选项由核心解释。

```mcfunction
/chatbox skip beloong:prologue/awakening start
/chatbox skip beloong:prologue/waystone start
/chatbox skip beloong:prologue/assistance start
```

原生指令可查看立绘、台词与选项。要观察核心的个人会话、进退场、场景实体显隐或结算，需按序章实际触发。

开场黑屏结束后，末在「你醒了」登场。检查两条选项与脸部间距。白龙单独使用银蓝主题。池畔用微红脸立绘，持盾后面对面的微红脸只作用于末的当前实体。

### 剧情时间

2026-12-23 版已通过，新序章的验证范围见本轮验收清单。实机版本、光影与日志证据见[剧情时间验收记录](plans/2026-12-23-npc-story-time-plan.md)第 5 节。

开场至化龙前在龙宫显示午夜满月。化龙后破晓，飞行时清晨，购物时白天，演武场内从下午过渡到黄昏。入睡后经午夜、黎明至清晨。离开维度后解除，仍在有效序章时返回龙宫按书签恢复。怪物和任务仍使用服务器时间，龙族原生休息可以正常设置重生点和触发跳夜。

管理员可在同一存档依次执行以下命令。第三条从午夜向前跨日，正常速度下约 20 秒到达清晨。最后一条撤销预览，回到当前剧情要求的环境。

```mcfunction
/beloong storytime @s
/beloong storytime @s set midnight full
/beloong storytime @s transition morning 400
/beloong storytime @s set real real
/beloong storytime @s reset
```

查询显示服务器下发的目标。若正在渐变、播放局部节点或龙宫天空自身还在过渡，画面可能尚未到达目标。预览在换维度或断线时撤销。作者可查阅[剧情、幕、台词页和 CG 配置示例](plans/2026-12-23-npc-story-time-design.md)。

### 卡住时

- `/beloong story @s beloong:prologue` 显示幕名和已加载向导的坐标、路线及路点下标。记录当时的幕名、上一项操作和截图。没有权限时使用开启命令的测试档。
- 路线受阻时优先移走障碍，在末身边尝试「请再带我走一遍」。管理员也可用 `/beloong story @s beloong:prologue retry` 重试。只在受阻时重试当前路点。到达后等待未完成的其他条件。
- `/beloong story @s beloong:prologue set <幕名>` 只用于修复或测试。需已完成开场、序章尚未结束且末已加载。它不会替你移动演员到该幕、补发奖励或执行入场动作，优先在副本使用。
- 日志搜索 `NPC scripts: loaded`。本次整合包数据为 1 条剧情、3 个角色定义、3 条路线。出现 `rejected reload`、`paused`、`unresolved stage` 时保留上下文。若查询显示 `blocked`，按阶段和动作下标定位原因，修正数据并 `/reload` 后执行 `retry`。等待下一次巡检后再次查询。
- 超时重开仍回龙宫入口右键锚点。不要拿撤销序章根进度当作普通跳幕命令，它会撤掉演员轮次。

## 二、以后写剧情看哪里

整合包目录为 `D:\BeLoong\.minecraft\versions\BeLoong\kubejs\data\beloong\`。剧本是数据包 JSON，不需要写 KubeJS 脚本。以下路径相对该目录。

| 文件 | 内容 |
|---|---|
| `beloong/npc_script/prologue.json` | 主线顺序、完成条件、演员和引导 |
| `beloong/npc_script/mo.json` | 末的五个正式话题、各段翻译键和回复 |
| `beloong/npc_script/dihuang_loong.json` | 帝的两条分支和共同结局 |
| `beloong/npc_script/other.json` | 白龙商店 |
| `advancement/story/stone_use.json` | 本幕专用隐藏判据。与本幕 `waystone` 底座坐标和 Waystones 的个人激活记录共同确认 |
| `chatbox/dialogues/prologue/` | `awakening.json` 苏醒、`waystone.json` 石碑问答、`assistance.json` 关心 |
| `beloong/npc_story/mo.json` | 开场 CG、锚点、租约和两种结局后的分身回收 |

### 剧情和演员

每个剧本文件可包含 `stories` 对象、`roles` 数组或两者。用 `_comment` 加说明。未知字段、无效段落跳转、错误路线和循环前置会拒绝这一批剧本。新增的普通剧情不用设置 `prologue`，此标志专供末的开场和轮次结算。角色数据按实体类型与可选 `tag` 匹配，带标签的定义优先。多条线共用同一个人时，话题写进同一个角色入口。

- 剧情 ID 下按 `stages` 数组顺序推进。可选 `after` 等另一条剧情完成，`start` 等一个进度，`dimension` 限制维度。没有前置时自动开始。`actor` 是该玩家的私有分身类型，普通公共角色剧情可以省略。
- 幕的 `id` 写入存档，不随顺序变动。结束值为 `done`。需要新增章节时建议另建一条线，以 `after` 接上前一章。直接在已结束的数组尾部加幕不会重新打开已通关的旧档。
- 条件同时满足才完成。`history` 看曾经得到的进度，`event` 指向本幕独占的无显示隐藏进度，进入时重新启用。`area` 为方块坐标下界 XYZ、上界 XYZ，含边界。`dragon` 检查当前龙形态。`result` 等待对话的具名结果。
- `route` 在进入时直接指派路线，额外写 `arrival: true` 才要求走完。`enter` 和 `finish` 分别列入场、收尾动作。`mirror` 在通过后兼容授予旧进度。
- `hints` 按顺序列出演出。每段填 `chatbox` 资源 ID，可选 `arrival`、`waypoint`、`radius`、`delay`。路点按通过数量计算，半径以本幕 `waystone` 底座中心为准。前一段读完且触发条件满足才开始计时，单位为游戏刻。`required: true` 在本段读完前锁定该剧情的对应话题。旧存档沿用幕内 `hint0`、`hint1` 记录，避免调整已发布段落顺序。
- ChatBox 剧本使用 `isScreen: true`、`isPause: false`、`hideGui: true`、`isEsc: false`、`isHistoricalSkip: false`。主题为 `beloong:gal/mo`，见[主题文件](../src/main/resources/data/beloong/chatbox/theme/gal/mo.json)。正文与选项用翻译键，写在整合包 `kubejs/assets/beloong/lang/` 的中英文文件里。实际使用键可参考石碑剧本中的 `key.use`。
- 每页的 `portrait` 数组先放 `backdrop`，角色台词加该页对应的 `actor_名称`，无选项页再加 `next`。例如石碑首句为 `["backdrop", "actor_point", "next"]`。仅替换人物时沿用同一画布、锚点与姓名位置，旁白省略人物。
- 剧本从 `start` 组开始，选项通过 `next` 跳组。无选项时可在 `start` 末页直接结束。选项可跳入 `end_结果名` 组，或用 `next: "finish"` 直接收尾。幕的 `hints[].endings` 声明允许的结果名，省略时仅允许 `finish`。不使用页面命令、视频或选项命令。服务端记录结果，独立检查真实过幕条件。缺少必要资源时修复后重载，再按上面的 `retry` 恢复。

### rev 6 新增入口

- `direct: true` 仅放根节点，按剧情与幕直接进入指定节点或动作。节点上 `speaker: "$player"` 显示本人。唯一的 `automatic: true` 选项用于自然翻页，指定 `next` 或 `result`，保留服务器校验。
- `tutorial` 引用 `beloong/tutorial/` 下的定义。目标、路线、区域、石碑、必读演出和剧情答复是并列条件。教学 `steps` 的 `target` 匹配现有 HUD 或控件定位器，`text` 与 `keys` 决定翻译和实时键帽。现有定位器支持商店、龙背包、JEI 与化龙界面，新增 GUI 需提供定位逻辑。
- `delay` 按游戏 tick，`cutscene` 配合 `cutscene_actor` 播放过场。白龙登场使用公共演员投影，`mo_treasure_rest` 只使用本人当前的末分身。末幕 `hold: true` 保留书签。将来续写保留该 ID，换成有目标的有效幕并添加后继。
- 给付动作 `rations` 与 `coins` 配合 `once` 使用。教学交易以成功回执为准。实装示例见实例 `beloong/npc_script/prologue.json` 和 `mo.json`。

### 对话和动作

- 角色写 `entity`、可选 `name` 翻译键、`tag`、`range`（1 至 12 格）、`key`、`prompt`、`icon`。右键 `right` 可为 `off`、`any`、`empty_hand`。默认没有话题就不显示，可用 `require_topic: false` 提供纯台词。
- `nodes` 按名称定义段落，`root` 默认 `start`。段落可写 `speaker` 切换说话人，`pages` 是翻译键列表，`enter` 进入时执行，`choices` 按书写顺序显示。某一页需要独立演出时，将其单独分段。
- 选项的 `text` 是翻译键。`story` 和 `stage` 成对限定当前幕。`next` 跳到指定段或 `$back` 返回。省略跳转即结束交谈。指定 `result` 才交回同名结果。只关界面不会推进。可用 `read` 指定已读标记，听完后通过同名 `read` 动作写入。
- 要从 NPC 选项进入演出，在该选项直接写 `chatbox`。读完 `end_finish` 才继续此选项原有的动作、结果与跳转。另可用 `branches` 将其他结果名映射到 NPC 段落或 `$back`，此时只走指定分支。返回前重新核验角色、距离和话题。动作列表中的 `type: chatbox` 只负责发起演出。
- `when` 可组合 `advancement`、`completed`、`dimension`、`item`、`dragon`、`species`、`growth_min`、`growth_max`、`read`、`stalled`。物品按 ID 匹配，允许改名、附魔或有耐久损耗。默认全部满足，`negate` 反转整体。图标可选 `talk`、`story`、`leave`、`back`、`shop`。
- 选项 `actions` 与阶段动作共用 `type`。支持 `route`、`stop_route`、`retry`、`emote`、`stop_emote`、`teleport`、`effect`、`look`、`sound`、`cg`、`chatbox`、`shop`、`read` 和 `command`。一般参数写 `value`，传送用 `position`，效果可写 `duration`、`amplifier`、`particles`。可用 `actor` 指定玩家的私有演员。动作可用全局唯一的 `once` 键防止同一玩家重复领取。
- 指令来自可信服务端数据包，以玩家为执行者、权限等级 2 运行，不能接收客户端提供的命令文本。不要给可重复打开的段落直接挂无保护奖励。命令需有成功回调，效果需要实际添加成功。指令回调只能确认指令执行，第三方任务的最终完成仍需另设判据。

### 剧本作者补充验收

| 场景 | 操作与预期 |
|---|---|
| 批量重载 | 在独立开发副本中分别模拟路线格式错误、角色 JSON 损坏、隐藏判据缺失和唯一结局无入口。日志应拒绝该批次。路线和剧本保留上一版，原版进度资源需修正后另行重载 |
| 路线缩短 | 在途中缩短同名路线。末应实际抵达新终点才通过，重新进入同一新档后也一样 |
| 多条剧情 | 对话选定 A 后，让 B 自动过幕，应能继续 A 的普通中间段。A 自身轮次变动时旧回复失效。两条线同时用一位私有演员带路，后者等待前者让出 |
| 条件与动作 | 先回答后到达的幕仍可重试受阻路线。缺进度不能用取反放行。测试改名物品与普通物品是否都能满足持有条件 |
| 失败重试 | 让第二步指令失败。修正该步并重载，入幕或收尾用管理员 `retry`，选项则重新交谈。首步不应重复。断点按下标记录，修复期间保持已成功步骤的位置和语义 |
| 到期与布局 | 到期临界时提交旧回复不能续期。长台词分屏显示，超长选项用滚轮翻页，离开按钮始终保留 |


### 演武场与清晨的编写约定

- 教学 `ability_cast` 用技能 ID 和 `fallback_slot` 指定缺失时的补位。装配 `ability_slot` 的 `slot` 从 0 数起，1 对应画面第二格。绑定放在各步骤的 `keys` 数组内。
- `arena_combat` 的 `spawn` 为三坐标，`bounds` 为最小、最大两角，`grace_ticks` 指准备期。把成功条件写入进度，`advancement` 引用进度 ID，`retry_scene` 是失败时播放的私人对话。已有该进度就跳过这一项挑战。
- 首屏只有选择时可在 `start` 第 0 页留空正文，至少两个选项并有可选项。选项 `next` 留空接同组下一页，`finish` 完成。原生预览不走剧情回执，不会发奖。
- 早餐参照 `breakfast.hints[0].page_actions`。以组名和零基页号定位，`start/1` 是选择第一条回复之后。每条 `give_item` 使用唯一的 `once`，用于同一玩家重开时去重。调换台词后检查奖励页和翻译键。

### 终幕的编写约定

- `growth` 配置两种材料与 3600 刻时限。幼龙材料用尽后留 100 刻拾取时间。放假段只释放个人视觉时间，仍需实际长到青年。提前达到青年可保留材料。
- `curse` 绑定 `dragonsurvival:qi_concentration` 与 `beloong:beloong/dragon_curse`。检查原生界面时，按实际背包绑定进入，种族页约 3 秒后显示下一步。修改引导时保留 `prologue_curse_levels` 和 `prologue_empty_soul` 两个去重键。
- `trial_intro` 允许中途只有单个回复的连续选项页。`trial` 同时指定场界、召唤点、观战点、落地点、时限与胜利进度。`retry_trial` 仅用于失败后重新开战，不能当作胜利结果。
- `soul_use`、`narration`、`evacuate` 分别等待实际收纳、三行字幕点击和撤离对话。落幕数据位于实例 `kubejs/assets/beloong/opening/epilogue.json`。提前落入龙宫虚空并成功救援只授跳关，不补奖励或改写个人出生点。普通跨维不结算。
