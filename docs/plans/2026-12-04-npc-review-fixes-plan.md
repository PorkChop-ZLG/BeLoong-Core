# NPC 系统审查修复计划（2026-12-04）

> 依据：`docs/reviews/2026-12-04-npc-final-code-review.md`（基线 `006eab8`，静态审查、未启动游戏）
> 状态：**待用户批准**；本文只做核实与排期，不含代码改动。
> 核实方式：逐条回到源码读实现，不采信报告的转述。结论见下表与各条。

## 一、核实总表

| # | 报告结论 | 独立核实 | 依据 | 批次 |
|---|---|---|---|---|
| 1 | 回复包无会话校验 | 成立 | `dialogue/NpcDialogueReplyPayload.java:67-123`、`dialogue/LastDialogueNpc.java:64`、`entity/NpcEntity.java:1327` | B |
| 2 | 离线到期删掉通关分身 | 成立 | `npcstory/NpcStoryHandler.java:320-326`、`:382-388`、`:651-675` | A |
| 3 | 离线旧分身超时撤掉新剧情 | 成立（需重复分身） | `NpcStoryHandler.java:309-330`、`:352-368`、`:664-669` | A |
| 4 | 阶段缓存跨存档命中 | 成立 | `dialogue/NpcDialogueStage.java:76-94` | D |
| 5 | 未知字段中断整轮重载；组内不校验 | 成立 | `npcstory/NpcStoryLoader.java:105-120`、`:150-167`、`:261-264` | B |
| 6 | 进度事件绕过开关与宿主维度 | 成立 | `NpcStoryHandler.java:106-138`、`:270-290` | B |
| 7 | 无锚点可开场、超时无重开入口 | 成立 | `NpcStoryHandler.java:768-780`、`NpcPrologueHandler.java:81-100` | D |
| 8 | 缺 CG 仍能加载、序章无法继续 | 成立 | `NpcStoryLoader.java:222-229`、`NpcPrologueHandler.java:212-224` | B |
| 9 | 表情时长未核验发送者 | 成立 | `emote/NpcEmoteDurationPayload.java:101-123` | B |
| 10 | 飞行路线把"放弃"当"抵达" | 成立 | `entity/ai/NpcRouteGoal.java:146-169`、`NpcEntity.java:1659-1670` | C |
| 11 | 走不到就每 tick 重寻路 | 成立 | `NpcEntity.java:1651-1673`、`NpcRouteGoal.java:193-198` | C |
| 12 | fly→idle 丢单点移动 | 成立 | `NpcEntity.java:1116-1130`、`:1240-1245`、`:1579-1583`、`NpcState.java:42-43` | C |
| 13 | 旧路线收尾擦掉新移动 | 机制成立，时序需实测 | `command/NpcCommand.java:202-206`、`NpcRouteGoal.java:201-207` | C |
| 14 | 调试视角不随撤权收回 | 成立 | `entity/NpcDebugView.java:38-40`、`:54-60`、`NpcCommand.java:53` | D |
| 15 | 同一演员并发 CG 重设表情 | 成立（需并发） | `cg/CgCompletionHandler.java:59-83`、`cg/CgAnimation.java:181-186` | D |
| 16 | arrival_radius 无校验 | 成立 | `route/NpcRoute.java:58-64`、`NpcRouteGoal.java:150` | D |
| 17 | 选项多时溢出屏幕 | 成立 | `client/NpcDialogueScreen.java:257-277` | D |
| 18 | 租约溢出永不到期 | 理论成立 | `NpcStoryLoader.java:183-190`、`NpcStory.java:195-197`、`NpcEntity.java:1428-1430` | A |

**18 条全部成立**，无一条需要推翻；其中 13 条为"时序/并发"性质，静态只能证机制、不能证必现。

### 与报告表述有出入、需按源码修正的三处

1. **第 10 条**：报告说"移动层完全没有区分已抵达/已放弃"——不准确。`NpcEntity.tickMoveCommand` 自己有三维到位判定（`:1638-1649`，飞行用 `FLY_ARRIVE_DISTANCE=1.5`）。问题在**没有把"放弃"这个结果传给 `NpcRouteGoal`**：给出失败时只把 `moveTarget` 置 null（`:1667`），goal 把 null 一律当"已到位"（`:153`）。修法要落在这个信号缺失上，而不是重写移动层判定。
2. **第 2 条**：报告说"上线重试期间直接套 `keep_after_finish` 分支"——实际 `settleOfflineExpiry` 在通关时 `settlePending(false)+clearWaiting+continue`，**不重建任何分身**（`:664-669`）。结论（通关分身被永久删掉）成立，但"重试"不成立。
3. **第 11 条**：量化应补全——`MOVE_MAX_NO_PROGRESS=5`、`MOVE_REPATH_INTERVAL=20`（`:497-505`）。失败后约 **每 tick 一次**路径搜索；`setMoveTarget` 每次重置计数（`:1240-1245`），所以循环不会自停，靠路线 goal 每 tick 补发维持（`:195-198`）。

