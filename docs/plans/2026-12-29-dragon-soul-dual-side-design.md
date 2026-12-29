# 龙魂塑像双端优化设计

现行 rev 2 · 2026-12-29 · 化龙 1.4.1fix · 核心基线 `1acee94`（1.1.10）· **已部署开发实例，独立服务端未更新**

配套[复现、自动化测试与性能对比计划](2026-12-29-dragon-soul-dual-side-plan.md)。第二节保留实施前的离线估算，实际构建、联机及性能数据见[实测报告](2026-12-29-dragon-soul-dual-side-report.md)。

## 1. 目标和边界

**一件塑像只带走这条龙的完整外观。** 玩家拿到别人的龙魂，能使用赠送者为这个龙种设计的各阶段皮肤，自己的其他龙种和个人显示偏好不受影响。单人游戏与局域网房主的内置服务器也应获得已有的菜单快照优化。

本次由整合包作者裁定采用 **A1**。允许同龙种直接覆盖，不做备份或临时皮肤层，不代写龙生编辑器的本地存档槽。取代[第一阶段设计第三、四节](2026-12-28-dragon-soul-server-sync-design.md#L33)中只限独立服、龙魂数据原样写入和旧客户端准入的约束。保留其严格等值、真实写入路径不得新增漏报、保留人为反例的要求。[热修复清理](2026-12-29-hotfix-cleanup-design.md#L21)由另一专项完成，沿用其版本基线。

| 本次处理 | 保持原行为 |
|---|---|
| 存入和交换时写入的龙魂皮肤，取出和交换时的皮肤合并 | 玩家常规存档、登录、重生、祭坛、跨维度、追踪及周期同步 |
| 新旧塑像的使用、展示和取回验证 | `SyncComplete`、成长回传、技能和飞行同步、在线皮肤优先级、DSRO 渲染缓存 |
| 逻辑服务端的菜单快照适用范围 | 客户端本地菜单、物品等值语义、真实槽位、通知顺序和发包决定 |

不改玩家附件格式，不批量迁移背包、容器或已放置塑像，不加配置、依赖、组件注册或网络包。成长触发皮肤回传另行调查。本次只检查它在龙魂操作后是否导致皮肤被旧值覆盖。

## 2. 已核对的机制和预期收益

龙生指 Dragon Survival 1.21.1 **2.0.78**。下列行号对应本机[参考源码](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival)，关键调用与整合包实装 JAR 字节码已对照。实施时重核构建依赖与运行版本。

1. [DragonSoulItem.java 第 132～225 行](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/items/DragonSoulItem.java#L132)在使用完成时处理两次写入调用点和两次读取调用点。服务端发送实体事件 9，客户端仍在使用该物品时也可能执行完成逻辑。两端使用同一套规则，以服务端最终物品和玩家数据为准。参见开发映射 `ServerPlayer:1418`、`Player:494`、`LivingEntity:3271`。
2. [DragonStateHandler.java 第 649～710 行](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/capability/DragonStateHandler.java#L649)已经对龙魂单独处理成长记录，却仍写出整张皮肤表。该入口还会移除当前物种的历史成长记录，**禁止为了取样或重试而重复调用**。
3. [SkinData.java 第 33～95 行](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/capability/SkinData.java#L33)在物理客户端可初始化所有注册物种的默认预设，独立服初始表为空。预设数量不能直接换算成玩家玩过的龙种数量。[恢复入口第 802～809 行](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/capability/DragonStateHandler.java#L802)会新建整个皮肤对象。只裁剪写入会丢掉接收者其他预设，直接省略开关还可能把它读成关闭。
4. [第一阶段实测](2026-12-28-dragon-soul-server-sync-plan.md#L217)已消除独立服稳定快照的重复深比较。现有 [DragonSoulMenuSnapshotMixin](../../src/main/java/com/zonlong/beloong/mixin/minecraft/DragonSoulMenuSnapshotMixin.java#L45)仍排除内置服。第二阶段单独衡量物品大小、读写与传输开销、内置服快照，不重复计算上一阶段收益。

### 固定样本的离线估算

从 `build/dragon-soul-sync/soul.nbt` 取 `components → dragonsurvival:dragon_soul`，写出该复合标签的二进制内容，排除自身名称和类型头。样本为青年以太龙，原有 17 份预设、94 个阶段，`skin_data` 共 159,219 B。只在内存中留下 `dragonsurvival:aether_dragon` 对应的整份预设（6 阶段及模型、物种），不留显示开关，其余字段不变。

| 指标 | 原样 | A1 内存投影 | 减少 |
|---|---:|---:|---:|
| 龙魂组件内容 | 161,756 B | 12,890 B | 92.0% |
| 同一内容用 zlib 等级 6 压缩 | 4,895 B | 1,190 B | 75.7% |

新物品预计会减小物品栏同步、容器全量同步、方块实体保存与展示请求的数据量。压缩后的实际字节数受标签顺序、整包内容及网络管线影响。此表不代表真实流量、CPU、帧率或每 tick 的节省量。已有大塑像静置时仍保持原体积。使用龙魂后的完整玩家同步仍有原有成本。

## 3. 数据归属和玩法

以玩家甲赠送金色以太龙、乙拥有蓝色以太龙和一套独立星辰龙预设为例。外观指编辑器预设，包含模型、物种、各阶段的图层、颜色、发光、翅膀和 `defaultSkin` 等龙生可序列化字段。

| 操作 | 玩家侧结果 | 物品侧结果 |
|---|---|---|
| 甲以龙形使用空塑像 | 按龙生规则变回人形，不主动清理个人预设库 | 保存甲此时的以太龙及金色全阶段预设 |
| 人形乙取出 | 乙变为金色以太龙，覆盖原蓝色预设，星辰龙不变 | 清空龙魂和对应模型标记，不自动备份蓝色 |
| 蓝色以太龙乙交换 | 乙变为金色以太龙 | 保存交换前的蓝色以太龙、其技能和预设，再换一次可取回 |
| 星辰龙乙交换 | 乙变为金色以太龙，乙原来存留的以太龙预设也按 A1 覆盖 | 保存乙交换前的星辰龙及其预设 |
| 乙编辑后再存、转赠丙 | 丙收到乙最后保存的设计，后续成长使用各自阶段 | 新物品反映存入当时的值，不随乙后续编辑改变 |
| 放置、转向、锁定、卸载、重进、取回 | 展示塑像自身的外观，不修改观察者预设 | 沿用龙生的所有权、动画、缩放、取回与复制规则 |

**覆盖单位为完整物种注册键。** 以 `dragon_handler.dragon_species` 为准。化形与原龙若用不同键，按两套预设处理，不按名称、阶段或模型相似度推断关联。只覆盖目标龙种，不能把甲与乙同一龙种的不同阶段拼成一套。异种交换也可能覆盖乙以前为目标龙种设计的皮肤，只有当时穿在身上的龙会换入塑像。

**显示偏好归接收者。** 新塑像不写 `render_custom_skin`，旧塑像即便带有也忽略。保留乙操作前的对应值，不修改乙本地的 `render_other_players_custom_skins`。两者都不影响保留每阶段的 `defaultSkin`。不记录赠送者身份或下载在线贴图。[龙生渲染器](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/models/DragonModel.java#L153)在满足条件时可能优先显示乙的在线贴图。验收分别检查预设内容和最终画面。

## 4. 推荐实现

### 4.1 改动位置

以下是拟改动清单。Java 根路径为 `src/main/java/com/zonlong/beloong/`。

| 文件 | 职责 |
|---|---|
| 新增 `perf/DragonSoulSkin.java` | 封装单物种写入、读取筛选、接收者预设合并与偏好保留，无静态玩家状态 |
| 新增 `mixin/dragonsurvival/DragonSoulSkinMixin.java` | 仅在龙生带 `isDragonSoul` 的两个重载内处理皮肤调用，读写各一个目标调用 |
| `src/main/resources/beloong.mixins.json` | 挂入公共 `mixins`，让独立服和客户端都加载，沿用必需注入检查 |
| `mixin/minecraft/DragonSoulMenuSnapshotMixin.java` | 放开物理端限制，保留逻辑服务端主线程及原有保护 |

不合并到现有负责默认破坏开关的 `DragonStateHandlerMixin`。优先用 MixinExtras 包装精确调用点，读取前用方法调用内的局部共享值捕获接收者原皮肤。只允许 `isDragonSoul == true` 执行新逻辑。普通重载原参调用原方法一次，不读取预设、不构造临时标签。不得使用全局开关、按线程猜测物品操作或覆盖整个 `finishUsingItem`。

当前参考源码和实装调用中，带布尔参数的龙魂分支来自 `DragonSoulItem`。实施前审计最终整包及嵌套依赖的实际调用者。若发现其他功能也传入 `true`，先把边界收紧到塑像调用，再验收。公共类只使用独立服已有的龙生数据 API，避免加载渲染器、Minecraft 客户端和默认部件资源。龙生的 `SkinPreset` 位于 client 包却也由其独立服数据层使用，仍须实际启动独立服验证。

### 4.2 写入时直接选取

1. 对存入、交换两个分支，在龙生为当前龙生成状态时取操作前的完整物种键。只查 `skinPresets` 中这一项，不获取会刷新或改写预设的便利方法。
2. 新建 `skin_data`。存在有效当前预设时调用其原生 [SkinPreset.serializeNBT](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/skin_editor_system/objects/SkinPreset.java#L125) 一次，挂在该物种键下，保留全部有效阶段。新标签由新物品独占。不得先序列化全表再删除，或直接删玩家表中的项。
3. 原生 [DragonSoulData](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/data_components/DragonSoulData.java#L9) 的 `dragon_handler`、`magic_data`、`scale` 及组件 ID、Codec 保持原样。除 `skin_data` 外不主动筛减任何字段。存入与交换的技能、成长、授权、冷却、缩放和模型标记继续由原方法处理。

### 4.3 读取时按物种合并

1. 进入龙魂恢复分支时，在龙生替换 `skinData` **之前**保留乙的旧皮肤对象和显示偏好，仅在本次调用内使用。目标物种取自即将载入的龙魂，不能取乙交换前的龙种。
2. 让龙生照常创建新的 `SkinData`。在其读入皮肤的位置准备独立临时标签，只复制目标物种子树，附上乙的偏好供此次解码使用。旧大标签也只读这一项。预设内部有延迟解码，不能让闭包长期抓住原物品的可变标签。
3. 沿用带 `dragonBody` 的原生读取方法及其按外层物种键修复旧预设的逻辑。把乙原先的非目标预设转入新表，覆盖客户端刚初始化的对应默认项。不对其他预设再次编码解码，不从甲的旧塑像恢复其他物种。仅在同一玩家对象内转移未变化项，禁止跨玩家、物品、展示实体共享可变数据。
4. 由龙生继续刷新身体并标记当前阶段需要编译。保留新对象自己的运行时缓存，不移植旧 `isCompiled`、`recompileSkin` 或空白皮肤临时状态。完成后观察完整玩家同步及可能的皮肤回传，确认不发生二次覆盖。

**交换顺序不得调整。** 龙生先序列化乙的原龙状态，再读取甲的龙状态，随后才保存乙当前技能、切换技能物种、装入甲的技能、写回乙的龙魂。不要在换完形态后重新计算出站预设，也不要以为技能序列化发生在原龙状态读取之前。保留龙生的飞行和旋冲授权恢复逻辑。不会为修复其他历史成长记录改变龙生自有的清理行为。

### 4.4 旧物品、缺失预设与异常

| 输入 | 处理与验收边界 |
|---|---|
| 完整旧组件、新的单物种组件 | 用同一读取规则。无需格式标记。旧物品在背包、箱子、展示或取回时不主动改写，消费或交换时才应用 A1。原物品内夹带的其他物种不会迁入接收者，也不会另行归档 |
| 旧 `CUSTOM_DATA.dragon/soul` 或混合数据 | 保留龙生 `parseLegacy` 的优先级、有效性判断与清键时机。纯旧键不一定通过 `use` 或 `place` 的组件前置条件，分开测真实入口和直接调用完成方法，不扩大可使用范围 |
| 有效物种但当前预设缺失 | 建议按“没有可转赠的外观”处理。写入空 `skin_data`，无需虚构其他龙种。读取优先保留乙同物种且模型兼容的已有预设，否则走龙生默认初始化。独立服没有部件资源，不能强造客户端默认图层。必须验证重登、编辑器及再次存入 |
| 有明确默认皮肤或可读的旧预设 | 属于可转赠的外观，按 A1 应用，不能凭颜色、默认标记或 `isEmpty()` 把有键的合法预设当缺失。按龙生原生解码处理旧物种标记和缺阶段情况 |
| 空塑像、空组件、未注册物种、结构损坏、附属自定义字段 | 空态走原有判断。先以基线验证异常输入，不能猜物种、把错误当空魂写回或吞异常后继续消费。出现基线可读数据无法恢复、未知有意义字段被丢弃或实际预设缺失导致损失时，阻断发布并补充样本 |

缺失预设的规则为本稿技术建议，适用于确实无有效来源的情形。若实际完整预设因同步时序未到达服务端，按数据丢失调查，不能用默认外观掩盖。

### 4.5 逻辑服务端与展示

菜单仅放宽 `FMLEnvironment.dist.isDedicatedServer()`。保留 `ServerLifecycleHooks.getCurrentServer()` 非空和 `isSameThread()`、抑制同步、重入、槽位范围、前后引用复核，以及 [DragonSoulSnapshot](../../src/main/java/com/zonlong/beloong/perf/DragonSoulSnapshot.java#L28) 的完整组件等值检查。独立服和内置服仅在服务器线程写入 `lastSlots`、`remoteSlots`、`remoteCarried` 的快照副本。客户端渲染线程、连接远端服时的本地菜单、停服和切档期间不得写入。

[方块实体](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/server/tileentity/DragonSoulBlockEntity.java#L48)使用普通读取入口创建独立展示对象。保留 `getUpdateTag`、[展示数据补请求](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/network/dragon_soul_block/RequestDragonSoulData.java#L29)、[创造掉落及复制](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/common/blocks/DragonSoulBlock.java#L155)的完整组件语义。新物品随内容变小自然受益。不给旧塑像下发另一个有损的展示副本。

## 5. 方案取舍与升级检查

| 方向 | 取舍 |
|---|---|
| 推荐的单物种读写与合并 | 两个局部皮肤调用点和一处菜单条件。可以直接对照非皮肤字段与普通入口。主要风险是龙生升级、默认皮肤和双端时序 |
| 先生成完整 NBT 再删除 | 同样能瘦身，却仍构造全物种标签。只用来离线计算预期，不作为生产实现 |
| 全局修改皮肤序列化或下发精简玩家包 | 影响玩家保存、编辑、观察者和其他附属，超出本次授权。仅改写入也会破坏接收者的其他预设 |

升级时核对 `DragonStateHandler.serializeNBT(Provider, boolean)` 中返回 CompoundTag 的 `SkinData.serializeNBT(Provider)`、`deserializeNBT(Provider, CompoundTag, boolean)` 中的新建对象和 `SkinData.deserializeNBT(Provider, CompoundTag, Holder)`。实装 2.0.78 对应字节码偏移分别为 344、552 和 574，仅用于定位，不依赖偏移注入。避开返回 Tag 的桥接重载。检查 `finishUsingItem` 两处写、两处读及布尔实参、旧键处理、延迟解码、物种与阶段注册表、菜单三个 RETURN 注入点、DSRO 和附属冲突。显式使用完整目标签名、`remap = false` 和目标数量校验，任何必需注入失配均阻断发布。

发布仅支持配套双端。1.1.10 已升级剧情通道，不能据此推断本次候选与 1.1.10 间一定会拒连。龙魂复用现有组件，本稿不借用剧情通道做版本判断。旧核心即使能解码新物品，也可能在取出时重置其他预设。发布前备份世界、玩家及两端程序，降级需要处理已经产生的精简塑像，详见配套计划。

## 修订 rev 2 · 2026-12-29

整合包作者批准按 A1 实施，并明确本次暂不处理成长触发的皮肤回传。此节取代第四节的实施建议状态，保留第一至三节的玩法裁定。没有加入普通玩家数据压缩、全局成长拦截、跨版本握手、新配置或主动迁移。

- [DragonSoulSkinMixin](../../src/main/java/com/zonlong/beloong/mixin/dragonsurvival/DragonSoulSkinMixin.java) 在两个布尔重载中限定龙魂分支。写时只调目标预设的序列化方法。读取时在方法头用调用局部变量保留接收者，再包装原生皮肤解码调用。普通入口照常委托。仍由龙生完成物种、阶段、技能切换、授权及同步。
- [DragonSoulSkin](../../src/main/java/com/zonlong/beloong/perf/DragonSoulSkin.java) 沿用原生新对象及其缓存，只在同一玩家内移交未变的预设。为延迟解码深复制传入的单个预设，保留接收者开关。没有有效目标子标签时优先保留模型匹配的预设，模型不匹配时交给原生初始化。没有先生成整表再删键，以免仍支付完整写入成本。
- [菜单快照](../../src/main/java/com/zonlong/beloong/mixin/minecraft/DragonSoulMenuSnapshotMixin.java) 删除物理独立服判断。实际服务器主线程、严格等值、重入与抑制、槽位和引用复核维持原约束。没有用哈希或模糊相等替代组件比较。人为原地修改仍可能漏报，版本升级时须重新审计。
- 本次只构建同版本号的候选包。后续发布须用哈希核对两端，并先保全玩家及世界数据。尚未覆盖的验收场景和计时限制见实测报告。
