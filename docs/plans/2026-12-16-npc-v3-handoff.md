# 化龙核心 NPC V3｜新会话交接

2026-12-17 · 序章与末的 ChatBox 立绘 V2.1 已验收

**本阶段已收尾。** 作者实机确认正常。沿用 NPC V3 和三段正式演出，保留现有进度。无需重建、重装或重新开展审查。多人、专服、超宽屏、英文排版和全部分支组合没有单独的完整验收记录。

## 1. 先认清三个仓库

| 用途 | 本机位置 | 本轮交接记录 |
|---|---|---|
| 化龙核心 NPC | `D:\Minecraft\BeLoong-Core-NPC` | 分支 `NPC`。首次立绘提交 `8dd8a12`，本次收尾时本机仍显示 12 张 PNG 相对该提交有差异。提交由作者管理 |
| 化龙整合包 | `D:\BeLoong\.minecraft\versions\BeLoong` | 分支 `dev`，`a3e13db4` 含三段剧情和正式 JAR。提交由作者管理 |
| Blender 立绘 | `D:\Blender\BeLoong_Portraits` | 分支 `main`，正式标签 `mo-v2.1`，提交 `a3e0689`。首版归档 `61d6b6d`。工程与图片用 Git LFS |

先读 `D:\Minecraft\AGENTS.md` 和[项目约定](../../AGENTS.md)。工作区状态会变化，接手时重新核对。NPC 开发在带 `-NPC` 的检出进行。模组内的主题、整合包剧本和 Blender 源工程分别维护。

```powershell
git -C 'D:\Minecraft\BeLoong-Core-NPC' status -sb
git -C 'D:\BeLoong\.minecraft\versions\BeLoong' status -sb
git -C 'D:\Blender\BeLoong_Portraits' status -sb
```

只拿模组无法还原序章。以下清单相对整合包根目录。

| 作用 | 文件 |
|---|---|
| 核心 | `mods/beloong-1.1.3.jar` |
| 剧情与角色 | `kubejs/data/beloong/beloong/npc_script/` 下的 `prologue.json`、`mo.json`、`dihuang_loong.json`、`other.json` |
| 石碑事件 | `kubejs/data/beloong/advancement/story/stone_use.json` |
| 正式演出 | `kubejs/data/beloong/chatbox/dialogues/prologue/` 下的 `awakening.json`、`waystone.json`、`assistance.json` |

## 2. 作者已经定下的规则

- **线性剧情按玩家、剧情线和当前幕推进。** 原版进度可以记录里程碑、作为明确指定的历史条件或本幕事件。玩家提前得到后段进度，不能据此推断当前章。序章从本轮 CG 正式开场后建立书签。新系统正常保存、重进和超时重开仍然需要支持。作者已取消旧存档进度迁移。
- **剧情尽量由数据包编排。** 常规新增台词、选项、路线和已有动作组合放在整合包。正文放语言文件，剧本引用翻译键。用户希望由助手完成编写，说明时优先用游戏里的例子。
- **万物皆可 NPC。** 普通实体也能按类型和标签参与。默认交谈键为可改绑的 F，右键可单独配置。与换手共用 F 时，只有看得见、当前有效的交谈提示才优先。
- **核心对话与 ChatBox 平行存在。** 普通交谈、分支、交易与带路沿用核心。三处旧传音改为末的正式演出，使用 `beloong:gal/mo`。进入后锁定移动，禁止主动退出，允许未读快进，遇到选项停下。断线不结算，再次进入仍有效的演出时从该段开头重播。翻页和结算按玩家独立处理。
- **UI 延续原神式交谈布局。** 选项使用半圆左端、图标和语言文件颜色。保留原有黄色格式码 `§e`，不要统一剥掉。只有明确的返回选项才用 `$back`。
- **命名要分清。** NPC 叫「末」，星辰龙玩家化形叫「末影龙娘」。不要因共用模型就合并名字或批量替换资源 ID。

