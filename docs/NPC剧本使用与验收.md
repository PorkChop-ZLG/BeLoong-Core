# 化龍 NPC 剧本使用与验收

2026-12-16 · 适用于已部署的新 NPC 系统。下列步骤供玩家手动验收，目前没有实机结果。

## 一、先看玩家体验

完整重启整合包。推荐开一个允许命令的新世界，旧档用副本。普通玩家无需命令。下表中的幕名可以用管理员命令 `/beloong story @s beloong:prologue` 查看。

| 当前幕 | 怎么操作 | 应当看到什么 |
|---|---|---|
| `opening` | 等登场 CG 结束 | 恢复控制后，末呼唤玩家。立刻交谈则不再补播 |
| `meet` | 靠近末，按 F，选「这里是什么地方？」 | 本模组对话一直讲到确认跟随。ESC 中断后还能重开 |
| `stone` | 跟着末到石碑，先不动 | 到达时一次传音。约 18 秒后若还没操作，再补一次。此后不反复催促 |
| `teach` | 用原版使用键操作石碑，关闭石碑界面，再与末交谈 | 出现石碑问题。两种追问都能继续，最后前往龙王处 |
| `walk_throne` | 先到龙王前面等末 | 末本次路线结束且自己在觐见区域才开放觐见 |
| `audience` | 和帝交谈，选觉醒或拯救分支 | 各有不同回应。确认收尾后，末起身 |
| `ask` | 和末交谈，问化龙池位置 | 确认后末获得加速并开始第三条路线 |
| `walk_pool` | 跟到化龙池 | 双方到场后才出现池边话题 |
| `pool` | 交谈，中途退出再重新开始 | 只有最后确认才完成池边交谈 |
| `transform` | 在化龙池变成龙 | 当前已经是龙则直接开放告别，无须再变一次 |
| `farewell` | 和末告别 | 末回入口，保留分身，查询显示 `done`。重登不重复结算 |

### 专门验证旧问题

1. 用另一个新档，在第一次跟随前先用石碑、先到化龙池再回来。也可以在 `meet` 时用 `/advancement grant @s only beloong:npc/4_1` 模拟提前领到地点进度。末仍应只提供初次话题。进入 `stone` 后仍需本幕使用石碑。
2. 这次在末到石碑前抢先使用。应能继续教学，末抵达时不再提醒。操作后重登，书签不回到开场。
3. 交谈时用 A 切换自动翻页，H 打开或关闭回顾。自动播放应停在选择处。切换 GUI 缩放，检查半圆、图标、长选项换行与离开按钮。
4. 在方便测试的空地执行 `/summon minecraft:villager ~ ~ ~2 {Tags:["beloong_guide"],VillagerData:{type:"minecraft:plains",profession:"minecraft:farmer",level:2}}`。靠近按 F 询问，返回后该问题变暗。右键应交易。普通未标记村民不受影响。转身再按 F 应正常换手。在控制设置的「化龙核心 · NPC」中改键，提示也要改变。
5. 两个角色重叠时可设置「切换交谈对象」按键。隔墙、切维度、离开范围后不能与原目标继续交谈。白龙的商店按钮应打开原有商店。
6. 多人需要两端更新模组、服务端安装剧本。让两名玩家分别停在不同幕，确认选项、传音、末的移动与通关互不影响。

### 卡住时

- `/beloong story @s beloong:prologue` 显示幕名和已加载向导的坐标、路线及路点下标。记录当时的幕名、上一项操作和截图。没有权限时使用开启命令的测试档。
- 路线受阻时优先移走障碍，在末身边尝试「请再带我走一遍」。管理员也可用 `/beloong story @s beloong:prologue retry` 重试。尚在同一路线上时仅重走当前路点。
- `/beloong story @s beloong:prologue set <幕名>` 只用于修复或测试。需已完成开场、序章尚未结束且末已加载。它不会替你移动演员到该幕、补发奖励或执行入场动作，优先在副本使用。
- 日志搜索 `NPC scripts: loaded`。本次整合包数据为 1 条剧情、4 个角色定义。出现 `rejected reload`、`paused`、`unresolved stage` 时保留上下文。旧档显示 `pending_review` 代表旧终点与前置证据冲突，先备份再处理。
- 旧存档自动迁移。以前是否听完池边对话没有独立证据，可能要再听一次。超时重开仍回龙宫入口右键锚点。不要拿撤销序章根进度当作普通跳幕命令，它会撤掉演员轮次。

## 二、以后写剧情看哪里

