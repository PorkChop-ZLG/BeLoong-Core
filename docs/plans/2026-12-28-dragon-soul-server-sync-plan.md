# 龙魂塑像物品栏同步优化实施与验收计划

2026-12-28 · rev 1 · 化龙 1.4.1 热修复 · 化龙核心 `master` / `8963aa9`。对应[设计 rev 1](2026-12-28-dragon-soul-server-sync-design.md)。已完成独立静态复核，以下开发、自动化、实机和发布均待执行。

**目标**　只更新独立服的化龙核心，让已装入龙魂、内容相等且保持稳定的塑像在下一轮 300 次玩家 tick 内进入 `DragonSoulData.equals` 的次数降至 0。真实变更的监听、纠正包、客户端显示和存档结果必须与对照一致。旧版 1.4.1 客户端无需更新。

**验收裁定**　2026-12-28，用户确认以 **1.4.1 实际写入路径** 为准。保留人为直接修改嵌套 NBT 的反例，单列共享前后的差异。发现实际路径新增漏报立即停发。适用于[设计第三节](2026-12-28-dragon-soul-server-sync-design.md#L59)和第五节第 4 项。

## 一、独立复核

**结论**　当前未发现阻塞实施的实际写入路径或注入点冲突。按设计在原方法返回后修复对应快照。只处理点击包会漏掉槽位监听，强制全量同步也不能保证修复监听快照。双端精简皮肤留待独立设计，热修复保持物品、注册、协议和版本不变。

### 严重

未发现已确认的严重问题。已核对的写入行为和仍需验证的边界见第 4 项。

### 重要

1. **区分三个对照版本。** 本机发行服和客户端的核心同为 `1.1.9`，SHA-256 均为 `603705C53BE0CDDA5E1E42D44B45CB69D05EBE86B6EE54BFB0C85C97B3585B62`。现存 `build/libs/beloong-1.1.9.jar` 为 `DE873562AFA83A66CE8BB2A1218974AE9D4B1EE575D38FE8422FCD4A1237218D`，已有 NPC、传奇怪物等差异。两份产物的 `BeLoongCore` 反汇编一致。以[网络注册](../../src/main/java/com/zonlong/beloong/BeLoongCore.java#L210)和实际登录复核兼容性，禁止仅凭文件名认定同版。
2. **三条路径须各自命中。** 开发版 21.1.236 的 merged JAR 和此前 21.1.268 隔离服变换后的类，三处方法描述符相同。发行环境两个列表已变为公开且无 `final` 标志，标量和抑制标志为 `protected`。按开发声明使用 `@Shadow`，列表标 `@Final`，仅替换元素。复查详细日志中可能出现的 `@Final` 差异及实际注入结果。GeckoLib 4.9.6 在两处槽位比较后还核对动画 ID，光标走普通 `ItemStack.matches`。单独测试三处，不能从槽位结果推断光标行为。

### 可选

3. **先确认候选槽位稳定，再比较完整组件。** 仅在两边都有有效且引用分离的龙魂时，先排除每读一次就产生新栈的槽位。保留写回前的有效性复核。用动态槽位对照测量额外读取、深比较和复制，防止每刻生成即将丢弃的副本。

### 已知取舍

4. **快照与当前栈会共用内部标签。** 已核对龙之生存 2.0.78 的存入、交换使用新组件，取出移除组件。旧档迁移通过 `CUSTOM_DATA.getUnsafe()` 删除旧键 `dragon`、`soul`，与直接修改已挂载的 `dragonData`、`abilityData` 有别。扫描本机 `../BeLoong-Server/mods/` 的 193 个 JAR 及其内嵌 JAR 的直接引用，并检索服务端脚本。核心序章和星辰龙提示框读取物种，未发现直接改写现有龙魂内部标签的路径。静态检索无法排除反射、动态键、通用组件编辑及不同部署的脚本，按 T1 和 N1～N3 复核。
5. **只对稳定的严格等值状态承诺归零。** `ItemStack.copy()` 产生独立的组件表对象，底层补丁映射在写入前共享。Java 21 的 `Optional.equals` 经 `Objects.equals` 对相同值引用短路。允许第一次修复多做一次完整等值检查。严格不等、每次动态生成新组件和抑制期间分别记录，不将它们混入稳定场景。

## 二、实施顺序

所有命令从 `D:\Minecraft\BeLoong-Core` 执行。下文 `J` 表示 `src/main/java/com/zonlong/beloong`。仅 T3 和 T4 涉及正式运行逻辑，所有测试工具与样本置于正式产物之外。

### T1　固定测试环境，复核写入路径

- [ ] 核对 `git status -sb`、`git rev-parse HEAD` 和设计稿。用 `Get-FileHash -Algorithm SHA256` 记录下表各组核心、龙之生存、GeckoLib 及测试样本。固定 Java 21、Minecraft 1.21.1、发行 NeoForge 21.1.268、模组清单、脚本、堆、CPU、世界副本和操作顺序。每次只加载一份核心。

| 组别 | 来源 | 用途 |
|---|---|---|
| R 发行组 | 未改动的 1.4.1 客户端和配套服务端 | 重现用户环境，旧客户端先连 R 再连 B |
| A 源码对照组 | 改代码前从 `8963aa9` 重新构建并单独保存 | 与 B 做单变量对照，隔离已有热修复 |
| B 候选组 | 在 A 上只加入下文三处正式改动后全新构建 | 自动化、实机、回滚演练使用同一产物 |

- [ ] A 和 B 分别执行 `.\gradlew.bat build --rerun-tasks --no-build-cache`。按组保留产物和日志，构建失败不得取用旧 JAR。开发依赖沿用 [CurseMaven 坐标](../../build.gradle#L144)，不将发行包的 JAR 加入 Gradle 依赖。
- [ ] 对部署清单增量复查龙魂组件读取、旧数据迁移、物品编辑、附属与脚本，包括 `getHandlerData`、`dragonData`、`abilityData` 返回值的后续写入。记录调用方、是否仍挂载、是否替换组件、哪个快照可观察变化。有实际原地写入且无法安全排除时先停下，单独处理该路径。

### T2　先在未修复版本上复现

- [ ] 计划在 `src/test/dragon_soul/` 放隔离测试用的 `Agent.java`、`Hook.java`、`Probe.java`，由 `src/test/python/check_dragon_soul_sync.py` 驱动。探针单独编译，复用 Gradle 解析的测试类路径。只在隔离 JVM 加载 Java agent，计数时不改方法返回值和控制流。输出到 `build/dragon-soul-sync/`。不把计数器、命令、测试数据或调试开关写进主模组。
- [ ] 只读参考旧实验的 `%TEMP%\bl-141-soul-lab-27dec\Probe.java` 第 76～93、167～214 行和 `console.txt` 第 1383～1421 行。重新建隔离副本，绑定 `127.0.0.1` 与空闲端口。旧临时目录缺失时，使用测试档中存入以太龙的完整塑像导出物品副本，记录样本特征。不要提交玩家 NBT。
- [ ] 在独立服主线程创建测试玩家和进程内连接，用 `ItemStack.OPTIONAL_STREAM_CODEC` 往返物品，用各自的 `STREAM_CODEC` 往返点击包和创造写槽包并交给原处理方法。初始断言普通复制共享组件、编解码后内容严格相等且引用分离。旧样本的物品流长度为 161,766 字节，仅作样本核对。
- [ ] 先以非等值物品证明监听、单槽、光标、全量计数器均能捕获正例。R、A 各跑两轮，确认 T5 中已有基线。再把候选的归零断言用于 A，P1、P3、P4、P5 必须因非零比较次数失败。若对照未复现，检查样本、引用关系、菜单和探针，禁止把全零直接判成通过。

### T3　实现无状态快照处理并先测后接入

- [ ] 先写 `src/test/java/com/zonlong/beloong/perf/DragonSoulSnapshotTest.java`。用独立的两组嵌套标签覆盖缺失、空龙状态、同引用、等值异引用及只改变皮肤、技能、缩放之一的情形。断言同引用跳过，等值异引用需进入严格核对，不根据引用不同判成内容不同。避免在普通 JUnit 中强行加载尚未注册的 DS 物品。真实注册、组件表和写时复制由隔离服断言。
- [ ] 新增 `J/perf/DragonSoulSnapshot.java`。只接受两边都匹配 `DSItems.DRAGON_SOUL` 且同量的非空栈。任一方缺少 `DSDataComponents.DRAGON_SOUL.get()` 对应的值、龙状态为空或已共享时直接跳过。对候选严格比较完整 `getComponents()`，复制旧快照，在副本上仅替换龙魂值。前置筛选未通过时不做深比较，严格不等时不创建副本。保留所有其他组件，禁止解析皮肤结构或缓存玩家状态。
- [ ] 运行 `.\gradlew.bat test --tests "com.zonlong.beloong.perf.DragonSoulSnapshotTest" --rerun-tasks --no-build-cache`，保留预期失败和通过记录。接入后在隔离服分别断言旧快照、其共享持有者以及服务端原栈未被改写。

### T4　逐条接入菜单并验证加载

- [ ] 新增 `J/mixin/minecraft/DragonSoulMenuSnapshotMixin.java`，在 [beloong.mixins.json](../../src/main/resources/beloong.mixins.json#L26) 的公共 `mixins` 注册一次。三个非取消式 `@Inject` 使用 `RETURN`、完整描述符和 `CallbackInfo`，按约定显式 `remap = false`，保留 `defaultRequire = 1`，不包装或替换原比较。

| 方法 | 当前值 | 唯一写回位置 | 单独证明命中的用例 |
|---|---|---|---|
| `triggerSlotListeners` | 传入的 `stack` | `lastSlots[i]` | P4 的独立监听对照 |
| `synchronizeSlotToRemote` | 传入的 `stack` | `remoteSlots[i]` | P1、P5 |
| `synchronizeCarriedToRemote` | `getCarried()` | `remoteCarried` | P7 |

- [ ] 前两处描述符为 `(ILnet/minecraft/world/item/ItemStack;Ljava/util/function/Supplier;)V`，第三处为 `()V`。不主动求值原 `Supplier`。先用 `FMLEnvironment.dist.isDedicatedServer()` 排除客户端和内置服，再排除抑制、越界、空栈与无关物品。只对候选取 `ServerLifecycleHooks.getCurrentServer()`，服务器为空或 `isSameThread()` 为假时跳过。组件注册完成后按需取值。
- [ ] 写回前确认槽位或光标仍指向当前栈、目标快照仍是刚读到的对象、组件引用未变且未进入抑制。重入使状态失效就丢弃候选。禁止对真实背包、其他快照、监听器接收的旧栈写入，禁止主动发包及改变 `stateId`。
- [ ] 构建 B 并运行 `.\gradlew.bat runClient`。查 `run/logs/debug.log` 和隔离服 `logs/debug.log` 中 `Mixing …DragonSoulMenuSnapshotMixin… into …AbstractContainerMenu`。用 `javap -p -c -l` 复查导出类三个回调各在对应正常出口、原比较和 GeckoLib 包装仍在。核对客户端菜单与单人内置服确实经过调用，替换数均为 0。加载成功与实际执行分别留证。

## 三、独立服自动化测试

### T5　重现并消除稳定状态的深比较

T2 的驱动脚本计划提供以下入口，当前尚未实现。每组的 `core.jar`、样本和环境清单放在 `build/dragon-soul-sync/` 对应组目录，测试服从相同只读模板复制。每轮按用例输出 `results.jsonl` 和服务器日志，汇总脚本逐项比较 T5、T6 的预期与实际值。缺少样本、加载失败、超时、缺行、计数不符或断言失败均以非零码退出。

```powershell
python -B src/test/python/check_dragon_soul_sync.py --groups R A --rounds 2 --ticks 300
python -B src/test/python/check_dragon_soul_sync.py --groups A B --rounds 2 --ticks 300
```

1. **分段计数。** 单列操作期、随后一次 `ServerPlayer.tick()` 和再往后的 300 次连续调用。操作本身可能已经调用 `broadcastChanges()`，首轮修复也要记录。观察窗只统计目标玩家当前菜单，排除测试断言自行比较、打印和编解码。这里的 300 次调用不代表 300 个完整世界 tick。
2. **按路径计数。** 按监听、远端、光标记录检查次数、引用分离、`DragonSoulData.equals` 入口、严格复核、复制、写回、`slotChanged`、发包请求及 `stateId`。按容器 ID 区分普通槽位、光标 `-1`、玩家背包纠正 `-2`，另计全量包。每个实际打开的菜单都装监听器。首次 `set` 也可能与默认值比较，不能把它误计为稳定期深比较。
3. **判据。** B 在稳定期的目标比较、严格复核、副本创建和写回均为 0。P0～P6 的槽位通知、单槽和全量发包请求均为 0，其他用例不得增加监听或发包。对已分离的等值样本，证明各目标位置首次修复后与当前栈对象不同、龙魂引用相同。每个目标从分离到再次发生真实变化前，最多修复一次。两轮逐项通过，禁止用平均值掩盖偶发失败。

| 编号 | 操作及先决条件 | R 既有记录，A 需复测 | B 稳定期目标 |
|---|---|---:|---:|
| P0 | 初次携带完整塑像，两个快照均共享 | 0 | 0 |
| P1 | 生存模式拿起、原槽放回、关闭背包 | 300，远端 | 0 |
| P2 | 接 P1 打开普通箱子，不移物品再关闭 | 0 | 0 |
| P3 | 创造模式向同槽写入独立解码的等值塑像 | 600，监听和远端各 300 | 0 |
| P4 | 接 P3 调用一次 `broadcastFullState()` | 300，监听 | 0 |
| P5 | 生存模式把塑像移入普通箱子，保持开启 | 300，箱子远端 | 0 |
| P6 | 接 P5 关箱，确认物品仍在箱内 | 0 | 0 |
| P7 | 拿起塑像停在光标上，保持菜单开启 | 新增，先证实光标引用分离 | 0 |
| P8 | 数字键换位、Shift 转移、重载相同背包，分别测量 | 新增，记录实际分支 | 0 |
| P9 | 1、2、4 个槽各放一件，两套快照均独立 | 每 tick 预计 2、4、8 次，先实测 | 0 |
| P10 | 普通物品满箱、空塑像、无组件、仅旧格式 | 新增，对照组实测 | 优化逻辑不做深比较、不复制 |

P4 另做独立对照。先保持原监听快照，将实际槽位换成等值异引用的物品，不经过增量广播，直接调用 `sendAllDataToRemote()` 只刷新远端。确认进入下一次检查前仅 `lastSlots` 分离，B 应只修复该项。这样能排除 P3 已修好两份快照导致 P4 空跑。P7 若自然点击已恢复共享，再用独立解码的光标快照验证该入口，标注为构造场景。

### T6　验证同步正确性与可变数据边界

每行使用相同初态分别运行 A、B。比较真实槽位、光标、持有者、物品总数、完整组件内容、监听顺序、包类型与目标槽、包内物品及状态号变化。对照数据在动作前后独立序列化保存，禁止仅用浅拷贝留证。真实更新后再检查一次稳定期。

| 编号 | 测试动作 | 通过条件 |
|---|---|---|
| C1 | 每次只改皮肤某一层、一个技能、缩放、名字、模型或额外组件。另测移除组件、取走整件和不同物品 | 分别以独立新值写入，原流程应有的通知与发包均保留。物品上限为 1，数量差异另在内存夹具中测，不向服务端发送非法堆叠 |
| C2 | 仅改变 GeckoLib 动画 ID，分别测监听、远端和光标。再让 ID 相同但龙魂不同 | 严格不等不合并，保留各路径原有行为。光标不强求和槽位产生同样的包 |
| C3 | 旧快照同时被两张表和监听器持有。只给一条路径制造修复机会，之后替换实际栈的组件 | 未选中的表及外部持有者不被改写，随后真实变化可见。客户端预测值始终不能反写背包 |
| C4 | 抑制、恢复、错误的点击状态号、客户端预测与服务端不符、全量纠正、开关箱转移 | 抑制期间三个入口零写回，原生监听仍按 A 执行。恢复后收敛，纠正包、槽位和状态号与 A 对齐 |
| C5 | 监听器重入并换栈、换快照或开启抑制。虚拟槽位每读产生新栈。另用隔离夹具检查越界、无服务器和非主线程 | 失效候选不覆盖新状态，无额外递归、越界或异步世界访问。动态容器单列耗时，不反复构造废弃副本 |
| N1 | 分别走原生存入、交换、取回、放置取回及旧 `CUSTOM_DATA` 迁移。补测旧键与新组件并存、空 `dragonData` | 记录组件替换、移除和旧键处理顺序，按 A 比较结果。空状态和纯旧格式跳过优化，迁移后有效组件可受益 |
| N2 | 人为反例。分别从原本共享和独立等值快照出发，待稳定后绕过 `set`，只改已挂载的龙状态或技能内层标签 | 用独立存证证明数值已变。分别记录 A、B 两条槽位路径和光标是否看见变化。共享可能使原本可观察的差异消失，必须披露该差异，不将其登记为正常同步通过 |
| N3 | 复查实际附属、脚本、通用物品编辑和旧档读取，尝试经真实操作触发 N2。用替换组件完成相同改动作为正例 | 正例必须正常同步。若实际路径出现新增漏报，立即停发，定位写入者并修复或可靠排除后重跑全部相关项 |

### T7　测量整体开销

- [ ] 计数实验结束后去掉探针，A、B 在同机、同世界副本、同客户端视角和人数下交替运行。分别采样普通满箱、已共享、P1、P3、P7 和多件塑像。P9 精确引用组合及需要夹具的动态槽位另做受控计时。固定预热与采样时长，各至少两轮，记录 GC、区块加载和自动保存干扰。
- [ ] 比较同场景 spark 的两个槽位分支、光标、完整 `broadcastChanges`、新辅助类及服务器 MSPT，另采客户端帧时间。报告中位数与高分位数、采样时长和原始记录位置。受控计时可另做预热后 9 批 `broadcastChanges()` 取中位数。不得由采样占比推算 FPS。
- [ ] 重负载场景必须有整段耗时改善。若只见比较次数下降而整体开销未减，或普通物品与已共享组出现超出对照波动的可重复退化，暂停发布并复测原因。历史线上采样不作为本机节省毫秒数的承诺。

## 四、旧客户端实机验收

### T8　未更新的 1.4.1 客户端连接独立服

使用未加探针的发行客户端，核对核心及模组清单前后相同。R、B 分别从相同存档副本启动。每项留客户端画面、对应时间段的双方日志和服务端物品核对结果。进程内连接只能证明发包请求，不能替代下列联机验收。

测试服可用 `/give @s dragonsurvival:dragon_soul 1` 获得空塑像。主手选中存入后的塑像，用 `/data get entity @s SelectedItem.id` 和 `/data get entity @s SelectedItem.components."dragonsurvival:dragon_soul".scale` 抽查物品与缩放。需要权限时从控制台指定测试玩家，龙宫保护场景保持玩家无绕过权限。完整数据用隔离档副本比对，避免把皮肤全文写入聊天。

| 编号 | 玩家操作 | 验收判据 |
|---|---|---|
| M1 | 原客户端登录、进世界、开关背包和箱子、切维度、退出重登 | 无握手、注册表、载荷或解码错误，物品和界面与服务端一致 |
| M2 | 在旧档拿起已有塑像、长时间持于光标、原槽放回、数字键和 Shift 转移，换名后关箱重开 | 光标和各槽均正确，无错槽、吞物、复制或重登才恢复的显示 |
| M3 | 用两种可区分的皮肤和技能组合，依次存入、交换、取出。等待正常冷却后再操作 | 物种、预设、图层、技能、缩放、名称和模型按对照恢复，其他形态皮肤保留。重启后重读一致 |
| M4 | 生存模式启用塑像放置，主副手分别在龙宫潜行右键尝试放置，再到允许区域放置并回收 | 龙宫内无方块，原物品立即可见，原有纠正包保留。允许区域的塑像显示正常，回收后只有一件且数据完整 |
| M5 | 两个旧客户端交换塑像并同时查看同一箱子，随后死亡重生、切维度、重登 | 双方看到同一库存，最终归属及掉落符合对照和当前规则，无串用另一玩家的龙魂或残留光标 |
| M6 | 从序章 `soul_use` 前的测试档开始，先只持有他人塑像，再本人真实存入以太龙 | 单纯持有不推进。本人转为人类且背包保留存有以太龙的塑像后，进入 `soul_change`，自动播放龙魂异变对话，后续 `alarm`、撤离正常且仅触发一次 |

## 五、交付与回滚

### T9　发布前检查

- [ ] 将 `jar tf build/libs/beloong-1.1.9.jar`、解包后的 Mixin 清单、模组清单及网络注册与 A 逐项比较。正式改动只含两个实现类及公共 Mixin 登记，核对构建生成的元数据。不得带入测试类、探针、样本或临时配置。还原临时启动参数，用同一哈希的干净 B 再做 M1。
- [ ] 分别记录构建、JUnit、客户端加载与单人、发行服加载、自动化、性能、真实旧客户端和回滚演练的时间、命令、退出码、警告增量、结果与证据路径。缺证项保留待验收，禁止从构建通过推断兼容。
- [ ] 在隔离服先做一次 B → R 回滚演练。用 B 存入并移动塑像，存档停服，仅换回 R 的核心。用同一旧客户端重登，验证原物品和 B 写入的物品均可读取、取回与再次存入，无须重建存档。
- [ ] 授权上线时，先记录目标服实际核心哈希，备份原件并停服，只换核心，启动后复核版本、哈希和旧客户端登录。若拒连、错槽、漏报、重复发包、丢失、复制或明显退化，立即停服隔离现场，换回该服原 JAR，重启复验 M1、M2 和故障场景。无需格式迁移。若已有物品异常，换回 JAR 不会自动恢复损失，另核对备份和玩家数据。

| 待回填项目 | 状态 | 必留证据 |
|---|---|---|
| T1～T2 复现与写入路径 | 待执行 | R、A 清单与哈希，两轮基线，归零断言在 A 的预期失败 |
| T3～T4 构建与加载 | 待执行 | 测试报告、B 哈希、三个注入点、客户端与内置服零写回 |
| T5～T6 自动化 | 待执行 | 逐轮逐项统计、真实变化对照、N2 反例和 N3 结论 |
| T7 性能 | 待执行 | 同场景 spark、整段耗时、MSPT 与帧时间 |
| T8 旧客户端 | 待验收 | M1～M6 双方日志、画面和数据核对 |
| T9 发布与回滚 | 未部署 | 产物差异、回滚演练及实际部署记录 |

## 六、复核位置与升级检查

- **核心与实例。** [版本](../../gradle.properties#L12)、[依赖声明](../../src/main/templates/META-INF/neoforge.mods.toml#L128)、[龙宫纠正包](../../src/main/java/com/zonlong/beloong/compat/ftbchunks/LoongPalaceProtectionHandler.java#L330)、[使用完成](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java#L338)、[以太龙判定](../../src/main/java/com/zonlong/beloong/npcstory/PrologueExit.java#L23)、[推进条件](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L278)、[发行服序章](../../../BeLoong-Server/kubejs/data/beloong/beloong/npc_script/prologue.json#L954)及[隔离排查原始口径](../../../BeLoong-Server/docs/1.4.1-龙魂塑像物品栏性能排查.md)。
- **原版与 NeoForge。** 以 `build/review-src/neoforge-21.1.236/net/minecraft/` 为根。查 `world/inventory/AbstractContainerMenu.java:46–63,137–154,173–207,216–278,776–808`、`server/level/ServerPlayer.java:239–255,518,1242`、`server/network/ServerGamePacketListenerImpl.java:1701–1733,1780–1805`、`world/item/ItemStack.java:228,351,570–578,605–610,632–637` 和 `core/component/PatchedDataComponentMap.java:66–78,129–134,211–226`。升级重查变换后的字段、方法签名、抑制、转移与写时复制。
- **龙之生存。** 以 `D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/` 为根。查 `registry/DSItems.java:395`、`registry/data_components/DSDataComponents.java:23`、`registry/data_components/DragonSoulData.java:9–30`、`common/items/DragonSoulItem.java:106–118,142–207,314–324`、`common/capability/DragonStateHandler.java:701–704,802–804`、`registry/attachments/MagicData.java:671–721`、`server/tileentity/DragonSoulBlockEntity.java:48–80`。升级须在实际 JAR 重查可变标签与注册语义。
- **发行字节码。** `../BeLoong-Server/mods/` 下 DragonSurvival 2.0.78、GeckoLib 4.9.6 的 SHA-256 分别与开发 Maven 缓存一致。复核 `software.bernie.geckolib.mixin.common.AbstractContainerMenuMixin` 的 `forceGeckolibSlotChange`、`forceGeckolibIdSync` 及 `ItemStackMixin` 的 `skipGeckolibIdOnCompare`。本次对照了旧隔离服 `dump/AbstractContainerMenu.class`，实施时须重新导出候选实际加载的类。

