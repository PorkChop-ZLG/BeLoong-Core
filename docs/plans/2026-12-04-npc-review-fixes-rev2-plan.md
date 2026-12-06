# NPC 二次修复实施计划 · 修订 rev 2

> 第 8 项路线失败以文末修订 rev 3 为准。

已批准并实施，已通过作者实机验收（2026-12-05）。以 `0c8fb5beb45515ea32fcd69bedf5b6c665e69010` 为基准。编号沿用复核报告，第 13、14 项不进入实施。 [复核报告](../reviews/2026-12-04-npc-review-fixes-follow-up.md) · [配套设计](2026-12-04-npc-review-fixes-rev2-design.md)

建议按 A → B → C → D 实施。高速回头的对照取证安排在 C 批改动前，避免把新旧表现混在一起。每批先记录原有失败条件，再检查修复后和正常路径的结果。

## A · 对话会话与协议（第 1、5 项）

1. **第 1 项。** 把选项快照改成按下标存不可变的 `Reply` 值。服务端处理完距离、身份、配置、阶段及桥接可用性校验后，再按当前 `openId` 消费会话并执行一次副作用。显式区分回复与取消，Esc 和离开走取消分支，退出登录沿用现有清理。回复成功后才更新 `LastDialogueNpc`。
2. **第 5 项。** 对话上行、下行统一更新协商版本和编码。上行在原回复载荷中加入取消分支，避免另外维护一套会话协议。只改对话载荷的注册版本。

**涉及文件** [NpcDialogueSession.java](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueSession.java) · [NpcDialogueHandler.java](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueHandler.java) · [NpcDialogueOpenPayload.java](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueOpenPayload.java) · [NpcDialogueReplyPayload.java](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueReplyPayload.java) · [NpcDialogueScreen.java](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java) · [BeLoongCore.java](../../src/main/java/com/zonlong/beloong/BeLoongCore.java)

**验收 A1–A3**。正常选项只执行一次，再开一轮照常。旧窗口取消、切换对话、走出距离、关闭配置或重载更换该项后，服务端不受理旧操作。新旧版本双端混用时在连接协商阶段报版本不兼容，同版本双端正常打开和回复。

## B · 剧情状态与存档（第 2、3、4、10 项）

1. **第 2、3 项。** 在现有世界级 `SavedData` 中扩展记录。用当前轮次和 NPC UUID 校验超时与撤回，旧分身只回收实体，不影响当前玩家进度。将「已确认通关／已确认未通关／旧数据未知」定义成明确状态。兼容旧 `pending`、`waiting` 与实体标记，存量 `false` 不能自动视作新格式已确认未通关。切换时先写入所属轮次的待结算记录再丢弃实体，结算按轮次幂等。区块和 `SavedData` 分开落盘，遇到不一致记录先保全进度并记录诊断。
2. **第 4 项。** 把通用进度失效提到剧情开关之前。核对本机 `PlayerAdvancements` 的 `AdvancementProgressEvent`，覆盖有无显示的进度；只对已完成的授予触发剧情副作用，同一进度的重复事件不重复生成或续约。将维度守卫放在副作用前，为在错误维度获得起点的那次事件保存待创建记录，在登录或进入宿主时重验并尝试创建。处理正常序章预先准备的分身后再授起点进度的时序，避免与补偿重复创建。已有有效演员即使区块未加载也不重建。
3. **第 10 项。** 使用明确的「是否需要序章」判断，在加载时分别处理缺失 `cg` 与未注册名称，错误只拒绝单文件。保留可定位的运行时准备失败日志。沿用超时后原地等待，右键锚点才重开的流程。

**涉及文件** [PendingStoryRevoke.java](../../src/main/java/com/zonlong/beloong/npcstory/PendingStoryRevoke.java) · [NpcStoryHandler.java](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java) · [NpcEntity.java](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java) · [NpcPrologueHandler.java](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java) · [NpcStoryLoader.java](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryLoader.java)

**验收 B1–B5**。分别验证通关与未通关玩家离线超过租约，只有未通关的当前轮次进入撤回。旧分身先到期、新分身区块未加载时，重登及重启均保留新剧情。旧记录无法确认时有日志且不撤回，原有等待重开记录仍能右键进入。宿主外获取起点后进入宿主只创建一次，关总开关时无剧情副作用。省略或写错序章 CG 的文件有明确报错，合法文件继续加载。使用备份存档做旧格式、重启及离线场景。

## C · 路线与高速寻路（第 6～9 项及新增问题）

