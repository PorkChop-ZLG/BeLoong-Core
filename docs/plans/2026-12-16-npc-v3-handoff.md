# 化龙核心 NPC V3｜新会话交接

2026-12-16 · 写给没有前文的接手会话

**本轮已经收尾。** 作者装入修复版后在化龙整合包实机测试，反馈「我测试下来都很正常」，明确不再审查。请把这个版本当作后续开发基线。当前没有待执行的修复任务，等作者给出新目标。没有单独的多人、专服或每个异常场景的验收记录。

## 1. 先认清两个仓库

| 用途 | 本机位置 | 交接时状态 |
|---|---|---|
| 化龙核心 NPC 模组 | `D:\Minecraft\BeLoong-Core-NPC` | 分支 `NPC`，HEAD `c4bc504`，较本地记录的 `origin/NPC` 领先 2 个提交。写本文前工作树干净 |
| 化龙整合包实例 | `D:\BeLoong\.minecraft\versions\BeLoong` | 分支 `dev`，HEAD `192b85cd`，较本地记录的 `origin/dev` 领先 1 个提交，NPC 剧本和 jar 仍有未提交改动 |

接手后先看 `D:\Minecraft\AGENTS.md` 和 [项目约定](../../AGENTS.md)，再核对两处的分支和工作树。`D:\Minecraft\BeLoong-Core` 是另一个检出，NPC 工作在带 `-NPC` 的目录进行。上述提交和远端差距只是交接快照，没有重新抓取远端。作者自己提交，本次没有代为提交或推送。

```powershell
git -C 'D:\Minecraft\BeLoong-Core-NPC' status -sb
git -C 'D:\Minecraft\BeLoong-Core-NPC' log -3 --oneline
git -C 'D:\BeLoong\.minecraft\versions\BeLoong' status -sb
```

模组提交顺序为 `a0ececf`（同步主线后的基点）→ `63f5f49`（V3 重构）→ `c4bc504`（V3 修复）。此前记录若还停在 `63f5f49`，以修复提交为准。

**最容易漏掉的是整合包侧未跟踪的 JSON。** 只拿模组仓库重建无法还原本次验收的序章。以下清单相对整合包根目录。

| 状态 | 文件 |
|---|---|
| 已修改 | `mods/beloong-1.1.3.jar` |
| 已修改 | `kubejs/data/beloong/beloong/npc_dialogue/` 下的 `mo.json`、`dihuang_loong.json`，已移除旧回复，避免再次跳去旧 ChatBox 流程 |
| 未跟踪 | `kubejs/data/beloong/beloong/npc_script/` 下的 `prologue.json`、`mo.json`、`dihuang_loong.json`、`other.json` |
| 未跟踪 | `kubejs/data/beloong/advancement/story/stone_use.json` |
| 未跟踪 | `kubejs/data/beloong/chatbox/dialogues/guide/` 下的 `call.json`、`stone.json`、`reminder.json` |

同一工作树还有 `config/PaginatedAdvancements.json5`、`config/biomeswevegone/world_generation.json` 和 `options.txt` 的变动。它们不在这次 NPC 交付清单内，保留原状。不要为了清理工作树而覆盖整合包文件。

## 2. 作者已经定下的规则