## 3. 序章走到哪里

整合包目前有 1 条剧情 `beloong:prologue`、3 个角色定义、3 条带路路线。剧情写到玩家化龙并与末告别。当前幕可在允许命令的世界用 `/beloong story @s beloong:prologue` 查询。

| 幕 | 玩家看到的流程与完成条件 |
|---|---|
| `opening` → `meet` | 末登场，CG 结束后播放「苏醒」。与末交谈并确认跟随 |
| `stone` → `teach` | 末走第一条路线。玩家本幕正常使用龙宫主殿石碑，Waystones 确认本人已激活，再找末听讲解。底座在龙宫 `[0, 78, -57]`，上下半块都可。潜行编辑不算，提前激活过可再次使用。末抵达且玩家距碑座中心 9 格内触发教学。教学后等 600 游戏刻，仍未激活且在 12 格内时关心一次。看完演出不能替代使用石碑 |
| `walk_throne` → `audience` | 末走第二条路线。末真实抵达且玩家进入觐见区后，才可与帝交谈。两条回答均能汇合 |
| `ask` → `walk_pool` | 向末询问化龙池。末获得加速并走第三条路线，双方到场后开放池边话题 |
| `pool` → `transform` → `farewell` → `done` | 池边交谈、化龙、告别。末回入口，查询显示 `done [completed]` |

如果作者下一步想写化龙后的剧情，优先考虑另建一条线，设置 `"after": "beloong:prologue"`。已完成的书签为 `done`，直接在原数组尾部加幕不会让已通关玩家继续。复用末时将新话题加进已有角色入口，避免重复注册。后续剧情内容尚未定案。

## 4. 按任务查找文件

### 编写故事或对白