1. **先定位回头的层级。** 用同一 NPC 对照正常地面、地面迅捷、正常高速飞行。分别测长距离单点 `move` 和含直段、拐角、不同高度的路线。必要时实施阶段用临时诊断记录回头时的坐标、相邻 tick 实际位移、原版路径节点下标、当前路线下标及目标、续路原因。若路径没换且节点下标未推进，优先验证越过节点；若回头正逢新路径生成，则先复查续路选点；只有最终停靠才发生时，验证终点减速。记录完回收临时诊断。
2. **第 6、7 项。** 在 `NpcEntity` 引入瞬态移动标识和与之绑定的结果（到达、取消、失败）。`NpcRouteGoal` 持有自己下发的标识，用它交接、停止和推进；重载换点先结束旧移动，短路径结束与整段到达分别判断。传送清旧移动后保留路线，飞行按三维到位，终点表情只在当前路点确实到达且移动已结束时触发。
3. **第 8、9 项。** 把 20 tick 冷却用于无路径和失败续路。路线保留当前路点低频重试，单点移动连续无进展仍会放弃。切换飞行和地面时重置度量、旧导航与输入，保留移动意图。高空切回地面时等导航可用再开始计失败；起飞、落地、坐下载具的路径一并回归。
4. **新增问题。** 若取证支持内部节点漏判，分别在 NPC 专用地面、飞行导航中覆写 `followThePath`，共用一个越点判定，先执行原版，原版未推进时才补当前节点。暂定新增 `entity/ai/NpcGroundPathNavigation.java`、`entity/ai/NpcFlyingPathNavigation.java` 和共用的 `entity/ai/NpcPathNodePassage.java`。只在 `NpcEntity` 接入，无需 Mixin。若证据指向续路或最终停靠，则在移动层修对应分支。对实际轨迹已穿过目标而采样没命中的场景，可在移动层使用相同的线段判定，并按原有地面／飞行尺度；只有需要停靠减速时才另加局部速度控制。

**涉及文件** [NpcEntity.java](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java) · [NpcRouteGoal.java](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java) · [NpcCommand.java](../../src/main/java/com/zonlong/beloong/command/NpcCommand.java)

**验收 C1–C6**。`stop` 后立刻 `move` 能执行新目标，重载删除路线后旧目标立即挂起。飞行时传送到当前路点正上方不触发终点表情。堵路时失败续路最多每 20 tick 一次，移除障碍后继续，`stop` 后不补发。高处切 `idle` 落地后继续单点移动。两种高速场景在相同路线下不再反复回追已经跨过的节点。窄门、直角、台阶和飞行高度差不提前跳节点，终点表情只播放一次，普通走路、攻击和乘坐照常。

## D · CG 演员与表情到期（第 11、12 项）

1. **第 12 项。** 在 `CgAnimation.play` 注册播放会话之前判断演员是否被另一场演出占用，忙碌走专用返回路径，跳过普通播放失败的补授逻辑。复用 `CgCompletionHandler` 的演员索引和统一生命周期，验证发包失败、取消、正常结束、断线和超时均释放占用。
2. **第 11 项。** 用锁定版 NeoForge 的 `ServerChunkCache.chunkMap.getPlayersWatching(Entity)` 检查真正的实体追踪关系。按配套设计限制上报者，保存同一 `revision` 的首次有效到期计划，取消或重播时才重置。保留表情名、版本和时长上限检查，以及 CG 持有规则。

**涉及文件** [CgAnimation.java](../../src/main/java/com/zonlong/beloong/cg/CgAnimation.java) · [CgCompletionHandler.java](../../src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java) · [NpcEmoteDurationPayload.java](../../src/main/java/com/zonlong/beloong/emote/NpcEmoteDurationPayload.java) · [NpcEmoteExpiryHandler.java](../../src/main/java/com/zonlong/beloong/emote/NpcEmoteExpiryHandler.java)

**验收 D1–D3**。两位玩家请求同一演员时，首场动画完整，后来的观众没有镜头和奖励；两只演员可以并行。首场结束或断线后可正常再次播放。未追踪、无权或重复的时长上报不改已有到期时间，合法公共／私有／CG 表情仍能正常清理，迟到的旧播放上报对新播放无影响。

## 构建和交付验证

- 后续实施每批用 `.\gradlew.bat compileJava --rerun-tasks --no-build-cache` 做新鲜编译，汇总后用 `.\gradlew.bat build --rerun-tasks --no-build-cache` 验证产物。本项目现无自动化测试套件，按上面场景给出可复测的行为判据。
- 构建后由用户负责游戏内验收，助手不做电脑操作或自动启动客户端。测试不需要为运行任务增加自动进档参数。多人、离线与旧存档场景使用独立的测试存档。

