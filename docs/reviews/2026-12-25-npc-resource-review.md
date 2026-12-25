# 化龍核心 NPC 系统性能、内存与显存审查

**2026-12-25 · 核心 master@196b858 · 1.1.5 · 整合包 dev@6d94231b · 原始审查基线，修复结果见文末**

按作者要求，一名后台子代理独立审查，主会话逐项复查核心源码、NeoForge 开发源码、ChatBox 实例字节码、资源尺寸和既有运行日志。范围为当前发布基线。未运行游戏、未做性能采样、未修改实现。下文给出条件、量级与测法，不给出未经测量的帧率或显存峰值。

**结论**　严重 0 项，重要 2 项，可选 3 项。优先排查 NPC 入世失败后的静态引用和面对面 H 回顾的逐帧排版。现有日志支持大立绘释放逻辑确实被调用过。尚无证据确认常规退出必然泄漏世界，或显存随通关轮数持续增长。

| 观察对象 | 本次能确认的量级 | 判断边界 |
|---|---|---|
| 面对面回顾 | 每个渲染帧遍历全部历史，最终仅画可见行 | 限于打开 H 的对应界面 |
| 公共投影 | 同一锚点每刻约 V × W 次追踪者引用复制 | V 为当前投影会话数，W 为追踪人数。单人通常很小 |
| 教学与时间 | 当前序章 56 幕。未命中幕查询最多比较 56 次 | 变化才发包，CPU 构造成本与网络流量分开 |
| 末与白龙立绘 | 18 张 1024²，单层 RGBA8 合计 72 MiB | 所有原图像素量，无法代表实际同时驻留 |
| 实例日志 | 56 条释放调用记录，涉及 16 个不同立绘 ID | 仅本次会话，未测驱动端释放结果 |

## 严重

本次范围内未确认会稳定造成崩溃、无上限显存增长或每次退出都保留旧世界的问题。

## 重要

### 1. 入世失败可能在全局索引留下错误实体或旧世界引用

