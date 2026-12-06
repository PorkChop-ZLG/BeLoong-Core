# NPC 系统修复复核

复核提交 `0c8fb5beb45515ea32fcd69bedf5b6c665e69010`，对照父提交 `006eab8` 和上一轮 18 项发现。三名审查员分别检查剧情、对话与演出、移动与指令，主审核实结论。审查对象为提交中变动的 Java 源码和直接调用链。

上一轮的三个严重问题均只修了一部分。本次还引入了跨维度授予起点后无法生成分身，以及路线挂起后仍沿旧目标前进的回归。

## 严重

1. **对话通过校验后仍可重复受理。** `openId`、距离和选项快照能挡住没有会话或选项已改变的回复。有效回复执行后未消耗会话，Esc 和「离开」也只关客户端界面，回复端没有复查对话开关。建议在副作用前一次性消耗通过校验的会话，重验开关，并让主动关闭按 `openId` 注销。 [会话查找](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueSession.java#L78) · [回复副作用](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueReplyPayload.java#L119) · [关闭界面](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L332)
2. **保留通关分身的修复也豁免了未通关分身。** `keep_after_finish=true` 会让已加载的分身跳过离线超时，即使它明确没有通关。建议区分已确认通关、已确认未通关和旧存档未知三种状态，仅对未知状态保守结算。 [离线回收条件](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L347) · [NBT 读取](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1571)
3. **不同时加载的重复分身仍可能导致误撤回。** 新去重能解决两只分身同时加载的情形。旧分身在已加载区块到期、新分身仍在未加载区块时，待撤回记录仍只按玩家和 NPC 类型保存，上线会撤回当前剧情。建议持久化剧情轮次和实际到期的分身标识，结算前核对轮次。 [已加载实体分组](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L314) · [待撤回记录](../../src/main/java/com/zonlong/beloong/npcstory/PendingStoryRevoke.java#L92) · [上线结算](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L693)
4. **跨维度获得起点进度后可能卡在「已开始、无分身」。** 新校验拦下生成，巡检只处理已加载分身，序章看到起点进度便跳过开场。建议只为被维度门槛延迟的明确创建请求登记补偿，并在宿主维度执行。同时把宿主校验放在续约之前，把通用对话缓存失效保留在剧情开关之外。 [进度事件](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L107) · [巡检范围](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L359) · [序章判断](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L188)

## 重要

5. **对话包改了格式，协商版本仍沿用旧值。** 两个方向都增加 `openId`，原有载荷 ID 和版本未变。客户端和服务端分别用新旧构建时，版本协商无法识别差异，可能直到首次开对话时才解码失败。建议同时提升两个载荷的版本，并说明双端一起更新。 [载荷注册](../../src/main/java/com/zonlong/beloong/BeLoongCore.java#L199) · [下行格式](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueOpenPayload.java#L85) · [上行格式](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueReplyPayload.java#L49)
6. **路线收尾保护了新 `move`，但可能留着已经失效的旧路线移动。** `/reload` 删除路线或改变路点后，`stop()` 用重载后的路点与旧目标比对，可能跳过停导航。全局 `moveFailed` 也没有绑定任务，旧路点的失败可能被新路线读取。建议用移动请求标识绑定路线、停止和失败结果。 [挂起判断](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L105) · [失败处理](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L148) · [停止清理](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L215)
7. **飞行路线仍可能把取消移动算作抵达。** `tp` 会清移动目标和失败标志，同时保留路线。飞行 NPC 在路点正上方或正下方时，下一轮可走 `stopped` 兜底并触发终点表情。建议飞行按三维距离或该路点的实际到位结果判定，保留地面既有的水平容错。 [传送处理](../../src/main/java/com/zonlong/beloong/command/NpcCommand.java#L342) · [清移动状态](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1619) · [抵达判断](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L162)
8. **寻路节流没有补上，且失败会彻底清路线。** 导航已结束时仍绕过 20 tick 冷却，短暂障碍也可能快速耗尽失败次数。清路线会让障碍消失后无法续走，与原先的持续重试设计有差异。建议对失败路径也执行冷却并低频重试；若要改成有限次终止，应单独确认该行为。 [续路条件](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1697) · [路线清理](../../src/main/java/com/zonlong/beloong/entity/ai/NpcRouteGoal.java#L148)
9. **高空从 `fly` 切 `idle` 后仍可能在着地前丢目标。** 切换保留了目标，但地面导航在干燥空中无法建路，失败计数会继续累加；前一移动模式的距离和无进展状态也沿用。建议切模式时重置计数和距离基准，等地面导航能够寻路再记失败。 [退出飞行](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1128) · [不可达判定](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1697)
10. **省略 `cg` 的序章仍会在运行时失败。** 加载器现在拒绝写错的 CG 名，但省略字段会通过 `Optional.filter` 检查，序章无法取得演出。建议对需要 CG 的序章同时拒绝缺失值和未注册值。 [加载校验](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryLoader.java#L231) · [序章准备](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L217)
11. **表情时长加了上限，仍可被后到的可见玩家报告覆盖。** `broadcastToPlayer` 走可见性规则，不检查实际追踪范围；到期表仍为后一次覆盖前一次。建议校验实际追踪，优先采用分身主人或当前演出的授权上报，并规定同一轮的重复上报如何处理。 [上报检查](../../src/main/java/com/zonlong/beloong/emote/NpcEmoteDurationPayload.java#L111) · [可见性委托](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1327) · [到期表](../../src/main/java/com/zonlong/beloong/emote/NpcEmoteExpiryHandler.java#L88)
12. **并发 CG 避免了重启动画，后开的演出仍可能中途失去表情。** 第二场照常播放运镜，但没有持有动作版本，首场结束后会清掉共享表情。建议在演出启动前明确处理演员占用，或让共享同一时间轴的观看者共同持有同一动作版本。 [后开场处理](../../src/main/java/com/zonlong/beloong/cg/CgAnimation.java#L181) · [表情释放](../../src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java#L195)

## 可选

13. **进度缓存隔离基本有效，旧存档缓存缺少生命周期清理。** 非负年龄挡住了时钟回退，`identityHashCode` 通常也能区分存档，但它不保证唯一；清理仍用当前世界时钟比较所有旧条目。建议按实际服务器实例持有缓存，并在服务器停止时清空。 [缓存键与清理](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueStage.java#L87) · [服务器身份](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueStage.java#L138)
14. **多选项滚轮主路径有效，隐藏选项缺少键盘入口。** 重排能限制常见窗口的显示数量，滚轮是访问隐藏回复的唯一翻动入口，界面也缺少滚动提示。建议补键盘翻动和溢出提示。 [滚动窗口](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L275) · [滚动事件](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L295)

## 已知取舍

- 上一轮第 5、16、18 项的主要修复成立。未知字段只拒绝所在文件，已知对象的子字段会校验，数据包路线半径有范围校验，有限租约也限制了可加载的上界。
- 上一轮第 7 项按提交所附计划保留原设计。超时重开仍须与公共锚点交互，缺锚点的存档仍没有重开入口。
- 上一轮第 14 项只在重新登录时收回已撤销的调试权限，与提交所附计划一致。同一会话里撤权仍要重登才生效。

## 未能验证

- 本轮为源码静态复核，未运行 Gradle、Minecraft 或电脑操作。基于本机锁定版本的源码核对了 NeoForge 的包版本协商和原版地面导航的启用条件。没有实测双端混版本、离线崩溃恢复、双人共用演员或数据包重载后的表现。提交附带的主菜单启动记录未覆盖这些场景。