整合包数据根为 `D:\BeLoong\.minecraft\versions\BeLoong\kubejs\data\beloong\`。注意下面的 `beloong/` 子目录确实存在。

| 要做的事 | 从哪里开始 |
|---|---|
| 剧情先后、目标、进出幕动作、演出时机 | `beloong/npc_script/prologue.json` |
| 末和帝的正式分支 | `beloong/npc_script/mo.json`、`dihuang_loong.json` |
| 白龙商店 | `beloong/npc_script/other.json` |
| 分身、开场 CG、超时与保留规则 | `beloong/npc_story/mo.json` |
| 修改带路坐标 | 前两条在模组 `src/main/resources/data/beloong/beloong/npc_route/`，第三条在整合包 `beloong/npc_route/mo_route_3.json` |
| 演出内容和外观 | 整合包 `chatbox/dialogues/prologue/`，模组[末主题](../../src/main/resources/data/beloong/chatbox/theme/gal/mo.json)与[立绘](../../src/main/resources/assets/beloong/textures/chatbox/gal/mo/portraits/) |
| 中英文文本 | 模组 `src/main/resources/assets/beloong/lang/` 与整合包 `kubejs/assets/beloong/lang/`。先搜翻译键确认归属 |

### 修改模组能力

Java 根目录为 `src/main/java/com/zonlong/beloong/`。以下路径均相对该目录。

| 入口 | 职责 |
|---|---|
| `npcstory/NpcScripts.java` | 剧本、角色、路线成批校验和发布。加载失败时保留上次成功的定义。检查进度依赖及结局从入口是否静态可达 |
| `npcstory/StoryProgress.java`、`StoryCommands.java` | 玩家书签 `BeloongStoryV1`、幕、轮次、目标、引导、管理员查询与恢复 |
| `npcstory/NpcPrologueHandler.java`、`NpcStoryHandler.java`、`PendingStoryRevoke.java` | CG 开场、私有分身、租约、离线结算与超时重开 |
| `npcstory/ScriptTalk.java`、`NpcActions.java`、`InteractionPayload.java` | 服务端话题筛选、已选路径的轮次绑定、回复、动作断点。对话协议为 5，多人须同步更新两端 |
| `entity/NpcEntity.java`、`entity/ai/NpcRouteGoal.java` | 路线归属、路点、真实终点回执、受阻重试。不能仅凭下标越界认定抵达 |
| `npcstory/WaystoneObjective.java` | 将石碑点击、隐藏进度与 Waystones 个人激活状态关联起来 |
| `client/NpcInteraction.java`、`NpcDialogueScreen.java`、`NpcDialogueOptionButton.java` | F 提示与右键分流、交谈界面、长文本分页 |
| `npcstory/ScenePlayback.java`、`compat/chatbox/SceneScript.java` | 玩家演出会话、剧本页与结局核验 |
| `client/StorySceneScreen.java`、`ScenePlayer.java`、`MoRenderer.java` | 进出场、阅读与暂隐。末的人物页临时隐藏场景内同角色实体以免重影 |

排查卡幕时先查当前幕、演员坐标和路线。`/beloong story @s beloong:prologue retry` 可重试受阻路点，已到终点时不会折返。若状态是 `blocked`，先修正失败步骤并重载，再用 `retry` 继续。动作断点按下标保存，修复期间保持已成功步骤的顺序。`set <幕名>` 会跳过入幕动作，仅适合明确的定位或恢复操作。

## 5. 已验收版本与资料时效

- 2026-12-17 的安装文件 SHA-256 为 `FB64D3D7928220FA3A78320C82E53B4E9A5BCA113C73319E0E9E7AD7E0E0F954`。历次构建使用相同文件名，早期交接和初版记录中的散列只对应当时构建。
- [NPC 系统总设计](../NPC系统总设计.md)以 rev 8 的个人演出机制和 rev 9 的立绘接入为准。[主题设计](2026-12-16-npc-chatbox-mo-design.md)的 §9 记录逐页映射，§10 记录 V2.1 定稿。[实施计划](2026-12-16-npc-chatbox-mo-plan.md)末尾是交付记录。
- [剧情设计](2026-12-16-npc-story-stages-design.md)和[交互设计](2026-12-16-npc-dialogue-interaction-design.md)保留 V3 基础规则。[剧本使用与验收](../NPC剧本使用与验收.md)包含三条原生预览命令。直接打开剧本可看构图和选项，核心个人进度与实体显隐需由正式流程触发。
- [V3 审查记录](../reviews/2026-12-16-npc-v3-code-review.md)保留的是修复前的问题与行号。第 2–4、6–21 项共 19 项已处理，第 1、5 项属于不再支持的旧档迁移，第 22 项重复提示随传音改版一并收起。F 闪回、村民循环、黄字和传音自动消失也已处理。不要从旧勾选框重新派发修复任务。

## 6. 立绘制作与后续范围

在 Blender 仓库先看 `README.md` 和 `docs/2026-12-17-portrait-workflow-design.md`。角色使用 YSM 完整原模衍生的专用工程，原模贴图外链。初遇时保留克制的表情、方块五指手套与左手龙爪。V2.1 在 V2 布光基础上单独调暖皮肤。

| 用途 | 相对 Blender 仓库根目录 |
|---|---|
| 正式工程 | `01_Characters/mo/v2_1/mo_portrait_v2_1.blend`，内含 48 个姿态资产 |
| 批量重建 | 按 `06_Tools/README.md` 执行 `skin edition` 和 `skin source`。未加 `skin` 会生成 V2 |
| 预览与交付 | `05_Previews/mo/v2_1/index.html` 为三版对照。只交付 `04_GameAssets/mo/v2_1/` 的 12 张透明 PNG，保留模组同名元数据 |
| 剧情映射 | `04_GameAssets/mo/story.csv`，25 页人物台词与 3 页旁白。首两页旁白后，在「……醒了？」首次出现，姓名保持「？？？」 |

本期到此结束。新角色、好感度、个人线、回忆与动态立绘均未排期。待作者提出下一项需求再继续。