整合包目录为 `D:\BeLoong\.minecraft\versions\BeLoong\kubejs\data\beloong\`。剧本是数据包 JSON，不需要写 KubeJS 脚本。以下路径相对该目录。

| 文件 | 内容 |
|---|---|
| `beloong/npc_script/prologue.json` | 主线顺序、完成条件、演员和引导 |
| `beloong/npc_script/mo.json` | 末的五个正式话题、各段翻译键和回复 |
| `beloong/npc_script/dihuang_loong.json` | 帝的两条分支和共同结局 |
| `beloong/npc_script/other.json` | 白龙商店、带标签村民的询问与返回示例 |
| `advancement/story/stone_use.json` | 本幕专用隐藏判据。判定指定区域的石碑使用，不读取石碑模组的个人解锁清单 |
| `chatbox/dialogues/guide/` | 末的呼唤、石碑指引和补充提醒 |
| `beloong/npc_story/mo.json` | 原有开场 CG、锚点、租约和通关后保留分身 |

### 剧情和演员

每个剧本文件可包含 `stories` 对象、`roles` 数组或两者。用 `_comment` 加说明。未知字段、无效段落跳转、错误路线和循环前置会拒绝这一批剧本。新增的普通剧情不用设置 `prologue`，此标志专供末的开场和旧档迁移。角色数据按实体类型与可选 `tag` 匹配，带标签的定义优先。多条线共用同一个人时，话题写进同一个角色入口。

- 剧情 ID 下按 `stages` 数组顺序推进。可选 `after` 等另一条剧情完成，`start` 等一个进度，`dimension` 限制维度。没有前置时自动开始。`actor` 是该玩家的私有分身类型，普通公共角色剧情可以省略。
- 幕的 `id` 写入存档，不随顺序变动。结束值为 `done`。需要新增章节时建议另建一条线，以 `after` 接上前一章。直接在已结束的数组尾部加幕不会重新打开已通关的旧档。
- 条件同时满足才完成。`history` 看曾经得到的进度，`event` 指向本幕独占的无显示隐藏进度，进入时重新启用。`area` 为方块坐标下界 XYZ、上界 XYZ，含边界。`dragon` 检查当前龙形态。`result` 等待对话的具名结果。
- `route` 在进入时直接指派路线，额外写 `arrival: true` 才要求走完。`enter` 和 `finish` 分别列入场、收尾动作。`mirror` 在通过后兼容授予旧进度。
- `hints` 中填 `chatbox` 资源 ID 和 `text` 回退翻译键。可选 `arrival`、`waypoint` 和 `delay`。路点按已经通过的数量计算，等待时间按游戏刻计算。每幕每条只提示一次。ChatBox 使用 `isScreen: false` 和 `start` 组的短句。

### 对话和动作

- 角色写 `entity`、可选 `name` 翻译键、`tag`、`range`（1 至 12 格）、`key`、`prompt`、`icon`。右键 `right` 可为 `off`、`any`、`empty_hand`。默认没有话题就不显示，可用 `require_topic: false` 提供纯台词。
- `nodes` 按名称定义段落，`root` 默认 `start`。段落可写 `speaker` 切换说话人，`pages` 是翻译键列表，`enter` 进入时执行，`choices` 按书写顺序显示。某一页需要独立演出时，将其单独分段。
- 选项的 `text` 是翻译键。`story` 和 `stage` 成对限定当前幕。`next` 跳到指定段或 `$back` 返回。省略跳转即结束交谈。指定 `result` 才交回同名结果。只关界面不会推进。可用 `read` 指定已读标记，听完后通过同名 `read` 动作写入。
- `when` 可组合 `advancement`、`completed`、`dimension`、`item`、`dragon`、`species`、`growth_min`、`growth_max`、`read`、`stalled`。默认全部满足，`negate` 反转整体。图标可选 `talk`、`story`、`leave`、`back`、`shop`。
- 选项 `actions` 与阶段动作共用 `type`。支持 `route`、`stop_route`、`retry`、`emote`、`stop_emote`、`teleport`、`effect`、`look`、`sound`、`cg`、`chatbox`、`shop`、`read` 和 `command`。一般参数写 `value`，传送用 `position`，效果可写 `duration`、`amplifier`、`particles`。可用 `actor` 指定玩家的私有演员。动作可用全局唯一的 `once` 键防止同一玩家重复领取。
- 指令来自可信服务端数据包，以玩家为执行者、权限等级 2 运行，不能接收客户端提供的命令文本。不要给可重复打开的段落直接挂无保护奖励。命令被派发不代表第三方任务成功，需要确认结果的任务请单独设置判据。
