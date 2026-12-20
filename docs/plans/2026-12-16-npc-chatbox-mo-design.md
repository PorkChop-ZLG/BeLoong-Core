# 化龙核心 · ChatBox 剧情演出与末的末影龙主题

2026-12-21 · 演出规则见 §8，末的立绘接入见 §9，V2.1 美术定稿见 §10，当前交付规格见 §11。NPC 对话和 ChatBox 平行承载不同场景。[总设计 rev 10](../NPC系统总设计.md)取代 rev 6 中的传音规则。[实施计划](2026-12-16-npc-chatbox-mo-plan.md)

## 1. 范围与角色

每个角色拥有独立主题。首期只写 NPC「末」的序章，建议 ID 为 `beloong:gal/mo`。剧本显式指定主题，旁白、玩家回应、暂未揭名的「？？？」沿用本段主角的主题。以后多人同场由剧本选主视角，避免逐句换肤。保留 NPC 与星辰龙玩家化形「末影龙娘」的身份区分。

普通询问、交易、带路继续用 NPC V3。一次完整的情境交谈用 ChatBox，允许事件触发或从 NPC 选项进入。今后独立 GalGame 可复用播放入口，无须绑定实体。好感度、个人线、回忆、存读档和其他角色主题留待以后。末的立绘已由 YSM 原模衍生的 Blender 专用模型输出为透明 PNG。

## 2. 序章三段

| 入口与建议剧本 | 玩家经历 | 完成与失效 |
|---|---|---|
| 开场 CG 后，meet · awakening | 从旁白进入「？？？」的呼唤。询问身份、询问处境或保持沉默，各有回应，最后邀请玩家走近 | 结束后恢复行动。由面对面交谈完成自我介绍、确认跟随并发出 follow |
| stone · waystone | 末真实抵达、玩家接近且目标未完成时介绍石碑。「怎么使用」「有什么用」听完回到菜单，「我明白了」结束 | 结束后亲自操作。玩家提前激活则跳过失效剧情。后续 teach 避免重复教学，保留龙王话题 |
| stone · assistance | 上段结束后仍未操作才开始计时。末询问是否遇到困难，按找不到石碑、不懂按键、想再看看分别回答 | 每轮至多完成一次。完成目标立即撤销。按键显示实际绑定，避免写死右键 |

以上选项为编剧示意。原提醒为 360 tick，正式演出等待时长待实测。阅读时间不计入提醒。任何对话结果都不能代替 Waystones 对本人本幕操作的确认。未改动其余带路、觐见、化龙与告别。

## 3. 界面与演出

作者选定东方幻想与现代 GalGame 的组合，三项均为 B。两侧留白的悬浮面板、细线与低对比暗纹、纯图标加原生悬浮说明。末的辨识点为黑曜石切面、紫晶龙瞳、收拢的双翼与少量方形末影粒子。东方感来自折线回纹和收尖的角饰。取消通用玉青主色，避免厚金框、大片发光和大幅龙形插画。

以下色值、比例、时长为首稿试排值。未来按实机阅读效果调整。

| 部位 | 末的主题 |
|---|---|
| 底板 | 暗紫黑 #100D1D 到 #21172F，中央较实，边缘透景。上沿淡紫银 #CBB5EC，角部少量香槟金 #E6C692 |
| 角色与台词 | 开放式姓名区左对齐，暖金姓名，正文近白，保留语言文件 §e、§6。旁白留空姓名，避免空牌匾 |
| 排版 | 参考 16:9，面板宽约 92%，高约 28%，底边留 3%。正文起点约 12% 屏宽，行宽约 72%，每页通常 2～3 行 |
| 选项 | 水平居中，从面板上方往上堆叠，宽约 45%，每项占 7～8% 屏高。暗紫底、悬浮亮紫边与菱形指示、锁定灰纹。贴图内留垂直间距 |
| 功能 | 右下从左到右为书页回顾、环形播放、双箭头快进。悬浮与持续开启共用高亮贴图。翻页菱晶与功能图标分开 |
| 背景 | 实景叠轻暗角，保留角色脸部空间。独立场景和全屏 CG 可复用面板。右键隐藏文字层后保留背景与立绘 |