- **线性剧情按玩家、剧情线和当前幕推进。** 原版进度可以记录里程碑、作为明确指定的历史条件或本幕事件。玩家提前得到后段进度，不能据此推断当前章。序章从本轮 CG 正式开场后建立书签。新系统正常保存、重进和超时重开仍然需要支持。作者已取消旧存档进度迁移。
- **剧情尽量由数据包编排。** 常规新增台词、选项、路线和已有动作组合放在整合包。正文放语言文件，剧本引用翻译键。用户希望由助手完成编写，说明时优先用游戏里的例子。
- **万物皆可 NPC。** 普通实体也能按类型和标签参与。默认交谈键为可改绑的 F，右键可单独配置。与换手共用 F 时，只有看得见、当前有效的交谈提示才优先。
- **面对面对话用核心，远程引导用 ChatBox。** 核心负责多段分支、返回、已读、历史、原生动作和路线。末带路直接调用路线系统。ChatBox 只承担序章中的远程提示。左键确认前提示保留，玩家直接交谈或完成目标会撤销过时提示。未确认且仍有效的提示在重进后可恢复。
- **UI 延续原神式交谈布局。** 选项使用半圆左端、图标和语言文件颜色。保留原有黄色格式码 `§e`，不要统一剥掉。只有明确的返回选项才用 `$back`。
- **命名要分清。** NPC 叫「末」，星辰龙玩家化形叫「末影龙娘」。不要因共用模型就合并名字或批量替换资源 ID。

## 3. 序章走到哪里

整合包目前有 1 条剧情 `beloong:prologue`、3 个角色定义、3 条带路路线。剧情写到玩家化龙并与末告别。当前幕可在允许命令的世界用 `/beloong story @s beloong:prologue` 查询。

| 幕 | 玩家看到的流程与完成条件 |
|---|---|
| `opening` → `meet` | 末登场，CG 结束后呼唤玩家。与末交谈并确认跟随 |
| `stone` → `teach` | 末走第一条路线。玩家本幕正常使用龙宫主殿石碑，Waystones 确认本人已激活，再找末听讲解。底座在龙宫 `[0, 78, -57]`，上下半块都可。潜行编辑不算，提前激活过可再次使用。末抵达只决定何时提示 |
| `walk_throne` → `audience` | 末走第二条路线。末真实抵达且玩家进入觐见区后，才可与帝交谈。两条回答均能汇合 |
| `ask` → `walk_pool` | 向末询问化龙池。末获得加速并走第三条路线，双方到场后开放池边话题 |
| `pool` → `transform` → `farewell` → `done` | 池边交谈、化龙、告别。末回入口，查询显示 `done [completed]` |

如果作者下一步想写化龙后的剧情，优先考虑另建一条线，设置 `"after": "beloong:prologue"`。已完成的书签为 `done`，直接在原数组尾部加幕不会让已通关玩家继续。复用末时将新话题加进已有角色入口，避免重复注册。后续剧情内容尚未定案。

## 4. 按任务查找文件

### 编写故事或对白

