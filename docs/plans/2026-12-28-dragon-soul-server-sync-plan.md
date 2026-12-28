# 龙魂塑像物品栏同步优化实施与验收计划

2026-12-28 · 现行 rev 2 · 化龙 1.4.1 热修复 · 化龙核心 `master` / `780b23c`，代码基线 `8963aa9`。对应[设计 rev 2](2026-12-28-dragon-soul-server-sync-design.md)。下文保留验收要求，实测见[第七节](#七修订-rev-2)。未部署正式服。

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

- [x] 核对 `git status -sb`、`git rev-parse HEAD` 和设计稿。用 `Get-FileHash -Algorithm SHA256` 记录下表各组核心、龙之生存、GeckoLib 及测试样本。固定 Java 21、Minecraft 1.21.1、发行 NeoForge 21.1.268、模组清单、脚本、堆、CPU、世界副本和操作顺序。每次只加载一份核心。

| 组别 | 来源 | 用途 |
|---|---|---|
| R 发行组 | 未改动的 1.4.1 客户端和配套服务端 | 重现用户环境，旧客户端先连 R 再连 B |
| A 源码对照组 | 改代码前从 `8963aa9` 重新构建并单独保存 | 与 B 做单变量对照，隔离已有热修复 |
| B 候选组 | 在 A 上只加入下文三处正式改动后全新构建 | 自动化、实机、回滚演练使用同一产物 |

- [x] A 和 B 分别执行 `.\gradlew.bat build --rerun-tasks --no-build-cache`。按组保留产物和日志，构建失败不得取用旧 JAR。开发依赖沿用 [CurseMaven 坐标](../../build.gradle#L144)，不将发行包的 JAR 加入 Gradle 依赖。
- [x] 对部署清单增量复查龙魂组件读取、旧数据迁移、物品编辑、附属与脚本，包括 `getHandlerData`、`dragonData`、`abilityData` 返回值的后续写入。记录调用方、是否仍挂载、是否替换组件、哪个快照可观察变化。有实际原地写入且无法安全排除时先停下，单独处理该路径。

### T2　先在未修复版本上复现

- [x] 在 `src/test/dragon_soul/` 放隔离测试用的 `Agent.java`、`Hook.java`、`Probe.java`，由 `src/test/python/check_dragon_soul_sync.py` 驱动。探针单独编译，复用 Gradle 解析的测试类路径。只在隔离 JVM 加载 Java agent，计数时不改方法返回值和控制流。输出到 `build/dragon-soul-sync/`。不把计数器、命令、测试数据或调试开关写进主模组。
- [x] 只读参考旧实验的 `%TEMP%\bl-141-soul-lab-27dec\Probe.java` 第 76～93、167～214 行和 `console.txt` 第 1383～1421 行。重新建隔离副本，绑定 `127.0.0.1` 与空闲端口。旧临时目录缺失时，使用测试档中存入以太龙的完整塑像导出物品副本，记录样本特征。不要提交玩家 NBT。
- [x] 在独立服主线程创建测试玩家和进程内连接，用 `ItemStack.OPTIONAL_STREAM_CODEC` 往返物品，用各自的 `STREAM_CODEC` 往返点击包和创造写槽包并交给原处理方法。初始断言普通复制共享组件、编解码后内容严格相等且引用分离。旧样本的物品流长度为 161,766 字节，仅作样本核对。
- [x] 先以非等值物品证明监听、单槽、光标、全量计数器均能捕获正例。R、A 各跑两轮，确认 T5 中已有基线。再把候选的归零断言用于 A，P1、P3、P4、P5 必须因非零比较次数失败。若对照未复现，检查样本、引用关系、菜单和探针，禁止把全零直接判成通过。

### T3　实现无状态快照处理并先测后接入

- [x] 先写 `src/test/java/com/zonlong/beloong/perf/DragonSoulSnapshotTest.java`。用独立的两组嵌套标签覆盖缺失、空龙状态、同引用、等值异引用及只改变皮肤、技能、缩放之一的情形。断言同引用跳过，等值异引用需进入严格核对，不根据引用不同判成内容不同。避免在普通 JUnit 中强行加载尚未注册的 DS 物品。真实注册、组件表和写时复制由隔离服断言。
- [x] 新增 `J/perf/DragonSoulSnapshot.java`。只接受两边都匹配 `DSItems.DRAGON_SOUL` 且同量的非空栈。任一方缺少 `DSDataComponents.DRAGON_SOUL.get()` 对应的值、龙状态为空或已共享时直接跳过。对候选严格比较完整 `getComponents()`，复制旧快照，在副本上仅替换龙魂值。前置筛选未通过时不做深比较，严格不等时不创建副本。保留所有其他组件，禁止解析皮肤结构或缓存玩家状态。
- [x] 运行 `.\gradlew.bat test --tests "com.zonlong.beloong.perf.DragonSoulSnapshotTest" --rerun-tasks --no-build-cache`，保留预期失败和通过记录。接入后在隔离服分别断言旧快照、其共享持有者以及服务端原栈未被改写。

### T4　逐条接入菜单并验证加载

- [x] 新增 `J/mixin/minecraft/DragonSoulMenuSnapshotMixin.java`，在 [beloong.mixins.json](../../src/main/resources/beloong.mixins.json#L26) 的公共 `mixins` 注册一次。三个非取消式 `@Inject` 使用 `RETURN`、完整描述符和 `CallbackInfo`，按约定显式 `remap = false`，保留 `defaultRequire = 1`，不包装或替换原比较。

| 方法 | 当前值 | 唯一写回位置 | 单独证明命中的用例 |
|---|---|---|---|
| `triggerSlotListeners` | 传入的 `stack` | `lastSlots[i]` | P4 的独立监听对照 |
| `synchronizeSlotToRemote` | 传入的 `stack` | `remoteSlots[i]` | P1、P5 |
| `synchronizeCarriedToRemote` | `getCarried()` | `remoteCarried` | P7 |

- [x] 前两处描述符为 `(ILnet/minecraft/world/item/ItemStack;Ljava/util/function/Supplier;)V`，第三处为 `()V`。不主动求值原 `Supplier`。先用 `FMLEnvironment.dist.isDedicatedServer()` 排除客户端和内置服，再排除抑制、越界、空栈与无关物品。只对候选取 `ServerLifecycleHooks.getCurrentServer()`，服务器为空或 `isSameThread()` 为假时跳过。组件注册完成后按需取值。
- [x] 写回前确认槽位或光标仍指向当前栈、目标快照仍是刚读到的对象、组件引用未变且未进入抑制。重入使状态失效就丢弃候选。禁止对真实背包、其他快照、监听器接收的旧栈写入，禁止主动发包及改变 `stateId`。
- [x] 构建 B 并运行 `.\gradlew.bat runClient`。查 `run/logs/debug.log` 和隔离服 `logs/debug.log` 中 `Mixing …DragonSoulMenuSnapshotMixin… into …AbstractContainerMenu`。用 `javap -p -c -l` 复查导出类三个回调各在对应正常出口、原比较和 GeckoLib 包装仍在。核对客户端菜单与单人内置服确实经过调用，替换数均为 0。加载成功与实际执行分别留证。

## 三、独立服自动化测试

### T5　重现并消除稳定状态的深比较

T2 的驱动脚本已提供以下入口。每组的 `core.jar`、样本和环境清单放在 `build/dragon-soul-sync/` 对应组目录，测试服从相同只读模板复制。每轮按用例输出 `results.jsonl` 和服务器日志，汇总脚本逐项比较 T5、T6 的预期与实际值。缺少样本、加载失败、超时、缺行、计数不符或断言失败均以非零码退出。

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

- [x] 计数实验结束后去掉探针，A、B 在同机、同世界副本、同客户端视角和人数下交替运行。分别采样普通满箱、已共享、P1、P3、P7 和多件塑像。P9 精确引用组合及需要夹具的动态槽位另做受控计时。固定预热与采样时长，各至少两轮，记录 GC、区块加载和自动保存干扰。
- [x] 比较同场景 spark 的两个槽位分支、光标、完整 `broadcastChanges`、新辅助类及服务器 MSPT，另采客户端帧时间。报告中位数与高分位数、采样时长和原始记录位置。受控计时可另做预热后 9 批 `broadcastChanges()` 取中位数。不得由采样占比推算 FPS。
- [x] 重负载场景必须有整段耗时改善。若只见比较次数下降而整体开销未减，或普通物品与已共享组出现超出对照波动的可重复退化，暂停发布并复测原因。历史线上采样不作为本机节省毫秒数的承诺。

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

- [x] 将 `jar tf build/libs/beloong-1.1.9.jar`、解包后的 Mixin 清单、模组清单及网络注册与 A 逐项比较。正式改动只含两个实现类及公共 Mixin 登记，核对构建生成的元数据。不得带入测试类、探针、样本或临时配置。还原临时启动参数，用同一哈希的干净 B 再做 M1。
- [x] 分别记录构建、JUnit、客户端加载与单人、发行服加载、自动化、性能、真实旧客户端和回滚演练的时间、命令、退出码、警告增量、结果与证据路径。缺证项保留待验收，禁止从构建通过推断兼容。
- [x] 在隔离服先做一次 B → R 回滚演练。用 B 存入并移动塑像，存档停服，仅换回 R 的核心。用同一旧客户端重登，验证原物品和 B 写入的物品均可读取、取回与再次存入，无须重建存档。
- [ ] 授权上线时，先记录目标服实际核心哈希，备份原件并停服，只换核心，启动后复核版本、哈希和旧客户端登录。若拒连、错槽、漏报、重复发包、丢失、复制或明显退化，立即停服隔离现场，换回该服原 JAR，重启复验 M1、M2 和故障场景。无需格式迁移。若已有物品异常，换回 JAR 不会自动恢复损失，另核对备份和玩家数据。

| 验收项目 | 状态 | 必留证据 |
|---|---|---|
| T1～T2 复现与写入路径 | 已复现，见 N2 边界 | R、A 清单与哈希，两轮基线，归零断言在 A 的预期失败 |
| T3～T4 构建与加载 | 通过 | 测试报告、B 哈希、三个注入点、客户端与内置服零写回 |
| T5～T6 自动化 | 通过，含停服检查 | 逐轮逐项统计、真实变化对照、N2 反例和 N3 结论 |
| T7 性能 | 已量测，见分项成本 | 同场景 spark、整段耗时、MSPT 与帧时间 |
| T8 旧客户端 | 已联机，见 M1～M6 范围 | M1～M6 双方日志、画面和数据核对 |
| T9 发布与回滚 | 回滚通过，未上线 | 产物差异、回滚演练及实际部署记录 |

## 六、复核位置与升级检查

- **核心与实例。** [版本](../../gradle.properties#L12)、[依赖声明](../../src/main/templates/META-INF/neoforge.mods.toml#L128)、[龙宫纠正包](../../src/main/java/com/zonlong/beloong/compat/ftbchunks/LoongPalaceProtectionHandler.java#L330)、[使用完成](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java#L338)、[以太龙判定](../../src/main/java/com/zonlong/beloong/npcstory/PrologueExit.java#L23)、[推进条件](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L278)、[发行服序章](../../../BeLoong-Server/kubejs/data/beloong/beloong/npc_script/prologue.json#L954)及[隔离排查原始口径](../../../BeLoong-Server/docs/1.4.1-龙魂塑像物品栏性能排查.md)。
- **原版与 NeoForge。** 以 `build/review-src/neoforge-21.1.236/net/minecraft/` 为根。查 `world/inventory/AbstractContainerMenu.java:46–63,137–154,173–207,216–278,776–808`、`server/level/ServerPlayer.java:239–255,518,1242`、`server/network/ServerGamePacketListenerImpl.java:1701–1733,1780–1805`、`world/item/ItemStack.java:228,351,570–578,605–610,632–637` 和 `core/component/PatchedDataComponentMap.java:66–78,129–134,211–226`。升级重查变换后的字段、方法签名、抑制、转移与写时复制。
- **龙之生存。** 以 `D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/` 为根。查 `registry/DSItems.java:395`、`registry/data_components/DSDataComponents.java:23`、`registry/data_components/DragonSoulData.java:9–30`、`common/items/DragonSoulItem.java:106–118,142–207,314–324`、`common/capability/DragonStateHandler.java:701–704,802–804`、`registry/attachments/MagicData.java:671–721`、`server/tileentity/DragonSoulBlockEntity.java:48–80`。升级须在实际 JAR 重查可变标签与注册语义。
- **发行字节码。** `../BeLoong-Server/mods/` 下 DragonSurvival 2.0.78、GeckoLib 4.9.6 的 SHA-256 分别与开发 Maven 缓存一致。复核 `software.bernie.geckolib.mixin.common.AbstractContainerMenuMixin` 的 `forceGeckolibSlotChange`、`forceGeckolibIdSync` 及 `ItemStackMixin` 的 `skipGeckolibIdOnCompare`。本次对照了旧隔离服 `dump/AbstractContainerMenu.class`，并重新导出候选实际加载的类。

## 七、修订 rev 2

2026-12-28，用户批准实施并裁定 N2 的边界。以下结果取代 rev 1 的待执行状态。所有时间为本机 UTC+8。对照结果仅适用于以下样本与配置。没有向正式服务器或玩家实例写入文件。

### 样本和复跑方式

使用项目 wrapper、Java 21.0.11、Python 3.11 或更高版本、已缓存的远程 Maven 依赖。以 `build/dragon-soul-sync/` 为实验根目录，以下路径均相对此处。原始记录保留在本机，清理 build 前另存所需记录。玩家数据、临时启动配置和 spark 原文件不入库。

| 对象 | SHA-256 |
|---|---|
| R · 懒人包和独立服原核心 | `603705C53BE0CDDA5E1E42D44B45CB69D05EBE86B6EE54BFB0C85C97B3585B62` |
| A · 实施前重建 | `DE873562AFA83A66CE8BB2A1218974AE9D4B1EE575D38FE8422FCD4A1237218D` |
| B · 候选与最终重建 | `223EAE5A04962F24BB5FF22B36BAD97B77D267AD397EFF0AF9824553AC88724E` |
| 龙之生存 2.0.78 | `D9BDB47497AD20D8E2EDA80ED502D6DFBFA61F29F8F297310E51B2CCFF351C3D` |
| GeckoLib 4.9.6 | `F1D8BB6BEB736D566E1EF5F9CF53FFE32D820668C79CA4599C856C61F4AED9EE` |
| 完整塑像 `soul.nbt` | `54B477F789083635382B85658733ABF23CF6B028CA11FEC94CF5AD3B6F99843C` |

1. 将三份产物各自存成 `R/core.jar`、`A/core.jar` 和 `B/core.jar`。从隔离玩家档的 Inventory 导出完整以太龙塑像为未压缩根 CompoundTag，保留 id、count、components。此处使用原排查样本，含 17 套预设、94 个阶段，物品流 161,766 字节。将相同的停服测试世界放在 `world/`。脚本会复制相邻发行服运行目录和已接受的 EULA，仅绑定回环地址。
2. 在项目根目录按下列命令运行。[控制器](../../src/test/python/check_dragon_soul_sync.py)负责隔离、比较清单和轨迹。[计数钩子](../../src/test/dragon_soul/Agent.java)、[桥接](../../src/test/dragon_soul/Hook.java)和[用例](../../src/test/dragon_soul/Probe.java)仅在实验 JVM 加载。性能模式没有菜单、比较或辅助方法计数钩子。计时器用每服 1～5 GiB 堆、G1、6 个逻辑处理器。每次输出到组内带时间戳的新目录，保存 manifest.json、console.log、gc.log、results.jsonl 和实际变换类。

```powershell
.\gradlew.bat build --rerun-tasks --no-build-cache --offline
python -B src/test/python/check_dragon_soul_sync.py --groups A B --rounds 2 --ticks 300
python -B src/test/python/check_dragon_soul_sync.py --groups A B B A --mode bench --rounds 1
python -B src/test/python/check_dragon_soul_sync.py --groups A B --mode profile --rounds 2
```

### 构建与定位

- 11:35 前后 A 构建 26 s，退出 0，原 60 项通过。11:37～11:39 R 和 A 在各自副本重新运行原实验，退出均为 0，见 `{R,A}/repro.log`。复制共享、网络往返严格等值且分离。两轮重复深比较期间无发包和监听。A 的 P1、P3、P4、P5 对归零要求全部失败。
- 11:37～11:38 用上面的构建选项执行 `test --tests "com.zonlong.beloong.perf.DragonSoulSnapshotTest"`，缺实现时退出 1，补齐后退出 0，见 red.log、green.log。11:39 首次 B 构建 22 s。12:40:36～12:41:11 去掉临时初始化脚本重建，退出均为 0，见 B/build.log 和 final-build.log。[JUnit 报告](../../build/reports/tests/test/index.html)共 17 套、62 项，0 失败、0 跳过。编译警告 0，保留已有弃用提示。测试输出含 4 条非法音效负例警告及终端功能提示。
- 11:40～11:45 用 `.\gradlew.bat -I build/dragon-soul-sync/dev.gradle runClient --offline` 隔离运行两次。临时脚本仅给开发启动补齐 Maven FTB Library 2101.1.30 和 Teams 2101.1.9，单人验证另加测试入口。第一次到启动检查页，第二次进入单人世界。dev.log 留有 Render thread 和 Server thread 两条 SIDE_PASS，构造等值异引用菜单，均零写回，两次退出均为 0。dev/logs/debug.log 与 B 发行服调试日志有实际混入记录。用 `javap -p -c -l` 检查导出的 AbstractContainerMenu.class，原比较、两个 GeckoLib 包装和三个对应出口均在。未出现本次注入或 @Final 警告。
- `jar tf build/libs/beloong-1.1.9.jar` 和逐条解包比较，A 1,137 项，B 1,139 项。仅新增 DragonSoulMenuSnapshotMixin、DragonSoulSnapshot 两个类，既有条目仅 beloong.mixins.json 增加一条登记。模组元数据、版本、注册和网络代码逐字节相同。无临时探针、测试、NBT 或配置进入正式包。

### 自动化结果

12:52:32～12:56:35，控制器退出 0。见 count-final.log、A/count-20261228-125242、B/count-20261228-125429。两边各 90 条记录，2 轮各 45 条。每次操作先区分动作与首 tick，再单独取 300 次玩家 tick。普通背包两条槽位分支各访问 13,800 次，箱子各 18,900 次，光标均 300 次。下表是**每轮进入 DragonSoulData.equals 的次数**，两轮相同。进入方法并不一定遍历完整标签。

| 场景 | A | B |
|---|---:|---:|
| P0、P2、P6、P10 满箱、空塑像及旧格式 | 均 0 | 均 0 |
| P1 放回关闭、P5 开箱持有、P7 光标 | 各 300 | 0 |
| P3 创造写槽 | 600 | 0 |
| P4 全量广播、P4-alone 独立监听 | 各 300 | 0 |
| P8 数字键、Shift、重读相同背包 | 300 / 300 / 600 | 0 / 0 / 0 |
| P9 双快照分离 1 / 2 / 4 件 | 600 / 1,200 / 2,400 | 0 / 0 / 0 |

- 13:08:07～13:10:46 补齐停服检查后，以 `--groups B A --rounds 2 --ticks 300` 反向复跑。两组各 90 条记录，正常轨迹再次一致，退出 0。见 count-stop.log、B/count-20261228-130818 和 A/count-20261228-130927。B 于 13:09:26 输出 `SOUL_NO_SERVER_PASS`。测试夹具编译提示使用已弃用接口。
- B 在 P9 四件的首 tick 中，两条分支各有 12 次 equals 入口、4 次写回。稳定期严格比较、额外副本、修复写回、状态号增量、监听和同步包请求均为 0。光标由实际点击包产生分离。先用非等值物品校准监听、光标、单槽和全量事件计数。
- 对照通过游戏的物品和数据包编解码器，进程内连接记录实际发送请求。两轮 80 组 trace 一致，包含 40 组非空轨迹，比较顺序、容器、目标槽、物品序列化摘要和动作内状态号增量。另用完整组件相等和独立 NBT 存证核验关键值。C1～C5 覆盖真实差异、动画 ID、别名、抑制、错误预测、全量纠正、重入换栈、动态槽、越界和异线程。动画 ID 单独变化时保留槽位和光标原本不同的行为。C5 在 NeoForge 真正执行完 `ServerLifecycleHooks.handleServerStopped` 后确认服务器引用已清空，再次调用同一菜单判断，返回跳过。未在运行中强行改写全局服务器字段。
- N1 原生取出、交换、存入、方块实体组件往返、混合与纯旧键迁移及空数据通过。复核 193 个服务端 JAR 的清单和脚本，未发现对挂载中的龙魂标签直接写入的实际路径。历史 `CUSTOM_DATA` 清键不改已挂载的龙魂组件。
- **N2 为已确认风险。** 直接修改内部技能或皮肤，已共享时 A、B 均无通知。初始等值异引用时，A 触发 1 次监听和 2 次同步请求，B 全部为 0。这四项按轮记录在 notifications 字段，不计入正常同步通过数。N3 替换整个组件后两边均为 1 次监听和 2 次同步请求。不能据此排除新附属、反射或其他服务器脚本的风险。

### 服务器开销

11:49 在两个独立服进程中按场景预热，交替跑 A、B、B、A，见 A/bench-20261228-114527 和 B/bench-20261228-114806 的 results.jsonl。每轮每项预热一批后测 9 批，按总耗时除以循环次数。表中为 18 个批均值的中位数与 P95，单位 µs/次完整 `broadcastChanges()`。首次修复行使用两轮共 82 个单次计时。P95 使用最近秩，不能解释为每个 tick 的 P95。

| 场景 | A 中位数 / P95 | B 中位数 / P95 |
|---|---:|---:|
| P1 仅远端分离 | 380.132 / 439.257 | 1.591 / 1.936 |
| P7 仅光标分离 | 398.329 / 624.580 | 1.546 / 10.523 |
| 两条槽位路径分离 1 件 | 720.319 / 798.690 | 1.643 / 4.538 |
| 同上 2 件 | 1,775.721 / 2,046.028 | 1.772 / 1.964 |
| 同上 4 件 | 4,068.578 / 4,325.192 | 2.077 / 2.251 |
| 1 件首次分离后的第一轮 | 989.400 / 1,321.200 | 1,699.600 / 2,575.200 |
| 原本共享 1 件 | 1.690 / 4.989 | 1.607 / 1.908 |
| 普通石头满箱 | 2.663 / 3.560 | 2.931 / 6.729 |
| 空背包 | 1.369 / 1.581 | 1.552 / 4.120 |
| 动态槽位每次返回新物品栈 | 773.504 / 2,007.805 | 833.467 / 1,001.112 |

复跑命令每组重启 JVM，本次交替计时复用两个已启动的 JVM。每批循环数按耗时选取，P1、P7 为 A 160 与 B 12,000，双路径为 A 100/件数 与 B 12,000，已共享各 18,000，普通箱及空背包各 12,000，动态各 80。首次多约 710 µs，样本稳定后约再检查一次可抵消。普通满箱增加 0.268 µs，分轮中位数 A 2.935 / 2.600，B 2.901 / 2.935。空背包增加 0.183 µs。动态槽位两轮方向相反，没有证据表明提速。不能将所有物品场景概括为零成本。

**整服计时单独验证。** 11:50:49～11:55:10，profile.log，A/profile-20261228-115049、B/profile-20261228-115304。早期在 tickServer 入口执行工作负载，落在服务端计时开始之前，已废弃该批 MSPT。有效实验在 tickChildren 入口执行。每服一个进程内测试玩家，每个真实服务器 tick 调一次玩家 tick，四件塑像均有两条独立快照。此为放大负载，无外部玩家、网络传输或移动。预热约 6 s 后用 spark Java 采样器间隔 2 ms 采集两段，每段约 25 s、500 tick，原文件在各自 server/config/spark/。读取 Server thread 调用树的包含子调用时间，单位 ms/500 tick。父子项嵌套，不能累加。未采到不代表精确零次。

| spark 包含子调用时间 | A 第 1 / 2 段 | B 第 1 / 2 段 |
|---|---:|---:|
| AbstractContainerMenu.broadcastChanges | 3,064 / 2,968 | 14 / 34 |
| triggerSlotListeners | 1,468 / 1,526 | 4 / 14 |
| synchronizeSlotToRemote | 1,576 / 1,420 | 2 / 4 |
| synchronizeCarriedToRemote | 未采到 | 2 / 未采到 |
| DragonSoulData.equals | 3,018 / 2,918 | 均未采到 |
| DragonSoulSnapshot | 无此类 | isStatue 2 / candidate 6，后者含 soul 6 |

- 每轮第 320 tick 读取原生环形缓冲中最近 100 个完整 tick，见 results.jsonl 的 world-ticks。两轮合并 200 个样本，中位数由 **7.7414 降到 1.5671 ms**，P95 由 **9.8331 降到 3.2019 ms**。两轮单独的中位数和 P95 分别为 A 8.6512 / 10.1356、7.0437 / 8.1004，B 2.0064 / 3.5938、0.8290 / 1.6997。
- 各段后 spark tps 最近 10 s 的中位数和 P95 分别为 A 7.3 / 9.3、6.8 / 8.7，B 1.3 / 2.6、0.9 / 1.8 ms。A 首段后该窗口峰值 89.9 ms，gc.log 记录到一次 81.561 ms 的年轻代暂停。B 也有 62.523 ms 年轻代暂停。没有剔除环形缓冲中的异常值。停服时的显式 GC 不计入采样。窗口内未安排传送、探索或保存。完整整合包有区块与后台任务，结果只用于同机对照。
- 两次独立服进程均退出 0。profile 的 console.log 各 179 条 WARN 和 17 条 ERROR。客户端类 Camera、Minecraft 被 RuntimeDistCleaner 拒绝加载、旧战利品表、资源路径和 Curios 槽位等既有错误两组均出现。未发现本次注入失败或本次代码引起的新增警告。

### 旧客户端与回滚

使用本机 `D:/化龍懒人包/『化龍』懒人包-1.4.1.zip` 校验 227 个客户端模组的文件名和 SHA-256。旧核心均为 R。Java 21 + NeoForge 21.1.268，隔离数据目录和本地测试身份，使用原版启动参数 `--quickPlayMultiplayer 127.0.0.1:<端口>`。发行测试客户端和联机服均未加载 agent。通过独立测试窗口发送键鼠事件，用 F2 截图，控制台查询槽位并离线比较 NBT。测试用传送、测试平台、经验、放入样本、死亡及掉落物定位命令只作用于隔离世界。

- **环境差异。** 12:35 的本机开发实例副本连 R 时被拒，日志指向额外的 `记得删 polymorph-neoforge-1.1.0+1.21.1.jar` 的 8 个通道。12:37 换用懒人包解压目录成功连 R，该目录比 ZIP 多一个 async_chat_fix。之后使用与 ZIP 完全相同的 227 个模组做正式对照，未更改用户的实例。客户端存在既有资源、饮食和模型告警，B 与 R 均有以太龙测试模型缺失 MountingBone 的报错。无本次物品包编解码、注册表或通道异常。首次 B 主客户端 latest.log 为 439 WARN、67 ERROR，回滚为 437 WARN、68 ERROR，按日志来源新增的两条 WARN 属于龙之生存和 ModernUI 文本描边。两次操作时长和动作不同，不能将总数差归因于优化。
- **M1、M2。** 12:42 B 登录，龙宫内旧档一件完整塑像，长持光标后原槽放回，数字键切至第 2 格再回第 1 格。用铁砧在物品名末尾加 `-Trial`，Shift 入普通箱，关闭重开。客户端名称、槽位和服务端记录一致。旧客户端在 B 和回滚 R 都进过龙宫及主世界、背包与箱子。一次测试控制台传送未指明维度，提前触发主世界区块加载，回到龙宫复查仍在 soul_use，物品完整。该段未用作性能数据。
- **M3。** 用完整样本制作两套组合，青年以太龙 EYES.hue 分别约 0.098958 与 0.31415，经验技能 become_smaller 分别为 0 和 3 级。实际长按右键，等正常冷却，先取出再交换并存回。12:54 的 B 与 12:58 的 R 使用完全相同的输入物品，独立读档比较两件输出，龙状态、全部 17 套皮肤预设及渲染开关、技能、缩放、自定义名和模型组件逐项相等。另一个技能 fair_wind 的 1 级输入两边均变为 2 级，成长值 51 满足阈值 50。见 `../BeLoong-Server/kubejs/data/dragonsurvival/dragonsurvival/dragon_ability/fair_wind.json:30–44` 和龙之生存 `registry/dragon/ability/upgrade/DragonGrowthUpgrade.java:21–39`。成长及缩放会随游戏过程改变，比较同输入的两组结果。
- **M4。** 12:49～12:51，首次模拟按住 Shift 未维持潜行，废弃那次结果。第二客户端改用切换潜行并检查玩家包围盒。非管理员生存玩家在龙宫用两只手各试一次，画面都出现保护提示，物品立即可见，服务端分别读到槽 0 和 -106，目标为空气。在主世界正常放置，原物品消失，方块实体为 dragonsurvival:dragon_soul，显示以太龙。生存挖回恰好一件，仍有改名和缩放。龙宫原有双手纠正代码随 JAR 核验完全相同，未对无探针联机客户端另做逐包抓取。
- **M5。** 第二个本地身份使用已完成序章的测试档起点，背包置空，两端同时查看箱子。12:49:41 第二人取走第一人的改名塑像，第一人看到箱内清空。回收后再测试死亡与重生，keepInventory 为 false，死亡后检测到对应缩放的掉落物，重生后把该掉落物传送到身边自然拾取，再通过箱子还给第一人。保存的 afterpickup 与 before-swap 物品完整组件相等。未发现重复、残留光标或跨玩家串用。
- **M6。** 使用 R 真实开场生成的同一轮 NPC 和进度，将离线测试档起点设为 soul_use，未预置 stored。仅持有和取出他人以太龙均未推进。12:44:33 真实存入后角色转为人类，物品带龙魂，自动进入 soul_change，画面出现龙魂异变对话。12:44:55 alarm，12:45:04 evacuation，12:45:38 完成序章，12:45:40 done 并进入主世界。后续多次交换、重登均未重复触发。
- **T9。** 12:54:32 在 B 将新写入的塑像换到第六格，另放原始样本到第九格。停服复制整个运行目录，只替换核心为 R，12:57:10 原客户端重登。12:57:43 读档后完整 Inventory 与 B 停服时相等，含五件塑像。12:58 实测第六、第九格均能取出、再次存回，之后完成上述同输入对照。12:59:13 切回主世界，序章仍为 done。无需存档转换。原始 B 存档独立保留。未执行任何正式上线操作。

**B 重启复验。** 13:03:35 同一客户端登录 B 停服副本，13:03:51 再次保存。原 B、重启 B 和回滚 R 刚登录时的完整 Inventory 三方相等。13:04 重新打开背包和箱子，往返龙宫与主世界，序章仍为 done。客户端和服务器均正常保存退出，日志可见停机过程，最后一次复验未单独取回进程退出码。见 B/rejoin-20261228-130156/console.log 与 zip/game/logs/latest.log。两份旧客户端在实测后都与 ZIP 的 227 个模组哈希一致，四个联机服副本除核心外的 192 个模组也一致。

**客户端帧时间。** A、B 从相同 soul_use 存档副本开始，1 人、坐标 (0.5, 64, 0.5)、视角 (0°, 53°)，960×540、视距 4、60 帧上限，关闭垂直同步。拿起、等待、原槽放回、换位复原、关闭背包后用 F3+L 各录两段 10 s，读取 zip/game/debug/profiling/ 下压缩包的 client/metrics/ticking.csv。该指标包含 runTick 的整帧循环，见开发源码 `client/Minecraft.java:810–815` 和 `client/profiling/ClientMetricsSamplersProvider.java:24–29`。A 共 1,192 帧，中位数 / P95 为 16.6324 / 17.5024 ms。B 共 1,189 帧，为 16.6352 / 17.5849 ms。差异很小，限帧下不推断客户端提速。

**证据目录。** [验收摘要、原始计数、帧时间和 19 张实机截图](../../build/dragon-soul-sync/verification.zip)可单独留存，压缩包不含玩家存档和启动参数。 两个无探针客户端的截图分别在 zip/game/screenshots 和 peer/game/screenshots。首次 B、回滚和 A 的客户端日志在 zip/B-latest.log、zip/R-latest.log、zip/A-latest.log。服务端见 B/play-20261228-123950、R/rollback-20261228-125454、A/play-20261228-125700 的 console.log。启动与窗口驱动分别用本机实验目录内的 play.py、rollback.py、release.py、drive.py。启动参数仅用于测试副本。首次 B、回滚 R 和 A 的联机客户端及独立服退出码均为 0，第二位玩家的客户端退出码也为 0。运行结束后清理重复的发行库与模组副本，保留复跑命令、证据和必要测试输入。