## 二、修复批次

按"数据安全 → 服务端权威 → 移动状态机 → 低风险体验"排序。每批独立可验收、可回滚。

### 批次 A：存档与进度安全（3 条，最高优先）

1. **第 2 条：离线分支区分通关。**
   离线循环（`NpcStoryHandler.java:320-326`）在 `hasExpired` 之前加入与在线分支（`:382-388`）相同的通关判定：通关且 `keep_after_finish` ⇒ 保留（不 mark、不 discard）；通关且不保留 ⇒ mark+discard；未通关 ⇒ 维持现行为。
   验收：`keep_after_finish=true` 的剧情，通关后让玩家离线超过 `lease.ticks`，再登录 ⇒ 分身仍在、进度不被撤。
2. **第 3 条：离线去重。**
   按类型分组，只对 `bornAt` 最新（并列取最近）的一只判到期；其余旧分身直接 discard、**不 mark**（mark 是"进度待结算"的凭据，旧分身无权写它）。与在线去重（`:352-368`）共用同一个选择函数，避免两套规则漂移。
   验收：构造两只分身（先后 born），让旧的先到期、离线超过租约 ⇒ 新分身被保留，进度不回退。
3. **第 18 条：租约上限。**
   `NpcStoryLoader` 的 `lease.ticks` 加上限（建议 `Integer.MAX_VALUE`），`NpcStory.expiryAt` 用饱和加法；`NpcEntity.hasExpired` 已有 `expireAt > 0` 兜底，保持不变。
   验收：构造 `ticks = 9223372036854775807` 的测试数据，分身不因溢出而"永不到期"，加载日志有 WARN。

### 批次 B：服务端权威与数据加载（5 条）

4. **第 1 条：对话会话。**
   新增服务端内存会话：`{entityUuid, openId, 打开时的可见回复内容键列表, openedTick}`，在 `NpcDialogueHandler.java:101` 受理成功后登记；`NpcDialogueReplyPayload.handleServer` 要求 **entity 与会话一致 + openId 一致 + 下标落在会话快照内 + 当前位置能看见该 NPC（≤8 格，沿用交互口径）+ TTL（建议 1200 tick）**，通过后用**会话里的实体**执行 `stopEmote/open`。
   ChatBox 点击 `/beloong route` 时优先用会话实体，`LastDialogueNpc` 降为兜底。`/reload` 后按下标选到的回复必须与打开时快照同键，否则拒绝。
   *分叉*：openId 需要改 C2S/S2C 两条 payload（客户端一行透传），TTL-only 方案不动协议但挡不住"关闭后旧包"。**建议 openId**，见 §四 D1。
   验收：正常右键→选项全链路不变；关界面 30 秒后再发旧包（调试命令硬发）被拒并记 DEBUG；`/reload` 改回复后旧下标被拒。
5. **第 5 条：加载器容错。**
   `apply` 改为**逐文件隔离**：未知字段 → WARN + `continue`（跳过该文件），其余文件照常发布并 `reloadStamp++`；同时修复 `unknownKeys` 的死递归——已知组（`lease`/`dimension` 等）要进入子对象校验，未知组直接报错。
   验收：放一个带未知字段的剧情文件 + 一个合法文件 ⇒ 只跳过前者，后者生效，日志点名文件与字段路径。
6. **第 6 条：进度事件收口。**
   `onAdvancementEarned` 开头加 `Config.NpcStory.enabled` 判断；`story.requiredDimension()` 存在且不等于玩家维度 ⇒ 不生成、不续约（等玩家进入宿主维度后由对账兜底生成）。
   验收：关闭剧情配置后给进度 ⇒ 无分身；在错误维度获得进度 ⇒ 不生成；进入宿主维度后 100 tick 内出现。
7. **第 8 条：缺 CG 的剧情。**
   加载期把"`cg` 名解析不到"从 ERROR-放行改为**拒绝该文件**（fail-closed，剧情必须带 CG）；序章侧保留一次可定位的 ERROR（类型 + cg 名 + 数据包路径），不再静默进失败态。
   验收：把测试剧情的 cg 改成不存在 ⇒ 该剧情不加载、日志有类型与路径；其余剧情不受影响。
8. **第 9 条：表情时长授权。**
   只接受"该分身主人"或"当前能看见该分身的玩家"（`visibleTo`），并 clamp 到 `[1, 12000]`、deadline 饱和加法；被拒记 DEBUG（含玩家与实体）。
   验收：非主人对着别人的分身发时长包 ⇒ 被拒；合法客户端 CG 到期清表情不变。