整合包数据根为 `D:\BeLoong\.minecraft\versions\BeLoong\kubejs\data\beloong\`。注意下面的 `beloong/` 子目录确实存在。

| 要做的事 | 从哪里开始 |
|---|---|
| 剧情先后、目标、进出幕动作、传音时机 | `beloong/npc_script/prologue.json` |
| 末和帝的正式分支 | `beloong/npc_script/mo.json`、`dihuang_loong.json` |
| 白龙商店 | `beloong/npc_script/other.json` |
| 分身、开场 CG、超时与保留规则 | `beloong/npc_story/mo.json` |
| 修改带路坐标 | 前两条在模组 `src/main/resources/data/beloong/beloong/npc_route/`，第三条在整合包 `beloong/npc_route/mo_route_3.json` |
| 传音内容和外观 | 整合包 `chatbox/dialogues/guide/`，模组 [引导主题](../../src/main/resources/data/beloong/chatbox/theme/guide.json)。旧 ChatBox 长对话文件还在，部分翻译键仍被核心使用 |
| 中英文文本 | 模组 `src/main/resources/assets/beloong/lang/` 与整合包 `kubejs/assets/beloong/lang/`。先搜翻译键确认归属 |

### 修改模组能力

Java 根目录为 `src/main/java/com/zonlong/beloong/`。以下路径均相对该目录。

| 入口 | 职责 |
|---|---|
| `npcstory/NpcScripts.java` | 剧本、角色、路线成批校验和发布。加载失败时保留上次成功的定义。检查进度依赖及结局从入口是否静态可达 |
| `npcstory/StoryProgress.java`、`StoryCommands.java` | 玩家书签 `BeloongStoryV1`、幕、轮次、目标、引导、管理员查询与恢复 |
| `npcstory/NpcPrologueHandler.java`、`NpcStoryHandler.java`、`PendingStoryRevoke.java` | CG 开场、私有分身、租约、离线结算与超时重开 |
| `npcstory/ScriptTalk.java`、`NpcActions.java`、`InteractionPayload.java` | 服务端话题筛选、已选路径的轮次绑定、回复、动作断点、传音确认。对话协议为 4，多人须同步更新两端 |
| `entity/NpcEntity.java`、`entity/ai/NpcRouteGoal.java` | 路线归属、路点、真实终点回执、受阻重试。不能仅凭下标越界认定抵达 |
| `npcstory/WaystoneObjective.java` | 将石碑点击、隐藏进度与 Waystones 个人激活状态关联起来 |
| `client/NpcInteraction.java`、`NpcDialogueScreen.java`、`NpcDialogueOptionButton.java`、`GuideOverlay.java` | F 提示与右键分流、交谈界面、长文本分页、传音与左键确认 |

排查卡幕时先查当前幕、演员坐标和路线。`/beloong story @s beloong:prologue retry` 可重试受阻路点，已到终点时不会折返。若状态是 `blocked`，先修正失败步骤并重载，再用 `retry` 继续。动作断点按下标保存，修复期间保持已成功步骤的顺序。`set <幕名>` 会跳过入幕动作，仅适合明确的定位或恢复操作。

## 5. 已验收版本与资料时效

- 实例安装文件为 `D:\BeLoong\.minecraft\versions\BeLoong\mods\beloong-1.1.3.jar`。**修复前后文件名相同。** 交接时重新读取的 SHA-256 为 `2458316D7F5E7B3D43E0C2EC9F8D1E86DBE6D42BC224CE80DFCE263E4B421155`。
- `D:\Minecraft\tools\npc-fix-20261216-185729\` 下的 `previous` 保存修复前文件，`package` 保存本轮部署副本，`build.log` 为构建记录。它们在仓库外。更早的 `npc-20261216-171711` 不是本轮验收包。
- 上轮在 NPC 项目中使用 Java 21 和 `.\gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache -x test --console=plain` 构建成功。作者随后实测正常。仅在新任务需要构建时参考此命令。
- [NPC 系统总设计](../NPC系统总设计.md) 以文末 **rev 6** 为准。[剧情设计](2026-12-16-npc-story-stages-design.md)与[对话设计](2026-12-16-npc-dialogue-interaction-design.md)以各自 **rev 2** 为准。[剧本使用与验收](../NPC剧本使用与验收.md)有完整实测路径和字段说明。上述文档中的「待验收」写于作者反馈前，本交接记录了后续结果。
- [V3 审查记录](../reviews/2026-12-16-npc-v3-code-review.md)保留的是修复前的问题与行号。第 2–4、6–21 项共 19 项已处理，第 1、5 项属于不再支持的旧档迁移，第 22 项重复提示随传音改版一并收起。F 闪回、村民循环、黄字和传音自动消失也已处理。不要从旧勾选框重新派发修复任务。

## 6. 留给下一次讨论

**ChatBox 立绘仍未制作。** 作者已有参考图 `D:\DSH Latest\tools\final\enderdragon-girl-sheet-final-1920x1080.jpg`，交接时确认文件存在。该图为高清二次元画风，作者倾向方块人画风或直接从模型取景。待作者决定后再做，暂不接入原图。

本轮作者要求独立处理，不开子代理、不做自动化测试、不用 Computer Use，实测由作者完成。新会话按作者最新指示确定工作范围。作者说「先讨论」时只讨论，得到实施指示后再改动。当前仅完成交接，无需重建、覆盖整合包或启动新一轮审查。
