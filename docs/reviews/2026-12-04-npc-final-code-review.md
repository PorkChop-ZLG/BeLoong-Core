# 化龙核心 NPC 系统独立收尾审查

审查基准 `NPC` 分支 `006eab817e5980dd5174318c6523b70ad886060f`。三名独立审查员各负责一个切片，主审逐条复核。证据仅来自该版本 `src` 下与 NPC 有关的 Java 源码。

| 审查切片 | 覆盖范围 |
| --- | --- |
| 剧情与 CG 服务端 | 剧情声明加载、进度、分身索引与存档、租约、在线及离线结算、开场与重开、CG 实例和结算 |
| 实体玩法与命令 | NPC 基类及三个角色、状态和乘坐、飞行与移动、路线、攻击、自动注视、调试可见性、指令权限和目标 |
| 对话、客户端与同步 | 对话筛选和界面、ChatBox 桥接、载荷、分身和 CG 就绪确认、表情到期、攻击动画控制器及模型和渲染接口 |

优先处理回复授权和离线结算。前者的入口缺少服务端对话凭据，后者可能误删通关分身或撤回仍在推进的剧情。以下为审查建议，源码改动待裁定。

## 严重

1. **回复缺少服务端对话会话校验。** 回复只按当前实体和数据下标查找，并复检归属与阶段。关闭对话、离开交互距离或重载改了回复下标后，旧回复仍可能触发停表情和 ChatBox 桥接，路线命令另行读取的最近对话目标也可能与该回复不一致。建议用短时、一次性的会话绑定玩家、实体 UUID 和实际展示的选项，受理时重验配置、距离及阶段，并用本次目标更新路线上下文。 [打开对话](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueHandler.java#L84) · [受理回复](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueReplyPayload.java#L67) · [桥接入口](../../src/main/java/com/zonlong/beloong/compat/chatbox/ChatBoxBridge.java#L96) · [路线目标](../../src/main/java/com/zonlong/beloong/command/RouteCommand.java#L86)
2. **离线时会永久删除应保留的通关分身。** 在线分支遵守 `keep_after_finish`，离线路径只查租约并删除实体。玩家回来后，通关分支清除待撤回记录，保留进度，但没有恢复分身的路径。建议持久化通关留存状态，离线删除前核验，并兼容没有该标记的旧存档。 [离线回收](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L320) · [在线通关](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L382) · [上线结算](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L659)
3. **离线旧分身的超时可以撤回新一轮剧情。** 在线巡检先为重复分身保留最新的一只。离线分支逐只检查，旧分身到期便以「玩家＋类型」登记待撤回，即使新的分身仍有效，上线也按该记录撤回整条链。建议让超时记录指向具体分身或剧情轮次，结算前确认它对应当前有效实例。 [离线扫描](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L309) · [在线消重](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L352) · [延迟撤回](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L668)

## 重要

4. **同一进程切换存档可能沿用上一世界的剧情进度。** 静态缓存只按玩家 UUID 和进度 ID 区分，负缓存年龄也会命中。如果首次判定前没有新进度事件清缓存，上一存档的已完成状态可能挡住新存档的序章。建议按当前服务器会话缓存，在登录、关服和重载时清理旧项，同时要求缓存年龄非负。 [缓存](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueStage.java#L81) · [进度事件失效](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L118) · [序章进度判断](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L188)
5. **剧情文件的未知字段可能中断整轮重载。** 一个文件出现未知顶层字段时直接退出 `apply`，本轮其余文件都没有发布，旧剧情表和重载代号也会沿用。`lease`、`dimension` 等合法组又在遍历时提前跳过，组内未知字段没有被校验。建议只跳过无效文件，在判断组名合法后仍递归校验组内字段。 [字段遍历](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryLoader.java#L105) · [提前返回](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryLoader.java#L148) · [发布剧情表](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryLoader.java#L254)
6. **进度授予入口绕过剧情开关和宿主维度。** 独立的进度事件可在系统关闭时生成或续约分身，也可在玩家当前维度创建一只分身，而后续巡检只扫描剧情宿主。建议保留通用进度缓存失效，在执行剧情副作用前校验启用状态，并统一按宿主维度处理分身。 [授予进度事件](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L107) · [巡检范围](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L278)
7. **缺少公共锚点时能开场，超时后却没有重开入口。** 首次开场可以在玩家身前兜底生成私有分身，超时后该分身被删，玩家只能通过公共锚点重开。其他被加载的 NPC 剧情也会进入等待状态，而当前右键重开只接收末。建议在开始前确保存在可用重开入口，并让允许进入等待状态的剧情类型与重开入口一致。 [首轮兜底](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L758) · [重开资格](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L85)
8. **缺少 CG 的声明会被加载，但序章无法继续。** 加载器允许省略 CG 或保留未注册的 CG 名称，序章准备却要求成功解析演出，否则在创建分身及授予起点进度前退出。建议对支持无演出的剧情明确走跳过演出的结算路径，或在加载时拒绝无法执行的声明。 [加载规则](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryLoader.java#L222) · [序章准备](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L217)
9. **表情时长上报未核验玩家是否有权影响目标。** 服务端校验播放名和序号后接受任意正时长，随后覆盖该次播放的到期时间。建议保留客户端提供素材时长的机制，校验分身主人或已获授权的观察者，对每轮确定可采信的上报并设置合理上限。 [载荷入口](../../src/main/java/com/zonlong/beloong/emote/NpcEmoteDurationPayload.java#L101) · [覆盖到期计划](../../src/main/java/com/zonlong/beloong/emote/NpcEmoteExpiryHandler.java#L88)
10. **飞行路线可能把寻路失败当成抵达。** 移动层到位和无进展放弃都会清空 `moveTarget`。路线只凭目标已清空和水平距离合格就可跳过高度检查，因而可能在离终点高度很远时播放终点动作。建议为飞行路线使用对应的高度或三维到位门，并让移动层区分抵达和放弃。 [路线抵达](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L146) · [移动放弃](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1663)
11. **走不到的路线会频繁请求寻路。** 导航已结束时跳过续路冷却。路线目标遇到无进展放弃后又立即补发同一路点，可反复进入这条路径。建议失败重试使用实际生效的最小间隔或退避，保留地形恢复后自动续走的能力。 [移动层冷却](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1651) · [路线补发](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L195)
12. **从 `fly` 切回 `idle` 会丢失进行中的单点移动。** 代码约定切换基础状态时保留移动指令，退出飞行却调用了会清空 `moveTarget` 的方法。建议分开清理旧导航和输入、取消移动目标两种操作，切换后用新导航继续执行目标。 [状态约定](../../src/main/java/com/zonlong/beloong/entity/NpcState.java#L42) · [退出飞行](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1116) · [清目标](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1579)
13. **旧路线结束时会擦掉紧接着下达的移动。** 路线运行中执行 `stop` 后，路线字段先清空，旧 Goal 在下一次仲裁才停止。如果此间下达单点移动，旧 Goal 的 `stop()` 会一并停掉新命令。建议让 Goal 的收尾只取消它自己提交的移动，或在替换任务时同步交接。 [停止命令](../../src/main/java/com/zonlong/beloong/command/NpcCommand.java#L202) · [路线继续条件](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L129) · [路线停止](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L203)

## 可选

14. **调试可见权不会随 OP 权限撤销而收回。** 权限只在指令入口核验，登录仍按玩家存档恢复开关，之后可继续看到他人的私有分身。若希望撤权立即生效，建议在使用调试视角时复检权限，并在撤权时刷新追踪。 [OP 门槛](../../src/main/java/com/zonlong/beloong/command/NpcCommand.java#L53) · [登录和启用判定](../../src/main/java/com/zonlong/beloong/entity/NpcDebugView.java#L38)
15. **同一演员的并发 CG 会重设同一份表情。** CG 允许多个观看者使用同一演员，但后开始的 CG 会重设全局表情，先开始的观众可能看到动画被重启。建议同一演员一次只承接一个独立演出，或者让多个观众共享播放时间轴。 [演员会话](../../src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java#L76) · [设置表情](../../src/main/java/com/zonlong/beloong/cg/CgAnimation.java#L181)
16. **路线半径缺少输入范围校验。** `arrival_radius` 用裸 `DOUBLE`，负值会在运行时折成默认下限，过大的值可能跳过中间路点。建议加载时拒绝非有限或无效半径，并报出具体字段。 [路线编解码](../../src/main/java/com/zonlong/beloong/route/NpcRoute.java#L51) · [运行时半径](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L150)
17. **回复选项多时可能堆出屏幕。** 固定高度按钮向上逐项叠放，代码没有在可见边界截断，也没有滚动或分页。建议以可用高度布置选项，并提供滚动或分页。 [选项布局](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L257)
18. **极端有限租约可能因整型溢出变成无期限。** 租约加载只设下限，有限时长与世界时间相加可能溢出为负，实体将其视为未到期。建议在加载期限制有限租约上界，计算到期时间时检查溢出。 [租约校验](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryLoader.java#L183) · [到期计算](../../src/main/java/com/zonlong/beloong/npcstory/NpcStory.java#L195) · [到期判定](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1428)

## 已知取舍

- 离开剧情维度或普通退出本身不会撤回剧情。只检查已加载分身，单凭索引缺席不会重建或清除分身。
- CG 前允许自由操作。CG 期间暂停演员的自动玩家注视，保留动画和其他行为产生的转向。普通乘坐由原版关系决定。
- 地面移动按水平距离判断到位。第 10 项涉及把该容错套到飞行失败路径。

## 未能验证

- 本轮为源码静态审查，未启动游戏或构建。跨端消息次序、实际动画观感、冷区块或有其他 FDLib 演出时的联机表现，以及离线结算遇到崩溃时的落盘窗口，仍需运行环境取证。
- 资源和外部脚本不在审查范围内。未检查任何动画、模型、方块或进度数据、剧情文本、外部工具和第三方模组实现。有关 ChatBox 的发现以调用桥接入口为证据，实际触发内容取决于配置，本轮不作结论。