### 批次 C：移动状态机（4 条）

9. **第 10+11 条：给"放弃"一个信号（两处一起改，否则互相抵消）。**
   给 `NpcEntity` 增加瞬态标志（如 `moveFailed`，`setMoveTarget` 清零）：有界失败（`:1663-1669`）与"飞行 Y 未达"不再只置 null。`NpcRouteGoal`：`stopped` 只有 **flag 未置位** 时才当"已到位"；flag 置位 ⇒ 本条路点判失败，不 advance、不播终点表情、记一次 ERROR（含路线名/下标/目标），并按路线策略终止（默认终止，避免一路错下去）。
   同时把 `tickMoveCommand` 的重寻路节流改为**失败后也生效**：`nav.isDone()` 且无进展时每次最多每 `MOVE_REPATH_INTERVAL`(20) 重试；配合 goal 不再补发，失败从"每 tick 20 次/秒"降到"20 tick 一次、5 次后终止"。
   验收：飞行路线终点写在空中够不到的位置 ⇒ 播完进路线后停在原地、日志 ERROR 一次、终点表情不播；数据正确时可正常抵达。
10. **第 12 条：切换模式保留移动指令。**
    `disableFlight`（`:1116-1130`）不再调 `clearMotionCommands()`，只 `navigation.stop()`；清移动目标只保留在 `stopMoving()` 里。`NpcState` 注释（`:42-43`）与实现重新一致。
    验收：飞行中 `/beloong npc move <坐标>` → `/beloong npc state idle` ⇒ 落地后继续走向目标，不会站住。
11. **第 13 条：路线收尾不擦新指令。**
    `NpcRouteGoal.stop()`（`:201-207`）只在"当前 `moveTarget` 仍是路线当前路点"时才停；否则什么都不做。`NpcCommand.stop` 的语义不变。
    验收：`route` 运行中先 `move` 到新点，再 `stop` ⇒ 停在原路线、朝新点继续走；`stop` 单独使用仍全停。

### 批次 D：低风险体验（6 条）

12. **第 4 条：缓存可跨存档失效。**
    缓存键加入服务端会话身份（服务器实例/存档标识），`stateOf` 把 `age < 0` 视为 miss；退出世界时清空（`ServerStoppedEvent` 或 `LevelEvent.Unload`）。
    验收：单机同一 JVM 切存档，带着旧缓存进入新存档 ⇒ 不命中旧进度。
13. **第 7 条：无锚点的重开入口。**（**需先定方案，见 §四 D2**）
    推荐：把 `waiting` 当"待自动重开"——玩家登录/在宿主维度时，若 `waiting && !started && !finished`，直接走开场（复用兜底生成位置），不再要求右键锚点；锚点右键路径保留。备选：加 `/beloong npc story restart <类型>` 显式命令。
    验收：超时删分身 + mark waiting 后，玩家重新上线（无需锚点）⇒ 开场自动跑一次。
14. **第 14 条：调试视角随权限收回。**
    登录恢复（`:54-60`）前检查 `player.hasPermissions(2)`；不满足则清除标记。运行中撤权不做每 tick 检查（贵），在 `isOn` 的调用点保持纯查缓存，文档写明"撤销后需重登"。
    验收：OP 开调试视角 → 撤 OP → 重登 ⇒ 不再看见全部分身。
15. **第 15 条：并发 CG 表情引用计数。**
    `CgCompletionHandler` 按演员计数：0→1 时 `setEmote`，1→0 时 `stopEmote`；同一演员的第二个 playback 不再重设。
    验收：两个玩家同时看同一演员的同一 CG ⇒ 表情不重启；全部结束才清。
16. **第 16 条：arrival_radius 边界。**
    codec 加范围（如 `0.5..32`，API 不可用则在 `NpcRoute` 解析时手工校验并 WARN 回退 2.0）；`NpcRouteGoal` 的 `Math.max` 保留作为下限。
    验收：负值/超大值数据被拒或回退，日志可见。
17. **第 17 条：选项溢出。**
    `showOptions` 计算可用高度；放不下时先压缩间距、再滚动（鼠标滚轮/上下键），并画一条淡出提示；不截断选项。
    验收：20 条回复的测试数据可完整选择，界面不越界。

## 三、验证与回归

- 本项目无测试套件，守卫脚本已删除 ⇒ 每批验收 = `compileJava`（快）→ `build --rerun-tasks --no-build-cache` → **动过实体/线路/网络就真跑 `runClient`** + 上表的手工场景；警告基线 0，任何新增警告先查清。
- 批次 A、B 涉及存档写入 ⇒ 验收前备份测试存档；批次 A 的"离线超过租约"用改 `run/config` 或临时把 `lease.ticks` 调到 240 加速。
- 批次 C 动 `tickMoveCommand`/goal 仲裁 ⇒ 额外回归：单点 `move`、`route`、`attack`、`sit`、飞行进出、`stop` 六条既有路径。
- 批次 B 第 1 条动协议 ⇒ 旧客户端兼容按"服务端拒绝无 openId 的回复"处理，需在变更说明里写明。