进入约 0.6 秒，先收 HUD 和世界输入，压暗环境，再让面板轻微上移淡入。普通翻页只更新演出内容。文字完成由 dialogBox 的 end 事件 show @Options，出现选择时停止推进。结束约 0.6 秒，淡出后再关闭。连续接 CG 或 NPC 时避免闪现 HUD。首选原生动画，验证跨页重置、快进与关闭时序后再定。原生 closeDialogBox 立即清理画面和声音，不能把退场动画挂在关闭之后。

## 4. 阅读约定

剧本用 isScreen=true、isPause=false、isEsc=false、hideGui=true、isHistoricalSkip=false。禁止主动退出与世界操作，允许快进未读。左键补全文字或推进，选项必须由玩家选择。右键暂隐、再点击恢复。回顾只读本段，关闭后清空。原生历史页沿用现状。世界不暂停，避免在危险中抢界面，首期限定龙宫。不得用无限无敌处理风险。

## 5. 播放与存档

1. 核心按玩家串行调度，检查剧本、入口、当前幕与轮次。其他界面或 CG 占用就等待，过期即撤销。开始前关闭原 NPC 交互并收回提示，避免 GuideOverlay 在 Screen 打开后撤掉剧情。
2. ChatBox 原生 JSON 管翻页、演出、options 与 next。普通回应和循环问答留在剧本里。需要对外返回时进入约定结束组，如 end_finish、end_follow。只传翻译键，文本中英同步。不要把奖励、传送、路线塞进普通翻页命令。
3. 服务端校验发起玩家、播放标识、剧本、允许结果与仍有效的书签。SkipChatEvent 的 -1 只表示关闭。须区分读完末页和异常撤销，正常完成才结算一次。验证原生回传能力，不足时补核心确认消息。
4. 按调用约定恢复自由行动、重新核验距离与话题后返回 NPC，或把结果交给 V3 推进。断线等中断不结算，仍有效则从本段开头重播，已完成段落不重复。资源失败恢复操作并允许重试。多人各自独立，核对 ChatBox 队长广播。
5. 只处理化龙发起的会话。优先使用原生 API、事件和资源，避免修改 ChatBox 或新增 Mixin。其他角色以后复用约定，显式指定各自主题。

## 6. 实现依据

- 播放入口见 [ScenePlayer](../../src/main/java/com/zonlong/beloong/client/ScenePlayer.java)、[StorySceneScreen](../../src/main/java/com/zonlong/beloong/client/StorySceneScreen.java)。[StoryProgress](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java) 与 [ScriptTalk](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java) 共用 [ScenePlayback](../../src/main/java/com/zonlong/beloong/npcstory/ScenePlayback.java)。首版使用[角色主题](../../src/main/resources/data/beloong/chatbox/theme/gal/mo.json)和原生组件，进出场各 560 毫秒。
- 本机参考根为 D:/Minecraft/开源模组参考文件/chatbox/src/main/。查 resources/data/test/chatbox/theme/gal.json 及 java/com/zhenshiz/chatbox/ 下的 data/ChatBoxTheme.java、component/ChatOption.java、component/FunctionalButton.java、client/screen/ChatBoxScreen.java、utils/chatbox/ChatBoxUtil.java、event/ChatBoxServerEvents.java。实施以实际依赖 JAR 为准。

## 7. 末影龙主题首稿预览

三张图使用同一座虚构龙宫作衬景。以下图片是设计阶段的合成概念图，实机使用独立透明贴图、游戏字体和当前世界背景。图中龙翼姓名牌与底板分离，旁白整块收起。落地时需验证独立组件的跨页显隐，避免空牌残留。三图均未加入角色立绘。

### 旁白

![苏醒时收起姓名牌](assets/2026-12-16-chatbox-mo/narration.png)

### 剧情选择

![初遇与第二项悬浮高亮](assets/2026-12-16-chatbox-mo/choice.png)

### 末的台词

![石碑教学与底部翻页提示](assets/2026-12-16-chatbox-mo/dialogue.png)

## 8. 修订 rev 2（2026-12-16）｜整合包首版

根据作者确认的范围，首版只实现末的主题和三段演出。下面的数值取代 §2、§3 中的试排建议，后续以实际剧本和主题为准。

