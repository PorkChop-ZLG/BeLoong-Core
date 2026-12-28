# 龙魂塑像物品栏同步性能优化设计

2026-12-28 · 现行 rev 2 · 化龙核心 `master`，代码基线 `8963aa9`。面向化龙 1.4.1 热修复。已在独立服实现。[验收记录与边界](2026-12-28-dragon-soul-server-sync-plan.md#七修订-rev-2)。

**只替换独立服务器上的化龙核心 JAR。** 玩家继续使用原版化龙 1.4.1 客户端。服务端完成正常的物品栏比较后，如果发现相等的龙魂组件仍是两份独立对象，就让菜单快照复用服务器当前物品的龙魂组件。下一刻可以通过引用相同快速返回。保留独立的物品栈、原有变更通知、存档格式和网络协议。

## 一、问题和目标

[官方测试服第一轮](https://spark.lucko.me/9P5NlXgmGI)和[第二轮](https://spark.lucko.me/kLBA3Svl6d)中，`DragonSoulData.equals` 分别消耗全服主线程约 2.01 和 2.72 ms/tick。第二轮的 34.73 秒里，槽位监听约占 21.38 秒，远端槽位同步约占 13.30 秒。只处理客户端点击包会遗漏主要开销。这项优化针对日常掉刻，自动保存冻结另行处理。

龙魂组件保存龙状态、技能和缩放。一个 1.4.1 测试样本含 17 种形态、94 份阶段设置，皮肤预设占组件体积 98.4%。正常的 `ItemStack.copy()` 共享组件。点击包解码或独立重建物品后，内容相等的龙魂可能失去这种共享。原有比较发现没有变化便沿用旧快照，随后每刻重复比较嵌套 NBT。关闭背包后玩家菜单仍会被检查。

| 服务端状态 | 失去共享的快照 | 受控基线 | 修复后目标 |
|---|---|---:|---:|
| 生存模式拿起、原槽放回、关闭背包 | `remoteSlots` | 300 | 0 |
| 创造模式同槽写回一件独立解码的等值塑像 | `lastSlots`、`remoteSlots` | 600 | 0 |
| 上一场景再执行一次全量同步 | `lastSlots` | 300 | 0 |
| 将塑像移入普通箱子并保持界面打开 | 箱子槽位的 `remoteSlots` | 300 | 0 |
| 初始共享、开关普通箱子后、塑像存箱并关箱 | 无 | 0 | 0 |

计数口径为操作完成并执行一次正常检查后，接下来 300 次 `ServerPlayer.tick()` 中该物品进入 `DragonSoulData.equals` 的次数。基线来自[1.4.1 隔离排查](../../../BeLoong-Server/docs/1.4.1-龙魂塑像物品栏性能排查.md)，稳定期间槽位与全量发包请求均为零。创造模式覆盖是复现监听分支的一种方法，线上采样无法判断具体玩家和触发操作。

## 二、改动范围

Java 路径相对 `src/main/java/com/zonlong/beloong/`。新增两处实现，沿用现有龙之生存与 GeckoLib 依赖。

| 位置 | 职责 |
|---|---|
| `mixin/minecraft/DragonSoulMenuSnapshotMixin.java` | 注入 `AbstractContainerMenu`，选择本次检查的快照，判断执行端、线程和菜单状态，只写回对应快照 |
| `perf/DragonSoulSnapshot.java` | 无状态地检查物品及组件，按需构造等值快照。无需持有菜单、玩家或世界 |
| `src/main/resources/beloong.mixins.json` | 向公共 `mixins` 列表增量登记 `minecraft.DragonSoulMenuSnapshotMixin`，保留其他条目 |

公共注入仅在独立服执行优化。先用 `FMLEnvironment.dist.isDedicatedServer()` 排除客户端进程和单人内置服，再对候选物品确认 `ServerLifecycleHooks.getCurrentServer()` 非空且 `isSameThread()`。不引用客户端类，不在静态初始化时取尚未注册的组件。旧客户端无需加载本次新增类。

### 三个入口

在下列方法正常返回处使用不取消原方法的 `@Inject`。前两个方法的参数依次为 `int`、`ItemStack`、`Supplier<ItemStack>`，处理器末尾为 `CallbackInfo`。第三个处理器仅接收 `CallbackInfo`。

| 目标方法 | 当前服务端值 | 允许替换的位置 |
|---|---|---|
| `triggerSlotListeners` | 本次检查的 `stack` | `lastSlots[slotIndex]` |
| `synchronizeSlotToRemote` | 本次检查的 `stack` | `remoteSlots[slotIndex]` |
| `synchronizeCarriedToRemote()` | `getCarried()` | `remoteCarried` |

前两个方法的 JVM 描述符为 `(ILnet/minecraft/world/item/ItemStack;Ljava/util/function/Supplier;)V`，第三个为 `()V`。显式指定 `remap = false`，按项目约定使用 `@Shadow`、`@Final` 访问两个列表，仅替换列表项。标量快照可重新赋值。保留原版目标默认必需的注入检查。

选择返回处，是为了先让原有监听器、同步器及 GeckoLib 的动画 ID 比较完整执行。避免在同一个 `ItemStack.matches` 调用上再叠加包装，也不依赖 Mixin 生成的方法名。接受首次遇到独立等值组件时多做一次严格核对。后续同一状态不得再深比较或构造副本。

## 三、单次处理规则

1. **先排除无关路径。** 若处于 `suppressRemoteUpdates`，三个入口均跳过，等恢复后的正常检查。槽位索引不合法、栈为空或当前物品不是 `DSItems.DRAGON_SOUL` 时返回。光标路径可先检查 `remoteCarried`。其他物品不查组件、不复制、不扫描菜单。
2. **只读当前项。** 取本次入口对应的快照。两个栈必须为同一物品且数量相等。读取 `DSDataComponents.DRAGON_SOUL.get()` 对应的两个组件。若任何一方缺失组件、仅有旧版 `CUSTOM_DATA`、`dragonData().isEmpty()` 或两边已是同一引用，直接返回。用引用比较判断是否共享，避免在这一步触发 record 的 `equals`。
3. **严格确认等值。** 仅在组件引用不同的候选上，对两个栈的 `getComponents()` 做完整相等比较，覆盖龙状态、技能、缩放、名字、模型、动画 ID 及其他附加组件。不得按物种、皮肤摘要或哈希相等放行。任一差异都保留原处理结果。这里不复用可能忽略动画 ID 的宽松比较。
4. **仅替换快照中的龙魂值。** 复制旧快照，在副本上用 `set` 将龙魂组件换成当前服务端栈的组件，保留快照的其他成分。利用组件表写时复制，不直接修改旧快照，避免影响 `lastSlots`、`remoteSlots` 或监听器共享的旧栈。不得把活的 `ItemStack` 本身放入快照列表，更不能反向把客户端数据写入背包。
5. **写回前检查对象仍然有效。** 槽位仍指向传入的栈、该位置仍持有刚才读出的快照，且未进入抑制状态才写回。光标同理。遇到监听器重入、槽位被替换或每次读取都返回新栈的虚拟容器，放弃本次优化。复核槽位只发生在可能写回时。各入口独立处理，不连带更新另一份快照。

成功写回后，快照栈与服务端栈应是不同对象，二者的龙魂组件应是同一对象。真正更新龙魂时，当前栈换成新的组件，原快照仍持有上一个组件，原有比较继续触发通知。原流程已经更新快照并恢复共享时，第 2 步会直接退出。

**可变 NBT 是发布前必须验证的风险。** `DragonSoulData` 是 record，内部两个 `CompoundTag` 仍可修改。2.0.78 的主要存入和交换路径会新建组件，取出则移除组件。本次复核的 1.4.1 附属、脚本和旧档迁移中，未发现直接改写已挂载龙魂嵌套标签的实际路径。若有路径依赖独立快照观察原地修改，共享后可能漏报。该路径必须先改为替换组件或能被可靠排除，否则暂停发布。不能以引用相同证明从来没有原地写入。

整个方案不改全局 `equals`、`hashCode`、`ItemStack.matches`，不接管点击处理，不主动全量同步，不额外发包或调用监听器。无跨槽位缓存、定时任务及玩家状态。关箱、死亡、重登、切维度沿用原菜单生命周期。

## 四、1.4.1 兼容与后续双端方案

| 本次热修复必须保持 | 后续双端版本再决定 |
|---|---|
| 客户端沿用原 1.4.1、核心 1.1.9。保持现有注册项、依赖声明、网络通道、版本串和编解码器 | 若变更线上格式，单独设计双方版本协商与旧数据读取 |
| 原有龙魂组件、旧物品、皮肤、技能和缩放原样保留，不重写玩家数据 | 评估仅持久化当前物种预设，以及旧格式到新格式的过渡 |
| 菜单层只依赖“取得龙魂组件、核对等值、生成等值快照”三个操作，不解析 `skin_data` 内部结构 | 将结构变化收敛在龙魂读写及快照辅助类，菜单注入点可继续复用 |

本期不加入空协议、格式版本字段或未使用的开关。将来若精简皮肤，必须一起设计恢复逻辑。当前 `DragonStateHandler.deserializeNBT` 会新建 `SkinData`，只删非当前物种数据可能导致其他形态皮肤丢失。先明确转赠、交换、放置展示和旧档回读时的预设归属，再按物种合并并完成双端往返测试。

## 五、实施后的验收与回滚

按以下顺序执行。保留未修复组和候选组，使用同一测试档副本、同一物品、配置和操作顺序。各项实测及限制见[计划第七节](2026-12-28-dragon-soul-server-sync-plan.md#七修订-rev-2)。

1. **构建与加载。** 在核心目录执行 `.\gradlew.bat build --rerun-tasks --no-build-cache` 和 `.\gradlew.bat runClient`。检查产物、开发客户端和发行版独立服的 Mixin 日志及实际注入点。客户端和单人内置服的快照替换次数应为零。确认最终 JAR 无临时探针。
2. **旧客户端准入。** 只替换隔离独立服的核心 JAR。原始化龙 1.4.1 懒人包保持不变，完整登录、进世界、开关容器、使用龙魂、切维度、退出重登。检查双方无握手、注册表、载荷或解码错误。开发客户端成功启动不能代替此项。
3. **性能回归。** 重跑第一节各场景，每组两轮。补测光标持有、快捷键换位、Shift 转移、1/2/4 件塑像及普通物品满箱。分别记录首次检查和稳定 300 次玩家 tick。对稳定的等值槽位，龙魂深比较、快照重建、额外通知与额外发包均应为零。使用同场景 spark 对照两个分支、整段 `broadcastChanges` 耗时、MSPT 和客户端帧时间，确认开销没有转移进辅助类。动态生成独立新组件的容器单列。
4. **正确性。** 分别改变一项皮肤图层、技能、缩放、物品名、模型、GeckoLib 动画 ID 和数量，核对服务端真实物品、旧客户端显示、监听事件和发包与未修复组一致。覆盖空塑像、旧格式、交换、放置取回、双人转赠、死亡重生、菜单重入、抑制同步与全量纠正。复测序章以太龙存入后能继续剧情。保留人为原地修改嵌套标签的反例。1.4.1 实际操作不能新增漏报、物品丢失或复制。
5. **发布与回滚。** 记录旧客户端、部署前服务端及候选核心 JAR 的 SHA-256。保留原服务端 JAR，停服后单独替换并重启。出现旧客户端拒连、错槽、重复发包、同步遗漏或明显性能退化时停服换回原 JAR。设计不要求降级存档或回退客户端。

## 六、源码依据与升级必查项

- 核心 [gradle.properties](../../gradle.properties) 第 12～22 行、[build.gradle](../../build.gradle) 第 148～150 行。开发 NeoForge 21.1.236，发行服 21.1.268。开发依赖龙之生存 `420799:10073669` 与 GeckoLib `388172:9939003` 的 JAR 哈希分别与发行服 2.0.78、4.9.6 一致。设计时本机发行服务端和旧懒人包的 `beloong-1.1.9.jar` SHA-256 均为 `603705C53BE0CDDA5E1E42D44B45CB69D05EBE86B6EE54BFB0C85C97B3585B62`。上线前另核实目标服务器文件。
- [核心网络注册](../../src/main/java/com/zonlong/beloong/BeLoongCore.java) 第 211 行起、[序章退出判定](../../src/main/java/com/zonlong/beloong/npcstory/PrologueExit.java) 第 23～37 行。热修复保持两者语义。
- 原版对照以 `build/review-src/neoforge-21.1.236/net/minecraft/` 为根。`world/inventory/AbstractContainerMenu.java` 第 46～63、173～207、216～278、792～808 行，`server/network/ServerGamePacketListenerImpl.java` 第 1701～1733、1780～1805 行，`world/item/ItemStack.java` 第 228、570～578、605～610、632～637 行，`core/component/PatchedDataComponentMap.java` 第 66～78、211～226 行。升级复核三处方法签名、字段类型与可见性、抑制标记、写时复制和菜单转移。发行环境的访问变换可能放宽成员可见性，需核对实际变换后的类及 GeckoLib 包装顺序。
- 龙之生存对照以 `D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/` 为根。复核 `registry/DSItems.java` 第 395 行、`registry/data_components/DSDataComponents.java` 第 23 行、`registry/data_components/DragonSoulData.java` 第 9～16 行、`common/items/DragonSoulItem.java` 第 143～206 行、`common/capability/DragonStateHandler.java` 第 649～703、802～804 行和 `common/capability/SkinData.java` 第 60～68 行。升级时重新确认组件注册、等值语义、原地写入及旧数据恢复方式。

## 七、修订 rev 2

2026-12-28，用户裁定按 1.4.1 实际写入路径验收，取代第三节与第五节第 4 项对所有人为原地写入均不得漏报的要求。发现实际路径新增漏报仍须停发。保留 N2 作为升级时必须重做的反例。

- [菜单注入](../../src/main/java/com/zonlong/beloong/mixin/minecraft/DragonSoulMenuSnapshotMixin.java)在原逻辑返回后分别处理监听、远端槽和光标。独立服主线程才会写回。抑制、重入、槽位变化、旧快照被换掉或组件引用改变都放弃写回。每个菜单只增加一个防重入标志，退出时在 `finally` 清除。
- [候选判断](../../src/main/java/com/zonlong/beloong/perf/DragonSoulSnapshot.java)先排除普通物品、空龙魂及已共享组件。槽位重复读取不稳定时直接退出。只有完整组件相等才复制旧快照，并在该副本上替换龙魂值。没有修改协议、客户端、版本号或龙之生存的序列化。
- 用新组件替换的真实变更仍走原版同步。人为绕过组件替换，直接改已挂载的内部标签时，原先分离的快照会从能观察到变化变成观察不到。若新增模组、脚本或升级改变了写入方式，先复测该路径。未采用周期性深比较、哈希缓存或修改全局等值判定。
- 一件塑像的两条槽位路径均分离时，首次广播中位数增加约 0.71 ms。后续每次稳定广播节省约 0.72 ms。每次读取都重建物品的动态槽位不承诺提速。完整结果见[实施与验收](2026-12-28-dragon-soul-server-sync-plan.md#七修订-rev-2)。