## 四、待裁定（阻塞开工，按优先级）

- **D1（批次 B，第 1 条）**：会话用 openId（改两条 payload，挡得住关闭后旧包）还是 TTL-only（零协议改动，挡不住）？**推荐 openId。**
- **D2（批次 D，第 7 条）**：无锚点剧情怎么重开——自动重开（推荐）/ 新增命令 / 维持现状？
- **D3（批次 B，第 8 条）**：缺 CG 的剧情在加载期拒绝（推荐）还是放行并让序章跳过 CG 直接授 root？
- **D4（批次 B，第 9 条）**：表情时长授权口径 = 主人 + 可见者（推荐）还是仅主人？
- **D5**：报告 §已知取舍 3 条（跨维度离开不撤进度 / CG 自由控制与暂停冲突 / 地面路线保持水平抵达）是否全部维持？**建议全部维持，不在本次修。**

## 五、未能验证

- 第 13 条依赖"命令执行 vs goal 仲裁"的同一 tick 时序，静态只能证机制；需 `runClient` 复现后再定修法是否足够。
- 第 15 条需要两个观众同时触发同一演员 CG，未在实机复现。
- 第 18 条溢出路径是算术推导，未构造真实存档验证。
- 所有 18 条均未在运行中的游戏内复现；本报告未执行 `build`，未作为"能用"的证据。

## 六、实施状态（2026-12-04 20:10）

四批 A/B/C/D 已全部实施（第 7 条按 D2 裁定维持现状，未改）。与计划的三处偏差：

1. **对话会话用内容签名，不只保留下标**：`NpcDialogueSession` 记录 `replyIndex -> text|chatbox|group|index|start|end|stopEmote`，回复时逐字比对；`/reload` 换了文本即作废，不只是下标漂移。
2. **离线保留加了双保险**：离线分支在 `!keptAfterFinish()` 之外再判 `!story.keepAfterFinish()`，防止旧存档里没有 `BeloongKeptAfterFinish` 标记的分身被误删。
3. **`arrival_radius` 用 codec `validate` + 构造器 clamp**：越界数据在解析期报错（不再是"静默回退 2.0"）。

另注：`NpcDialogueScreen` 的滚动重排通过 `clearWidgets()` + 重跑 `showOptions()` 实现 —— `Screen.clearWidgets()` 是 `protected`、`mouseScrolled` 来自 `ContainerEventHandler` default 方法（javap 已确认）。

验证证据：

- `.\gradlew.bat build --rerun-tasks --no-build-cache --offline -q` → EXIT=0，产物 `build\libs\beloong-1.0.0.jar`（5,597,328 字节，2026-12-04 20:06:20），无警告。
- `.\gradlew.bat runClient --offline --no-configuration-cache` → 客户端启动至主菜单：`BeLoong Launch!`、`OpenAL initialized`、FDLib shader 初始化完成；**无 BeLoong/NPC 相关 ERROR**。未进世界（数据重载未触发）。

## 七、人工验收清单（单人优先）

1. **对话会话**：与任一 NPC 打开对话，按 Esc 或走开 20 格后点选项 ⇒ 无响应（不再执行）；打开后停留超过 60 秒再点 ⇒ 无响应。重新右键打开后正常。
2. **路线失败不演"抵达"**：给 NPC 设一条 `fly` 多点路线，让某点落在不可达的高空；到达水平位置但高度差大时 ⇒ NPC 不播终点表情，日志出现 `[BeLoong] npc: route … failed`，路线被清空而不是每 tick 刷屏。
3. **fly→ground 保留移动**：NPC 飞行中下 `move`，随后立刻切回地面状态 ⇒ 它继续走向目标，不原地站着。
4. **选项滚动**：临时对话塞 20 条回复 ⇒ 滚轮可翻到最后一条并选中，界面不出屏。
5. **坏数据被拒**：在数据包里把一个剧情的 `cg` 改成不存在的名字（或 `lease.ticks` 写成 3000000000）⇒ 重载日志报该文件被跳过，其余剧情正常加载。
6. **（唯一需要服务端的一项）离线通关保留**：把测试剧情 `lease.ticks` 调到 240、`keep_after_finish` 保持 true，在独立服务端上完成结局后**直接退出游戏**，等 5 分钟后再登录 ⇒ 分身仍在、可继续交互（旧逻辑会把它连同记录删掉）。

验收时只需看"行为是否与预期一致"+ 日志关键字；不需要跑自动化测试。