- 末抵达后，玩家靠近石碑底座中心 9 格内触发教学。教学读完后约 30 秒（600 游戏刻）还未激活且在 12 格内，触发一次关心。首版延长旧提醒的间隔，给玩家留出走近和操作的时间。
- 面板宽 94%，高 29.6%，底边预留 2%。正文起点约为屏宽的 11.7%，选项宽 46%。角色名牌用对话框附件，旁白清空附件。下图是无字控件拼版，背景色只用于展示透明边缘，实际排版和中英文长度待实机核验。
- §5 中的完成判据采用化龙个人会话。ChatBox 的 `ChatBoxServerEvents.onSkipChat` 会将队长的翻页同步给队员。为保持每位玩家的独立进度，核心接管页序和结果核验，沿用原生的主题与阅读组件。升级依赖直接对齐整合包，未加版本判断或修改第三方源码。

![末的主题控件与选项三态](assets/2026-12-16-chatbox-mo/controls.png)

## 9. 修订 rev 3（2026-12-17）｜末的序章立绘

作者确认本轮接入完整 YSM 原模制作的 Blender 静态立绘，角色称为「末」。初遇在「……醒了？」首次出现，姓名保留「？？？」。两页开场旁白和沉默分支的呼吸旁白只留环境。正式演出以常规五官为主，轻松场景可以另用漫画表情。

### 图层与布局

- [主题](../../src/main/resources/data/beloong/chatbox/theme/gal/mo.json)按 `actor_<名称>` 引用整张透明图。游戏图片位于 [portraits](../../src/main/resources/assets/beloong/textures/chatbox/gal/mo/portraits/)。每页显式列出 `portrait`，默认清空上一页。循环问答、分支跳转和从中间页查看都得到同一表情。
- ChatBox 原生的层级从低到高为暗角 −50、立绘 −25、对话框 0、翻页晶体 5、选项 10、功能按钮 30。立绘在面板下方，所以右键暂隐仍能查看人物。三选项约占横向 27%～73%、纵向 40.3%～65.5%，眼睛和表情应留在其上方，关键手势可伸向两侧。
- 正方形画布水平居中，顶部对齐。宽高都按屏高 100% 计算。原生 ChatBox 的 `portrait_width_percent` 会单独缩放宽度，整合包使用 100。若宽屏上人物变形，先核对该配置和主题的 `widthReference`。
- [个人剧情屏幕](../../src/main/java/com/zonlong/beloong/client/StorySceneScreen.java)对无独立关键帧的 `actor_` 立绘应用本段进退场透明度。中途从旁白进入人物页时用 240 毫秒淡入，连续换表情不重新入场。带自定义动画的资源仍由 ChatBox 控制。原生 ChatBox 直接打开同一剧本时可查看构图和分支，但不经过化龙的淡入、收尾或个人进度回执。

- 只在个人演出中显示末的立绘时，[MoRenderer](../../src/main/java/com/zonlong/beloong/client/MoRenderer.java) 通过 [ScenePlayer](../../src/main/java/com/zonlong/beloong/client/ScenePlayer.java) 核对当前屏幕、主题 `beloong:gal/mo` 和人物页，暂时跳过场景内末实体的绘制。回顾和暂隐沿用当前页，旁白或离场后恢复原有可见性判定。NPC 在服务端的位置、碰撞与路线不变。其他主题和玩家化形不经过这条规则。
- 制作入口在 `D:\Blender\BeLoong_Portraits\01_Characters\mo\v2_1\mo_portrait_v2_1.blend`。工程目录的 `04_GameAssets/mo/story.csv` 与下表对应，PNG 会随核心一起打包，游戏不需要 Blender 或外部原模。

### 剧情对应表

下表剧本位于整合包 `kubejs/data/beloong/chatbox/dialogues/prologue/`。页序从 0 开始，翻译键省略 `beloong.gal.mo.`。12 张图复用于 25 页角色台词，另有 3 页旁白。