## 实施记录与实机验收

- 对话收到有效或无效的提交后都会注销相符的会话。有效回复仍在执行副作用前消费。旧取消只影响旧编号。
- 路线续路等待原版当前路径结束。走完一段且确实缩短剩余距离时可以直接续路，失败或丢路才走 20 tick 冷却。停止时取消延迟寻路和排队的转向输入。飞行到位后消除残余推进，地面到位时保留竖直速度。
- 高速处理覆盖了原版节点，以及单点 `move` 在一次实际移动中穿过既有到位半径的情况。临时 Java 探针使用原版 `Vec3`、`AABB` 通过 6 个几何用例。游戏中回头发生的具体时序与路线拐角表现待作者验证。
- 剧情存档的 Java 探针使用构建产物验证了旧待撤回读取、新轮次和待创建数据的 NBT 往返，以及轮次或演员不匹配时拒绝结算的判定。
- 无有效时长报告的 CG 在结束时清掉本场持有的表情。已有到期计划继续按动画时钟走完。
- 2026-12-05（北京时间）已通过 Java 21 新鲜构建，命令为 `.\gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache --warning-mode all`，退出码 `0`。日志有 1 条来自现有 `build.gradle` 发布仓库写法的 Gradle 弃用提示，无 Java 或 Mixin 编译警告。

| 场景 | 操作 | 预期 |
| --- | --- | --- |
| 高速飞行 | 在已加载区域选直线 50 格以上的落点，对自己的末先输入 `/beloong mynpc beloong:mo state fly`，再输入 `/beloong mynpc beloong:mo move <x> <y> <z>`。再测一条带直角和高低差的路线。 | 长直段保留飞行速度，已经越过的节点不反复掉头，狭窄转角和不同高度的路点不跳过。 |
| 地面迅捷 | 用 `state idle` 切回地面。给附近的末施加 `/effect give @e[type=beloong:mo,sort=nearest,limit=1] minecraft:speed 30 1 true`，对照没有迅捷时的相同 `move` 和路线。 | 已经越过的节点正常推进，终点停稳，结束表情只触发一次。 |
| 路线与移动切换 | 路线中堵住窄道再打开，或在路线中先 `stop` 再 `move`。另测高空 `fly` 切 `idle`，以及传送到飞行终点正上方。 | 开路后接着走，`stop` 后的新目标不被清理。切回地面后落地续走。传送到终点正上方不会播放终点表情。 |
| 剧情与联机 | 新存档验证首次开场。在测试服用短租约分别验证未通关和通关后退出。另在宿主外用 `/advancement grant @s only beloong:npc/root`，再进入龙宫；用两个观众请求同一演员的 CG。 | 首次开场与右键重开照常。离线超时只撤回已确认的当前未通关轮次，通关分身保留。跨维度补生成一次，共用演员的后开场被拒绝。 |

## 2026-12-05 修订（rev 3）｜第 8 项实机回归

已实施，已通过作者实机复验（2026-12-05）。本节取代上表「路线与移动切换」中的无限等待预期。

2026-12-05 00:35（北京时间）以 Java 21 重新执行 `.\gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache --warning-mode all`，退出码 `0`。只有现有 `build.gradle` 的一条 Gradle 弃用提示。临时 Java 探针使用修改前后的移动逻辑，验证了高空路点、堵路、失败节流、进展重置、正常地面高度容差及单点指令回归。

| 场景 | 操作 | 预期 |
| --- | --- | --- |
| 高空尽头 | 给处于 `idle` 的 NPC 指派一条终点离地明显超过 2 格、且无楼梯或平台可达的路线。为测试路线设置一个明显的终点表情。 | NPC 到达下方时不会把路点算作完成，连续 5 次无进展后停下，不播放表情。日志只出现一次包含路线名、路点序号和坐标的 `stopped route` 警告。 |
| 正常进展和再次指派 | 另测有坡道或楼梯可达的路线。让短暂障碍在达到失败上限前消失；另在路线已经终止后手动重新指派。 | 可达路线照常完成。重试中取得进展会重置计数；终止后可重新指派，旧请求不会自行恢复。 |

## 2026-12-05 收尾

- 作者确认第 8 项实测无问题；第 13、14 项按本计划不实施（缓存作用域保留 `identityHashCode`，选项只有滚轮、无提示）。
- 同批把 NPC 显示名「白龙娘」改为「白龙」：`zh_cn` 为「白龙」，`en_us` 仍为 `White Dragon`；实体 ID `beloong:white_dragon`、标签与数据包引用均未变。