**位置**　[LoadedNpcIndex.java:54–62](../../src/main/java/com/zonlong/beloong/npcstory/LoadedNpcIndex.java#L54)、[75–106](../../src/main/java/com/zonlong/beloong/npcstory/LoadedNpcIndex.java#L75)、[115–124](../../src/main/java/com/zonlong/beloong/npcstory/LoadedNpcIndex.java#L115)。NeoForge 21.1.236 开发源 `net/minecraft/world/level/entity/PersistentEntitySectionManager.java:78–85`。

**证据与影响**　加入事件中立即向静态强引用表写入 UUID 和 NPC。开发源码显示，事件还可被后续监听取消，加入事件之后才校验 UUID。若候选被拒，原有同 UUID 实体可能已被覆盖。失败对象未必再有 leave 或 removed 标记。离开时只按 UUID 删除也可能误删后来的实例。现有遍历清理仅覆盖已标记移除的对象，未见该索引按世界卸载或停服清空。最坏可能通过实体的 level 引用留住旧世界，影响分身查找、清场和内存回收。

**建议修法**　保持加入事件中不查世界、不触发区块加载。只收集候选，在安全时点核实实际登记的实体身份，避免覆盖仍有效的实例。离开按 UUID 和同一对象删除。维度卸载按世界身份清除，停服清空候选和索引。保留客户端线程隔离与已移除过滤。核验同刻创建后马上查找演员的调用，避免延迟登记导致重复创建。

**验证**　隔离服分别做正常进出、取消入世、拒绝同 UUID、迟到 leave 和卸载。单机同一 JVM 多次退回标题再换档。比较实际实体、索引项及旧 ServerLevel 到 GC 根的引用路径。只有堆证据才能认定旧世界仍被保留。

### 2. 面对面对话打开 H 后每帧重排全部历史

**位置**　[NpcDialogueScreen.java:173](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L173)、[233–234](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L233)、[404](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L404)、[456–465](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L456)、[555–578](../../src/main/java/com/zonlong/beloong/client/NpcDialogueScreen.java#L555)。

**证据与影响**　每帧新建行表、对完整历史逐条换行，再选可见行绘制。换行逐字符拼接前缀、构造文本并测量宽度。单行可容纳 L 个字符时，最坏前缀处理量随 L² 增长。正文仅在追加前 size 大于 128 时删除一条，回复直接追加，切屏还会复制旧记录，因此 128 并非硬上限。长对话停留在回顾页时容易产生持续的短命对象分配。该路径属于核心 F 对话，和 ChatBox 剧情回顾分开。

**建议修法**　正文和玩家回复共用有界追加逻辑。历史内容、可用宽度、GUI 比例、语言或字体资源变动后重排一次。静止和滚动仅计算显示范围。缓存随会话结束释放，保留颜色、换行、自动推进与滚动锚点。

**验证**　用短对话、含多次连续回复的最后一课、超过 128 条的合成样本，分别比较关闭 H、静止 H、连续滚动和缩放。看重排次数、每秒分配量、GC 与 P95/P99 帧时间。稳定画面不应每帧重新换行。

## 可选

### 3. 多人观看同一公共演员时重复复制追踪者列表

**位置**　[CgCompletionHandler.java:40–44](../../src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java#L40)、[382–386](../../src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java#L382)、[469–501](../../src/main/java/com/zonlong/beloong/cg/CgCompletionHandler.java#L469)。开发源 `net/minecraft/server/level/ChunkMap.java:1242–1251`。

**证据与影响**　公共投影逐会话检查 `getPlayersWatching(anchor).contains(viewer)`。每次构造并复制追踪者列表，再查成员。若同一锚点 V=W=32，按 20 TPS 估算每秒复制 20,480 个引用，另有成员查找开销。该数字不对应网络包数。私有演员共眠不走这条公共投影路径。

**建议修法与验证**　仅在同一刻同一公共锚点有多个会话时共享一次追踪集合，下一刻丢弃。开始、结束或追踪关系改变时仍要及时核验。比较 1、8、32 人同锚点及不同锚点，测试退出追踪立即结束和正常回收。监测引用复制、服务端刻耗时和实际发包。

### 4. 进度缓存清扫阈值与容量上限不同

**位置**　[NpcDialogueStage.java:76–140](../../src/main/java/com/zonlong/beloong/dialogue/NpcDialogueStage.java#L76)、[NpcStoryHandler.java:120–126](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L120)。

**证据与影响**　缓存键拼接服务器标识、玩家 UUID 和进度。有效期 20 刻。达到 4096 项后，未命中时扫描全表清理到期项，仍可插入新项。切换到游戏刻更小的世界后，部分旧项的年龄为负，过期清理可能保留它们。玩家失效也需遍历键集合。缓存存字符串与状态值，本身没有直接持有世界对象。单人少量进度时影响预计较低。

**建议修法与验证**　按玩家分组，限制清扫频率和实际容量，登出与停服清理，处理负年龄。保留授予和撤回时立即失效。用高基数样本统计命中率、峰值项数、每刻清扫次数及切档残留，复查获得青年进度后立即可谈。

### 5. 通关后仍查找教学幕，时间同步每刻构造候选数据

**位置**　[StoryTutorial.java:54–60](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java#L54)、[167–170](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java#L167)、[NpcScripts.java:84–86](../../src/main/java/com/zonlong/beloong/npcstory/NpcScripts.java#L84)、[StoryTime.java:69–114](../../src/main/java/com/zonlong/beloong/npcstory/StoryTime.java#L69)、[121–176](../../src/main/java/com/zonlong/beloong/npcstory/StoryTime.java#L121)、[190–192](../../src/main/java/com/zonlong/beloong/npcstory/StoryTime.java#L190)。

**证据与影响**　教学在已存剧情玩家身上逐刻查找幕名，完成值 done 不命中当前 56 幕，单线每秒最多约 1120 次幕名比较。时间选择已有维度过滤和完成分支，仍逐人选取状态、构造候选包并比较，活跃幕还要拼来源字符串。相同状态不会实际发送。普通单人场景优先级较低。

**建议修法与验证**　教学先判断完成和维度，保留独立教学和必要清理。重载成功后建立按幕 ID 查找的索引，保留顺序表供推进。时间同步用稳定状态判断变化，个人时钟在客户端推进。对照无剧情、演出中、通关回主世界三种情况，分别采样 CPU、对象分配和实际包数，确认重登、预览、重载和退出恢复完整。

## 已知取舍

### 6. 立绘延迟释放与 UI 常驻范围

**位置**　[ScenePlayer.java:78–88](../../src/main/java/com/zonlong/beloong/client/ScenePlayer.java#L78)、[110–125](../../src/main/java/com/zonlong/beloong/client/ScenePlayer.java#L110)、[StorySceneScreen.java:60–87](../../src/main/java/com/zonlong/beloong/client/StorySceneScreen.java#L60)、[实例 ChatBox 1.1.6.4](D:/BeLoong/.minecraft/versions/BeLoong/mods/%5B对话框%5D%20chatbox-neoforge-1.21.1-1.1.6.4.jar) 内 `com/zhenshiz/chatbox/client/ChatBoxRender.java:51–58` 和 `mixin/client/SimpleTextureMixin.java:21`。

**现状与建议**　剧情与回顾持有时延后大图释放，退出后解除界面引用、清历史并让上游继续计时。实例字节码有 200 客户端刻的回收判断，并调用 TextureManager.release。任一边小于 512 的图片不进入这套大图登记，例如 1800×320 的框。保留当前归属，不额外整批释放共享 UI 或对每页强制卸载。仅在实测有持续增长时再追查资源所有者。

依据[立绘和主题目录](../../src/main/resources/assets/beloong/textures/chatbox/gal)与[实体纹理](../../src/main/resources/assets/beloong/textures/entity)读取 PNG 原始宽高。估算采用宽 × 高 × 4 ÷ 1,048,576，按单层 RGBA8 计。

| 资源 | 数量与尺寸 | 像素数据估算 |
|---|---|---:|
| 末立绘 | 14 张 1024×1024 | 56 MiB |
| 白龙立绘 | 4 张 1024×1024 | 16 MiB |
| 两套界面 | 每套 13 张，每套约 5.71 MiB | 11.42 MiB |
| 末和白龙实体贴图 | 2 张 512×512 | 2 MiB |

合计约 85.42 MiB，限表内原图各展开一次。没有计入 mipmap、GPU 对齐、驱动缓存、着色器、帧缓冲、其他 NPC、资源包覆盖或 CPU 解码副本。不能据此推算常驻量、峰值或每个分身的增量。

2026-12-25 [实例 debug.log](D:/BeLoong/.minecraft/versions/BeLoong/logs/debug.log) 第 33196–47707 行范围，09:54:51 至 10:34:05，匹配 `Releasing large texture: beloong:` 共 56 条、16 个不同资源 ID、14 个不同秒。09:58:54 同秒有 7 条，按图片尺寸折算 28 MiB。日志会轮换。调用记录只能确认代码走到释放路径。

### 7. 角色模型、可见性与同步

**位置**　[NpcEntity.java:1632](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1632)、[NpcRenderer.java:61–62](../../src/main/java/com/zonlong/beloong/client/NpcRenderer.java#L61)、[ScriptTalk.java:287–306](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L287)、[StoryTutorial.java:155–165](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java#L155)、[StoryProgress.java:58–65](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L58)。

**现状与建议**　分身按玩家可见性发送，渲染时检查 CG 隐藏和原视锥条件。交谈候选每 5 刻更新，候选与教学提示比较变化才发包。演员查找有按轮次 UUID 直取路径，回退才经 loadedIn 扫描和复制列表。公共演员投影按脏数据同步。保留这些边界，避免用全世界扫描替换索引。

[几何目录](../../src/main/resources/assets/beloong/geo)中末为 267 骨、868 方块，白龙为 235 骨、889 方块。[动画目录](../../src/main/resources/assets/beloong/animations)中这两个角色各自的基础和额外动画分别为 11 + 2、6 + 3 个，共四份 JSON，原文件合计 5,494,182 字节。这些数字不能换算为实际绘制调用数、显存量或动画运行时堆大小。保留已验收动作。

## 尚未验证与建议测量

| 场景 | 固定条件与方法 | 观察量 |
|---|---|---|
| 客户端帧耗 | 同机、同档副本、同视角、分辨率、GUI、帧率限制与光影。预热后对照无演员、可见末、白龙 CG、H 静止和滚动，各取等长样本 | 客户端 spark、实际帧时间 P50/P95/P99、分配热点和 GC 暂停。CPU 占比不能换算为 FPS |
| JVM 堆与进程内存 | 同一 JVM 多次进入世界、离开、重进。分开记录正常与取消入世样本 | GC 后存活集、分配率、进程专用内存、旧世界和 NPC 的根引用链，避免把 JVM 已提交内存当成泄漏 |
| GPU 纹理 | 同一流程重复切立绘、进回顾、退场等待超过 200 个有效客户端刻，再回标题。分别记录有无光影 | 进程专用显存、纹理 ID 与尺寸、释放日志、稳定后的基线和瞬时峰值。分开驱动保留与活跃纹理 |
| 服务端并发 | 独立服同一地图，通关空闲、不同幕、同一公共演员，分别改变会话与追踪人数 | 服务端 spark、每刻耗时与 P95、集合分配、网络包数和字节数 |

开发源行号来自 `C/build/moddev/artifacts/neoforge-21.1.236-sources.jar`，C 为 `D:\Minecraft\BeLoong-Core`。正式实例 NeoForge 21.1.268 的变换后行为尚未动态核验。优先复测第 1、2 项，其他优化等实测收益明确后单独决定。本报告不改变本轮剧情实施范围。

## 2026-12-25 · 1.1.6 实施复验

作者在审查后指定一并修复第 1–5 项。前文路径与行号保留为 1.1.5 基线。

| 项 | 实现和边界 |
|---|---|
| 1 | LoadedNpcIndex 在入世事件只加入弱引用候选，查询时校验服务端 UUID 对应的对象身份。拒绝入世的副本不占正式槽位。离开、卸载、停服分别清理。 |
| 2 | NpcDialogueScreen 在同一会话中复用 DialogueHistory，最多 128 条。内容变更、界面初始化、宽度或语言改变时重新排版。DialogueHistoryTest 验证重复读取、追加、换尺寸与容量。 |
| 3 | ProjectionWatchers 按实体身份共享一次遍历的观察者快照，不跨刻保留。少量观察者直接读列表，超过四人转为集合。ProjectionWatchersTest 验证同一次遍历只取一次以及下一轮更新。 |
| 4 | AdvancementCache 按玩家分桶，最多 4096 条。20 刻失效，超限淘汰最近最少使用的整桶。保留进度事件、登出、重载清理。AdvancementCacheTest 覆盖过期、容量和失效。 |
| 5 | StoryTutorial 跳过已完成书签的幕查找，保留独立教学。StoryTime 复用选择和上次同步结果，按实际来源变化构造包。双倍推进使用书签和客户端本地计时。 |

### H 回顾短测

同机同一整合包副本设置，1600 × 900，GUI 比例 3，帧率上限 55。首次见末时由测试驱动加入相同的 96 条中文记录并开启 H，采集预热两秒后的 12 秒帧间隔。spark 另从打开 H 时起采样 12 秒，使用 Windows 内置 Java 采样引擎并保存到本地。两种采样的起点略有差异。

| 核心 | 帧数 | 帧间隔中位数 / P95 / P99（毫秒） | NpcDialogueScreen.render 累计采样（毫秒） |
|---|---:|---|---:|
| 1.1.5 | 591 | 19.95 / 27.99 / 31.89 | 936 |
| 1.1.6 | 592 | 19.91 / 28.65 / 31.45 | 344 |

旧版 wrap 调用栈累计 636 毫秒，新版回顾不再每帧遍历全部记录。两版帧间隔接近，P95 略升。采样时间含子调用，不能将相邻栈帧的时间相加。此次单次短测支持热点开销下降，无法推算整包帧率、内存或显存节省量。两份原始数据位于核心仓库 `build/polish-evidence/{legacy,final}/` 下的 .sparkprofile 与 samples.txt。未进行长时堆与显存采样，也未压测多人同时看公共演员。

### 入世失败复验

12:04:23，在正式版 1.1.6 的隔离新档中新建与场上末相同 UUID 的实体并尝试加入世界。游戏拒绝副本。按对象身份检查，索引保留原实体、排除副本，世界按 UUID 查到的也是原实体。见 `build/polish-evidence/skip/trace.log` 的 `INDEX accepted=false original=true copy=false actual=true`。此测试覆盖重复 UUID 拒绝路径，未模拟其他模组取消入世事件。