| 剧本 | 组 | 页序 | 翻译键后缀 | 贴图名 |
|---|---|---:|---|---|
| `awakening` | `start` | 0 | `awake.water` | 旁白 |
| `awakening` | `start` | 1 | `awake.echo` | 旁白 |
| `awakening` | `start` | 2 | `awake.call` | `gentle` |
| `awakening` | `start` | 3 | `awake.listen` | `curious` |
| `awakening` | `end_identity` | 0 | `awake.answer_who` | `tease` |
| `awakening` | `end_identity` | 1 | `awake.answer_who2` | `smile` |
| `awakening` | `end_identity` | 2 | `awake.invite` | `invite` |
| `awakening` | `end_place` | 0 | `awake.answer_where` | `point` |
| `awakening` | `end_place` | 1 | `awake.answer_where2` | `gentle` |
| `awakening` | `end_place` | 2 | `awake.invite` | `invite` |
| `awakening` | `end_silence` | 0 | `awake.wait` | 旁白 |
| `awakening` | `end_silence` | 1 | `awake.answer_quiet` | `calm` |
| `awakening` | `end_silence` | 2 | `awake.invite` | `invite` |
| `waystone` | `start` | 0 | `stone.see` | `point` |
| `waystone` | `start` | 1 | `stone.trace` | `serious` |
| `waystone` | `menu` | 0 | `stone.ask` | `curious` |
| `waystone` | `use` | 0 | `stone.touch` | `explain` |
| `waystone` | `use` | 1 | `stone.stand` | `tease` |
| `waystone` | `travel` | 0 | `stone.travel` | `calm` |
| `waystone` | `travel` | 1 | `stone.home` | `happy` |
| `waystone` | `end_finish` | 0 | `stone.finish` | `smile` |
| `assistance` | `start` | 0 | `assist.check` | `worried` |
| `assistance` | `end_find` | 0 | `assist.point` | `point` |
| `assistance` | `end_find` | 1 | `assist.wait` | `invite` |
| `assistance` | `end_use` | 0 | `assist.tip` | `serious` |
| `assistance` | `end_use` | 1 | `assist.press` | `explain` |
| `assistance` | `end_look` | 0 | `assist.relax` | `relieved` |
| `assistance` | `end_look` | 1 | `assist.later` | `happy` |

### 原生行为依据

对照本机 `D:/Minecraft/开源模组参考文件/chatbox/src/main/java/com/zhenshiz/chatbox/` 下的 `data/ChatBoxDialogues.java` 的 `setPortraitDialogues`、`client/screen/ChatBoxScreen.java` 的 `getRenderList`、`component/Portrait.java` 的 `realWidth` 和 `component/AbstractComponent.java` 的 `realX`、`realY`。后续升级时复核图层、暂隐和宽高参考轴。

## 10. 修订 rev 4（2026-12-17）｜V2.1 暖肤版定稿

作者确认 V2 的表情、动作与布光，再选定 V2.1 肤色，整合包实测反馈正常。下表作为后续新增立绘的角色依据。

| 方面 | 正式约定 |
|---|---|
| 初遇 | 末与玩家尚不熟悉，保持高冷和庄严。以视线、眉眼和小幅手势表达情绪。保留 `tease` 的似笑非笑、`happy` 的欣慰和 `worried` 的关切。欣慰与释然都保留眼睛 |
| 造型 | 右手戴分指方块手套，左手保留龙爪。立绘模型独立调整，实机实体模型与 YSM 原模保持原样 |
| 色彩 | 沿用低饱和度冷色光，只在皮肤材质加入淡桃色，紫色眼睛和护甲保持原色 |
| 资源 | Blender 仓库标签 `mo-v2.1`，正式图在 `04_GameAssets/mo/v2_1/`。按原名放入模组 `src/main/resources/assets/beloong/textures/chatbox/gal/mo/portraits/`，保留同名 `.png.mcmeta`。§9 的 28 页映射继续生效 |

未来其他角色可以复用制作流程，独立选择绑定、神态和 UI 主题。好感度、个人线和回忆等功能仍留在后续设计范围。

## 11. 修订 rev 5（2026-12-21）｜1024 原生输出

作者对比 512、720、768、1024、1536 和 3072 后认为，低于 1024 时模糊明显，继续提高分辨率的视觉收益很小。沿用 §10 的人物与姿态，更新正式交付规格。

- 模组内置 1024 × 1024 RGBA8 透明 PNG。固定构图，EEVEE 64 次采样，直接渲染并无损压缩。不做独立高清资源包。
- Blender 标签 `mo-v2.1-1024`。用 `06_Tools/mo_v2.py -- skin sprites` 出图，`skin source` 重建工程。源工程、外链贴图、姿态与脚本共同保存。仅显式调用 `skin masters` 时生成 3072 图片。
- 以无 mipmap 的 RGBA8 基础层估算，单张由 9 MiB 降至 4 MiB，全部 12 张驻留由 108 MiB 降至 48 MiB。未测量实际内存和显存。缓存回收保留为上游建议。
