# 灵愈与斩杀隔离测试

只在一次性测试角色和世界运行。测试会改变角色、生命、经验相关状态、技能、传送位置和区块加载，包含死亡及重生用例。不要对正式实例使用。所有代理代码都在测试源集外单独编译，发布 JAR 不加载探针。

## 快速复核

从仓库根目录运行。第一条核对技能定义，无需游戏实例。第二条读取已经采集的证据，不启动游戏。

    .\gradlew.bat test --tests "*SkillBalanceTest" --offline
    python -B -X utf8 src/test/skill_balance/verify.py build/skill-lab

## 重新采集

测试根目录下放 `A.jar`（开发实例旧核心）和 `B.jar`（候选）。客户端和专服均成对复制，核对配置、世界起点、依赖与技能定义。A42、B42 使用星辰龙 2.4.2，A44、B44 为 2.4.4，Aclient、Bclient 为对应 2.4.4 的客户端。Minimal 仅安装核心及所需依赖。每个实例工作目录为 `<组>/game`，父目录保存 `manifest.json`（模组文件名到 SHA-256 的映射）、`out.log` 或 `client-26844.log`。本次准备与启动脚本保留在构建目录。仅监听回环地址，使用空闲端口。

使用 Java 21、仓库 Wrapper 和 Maven 缓存编译。以下命令均从仓库根目录运行。

    $t = 'src/test/skill_balance'
    $l = 'build/skill-lab'
    .\gradlew.bat -I "$t/probe.gradle" compileSkillProbe --offline --no-configuration-cache
    javac --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED -d "$l/agent" "$t/Agent.java"
    javac -d "$l/hook" "$t/Hook.java"
    Set-Content "$l/mf" 'Premain-Class: Agent' -Encoding ascii
    jar cfm "$l/agent.jar" "$l/mf" -C "$l/agent" .
    jar cf "$l/hook.jar" -C "$l/hook" .

仅在隔离 JVM 加入参数 `--add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED -javaagent:../../agent.jar`。Agent 只在游戏线程入口驱动命令。Hook 读取工作目录上级的 `trigger`，每行一条命令，每次写一个文件。等当前批次完成再发下一条。例如在 B44 服写入以下命令，看到 `SKILL ... cases complete` 后确认同段没有 FAIL。

    Set-Content "$l/B44/next" cases -Encoding ascii
    Rename-Item "$l/B44/next" trigger

| 接收端 | 命令与观察点 |
|---|---|
| 专服 | `heal 11 hit` 复现旧版。新版用 `healing`、`cases`、`guards`、`boss` 分别检查引导、结算、排除条件与实体拒伤。Minimal 用 `heal 110 hit`、`cases`、`guards`，不以星辰龙魔力上限断言洞穴龙 |
| B44 补测 | 在第二轮将控制台保存为 `B44/extra.log`。依次发 `levels`、`edges`、`duration`，分别等 complete。最后一项用真实世界时钟走 2,400 tick，统计测试角色连接收到的 DS 冷却包 |
| 两版星辰龙专服 | 先等世界载入并预热测试区。运行 `libra 351`、`libra 351 extra`、`libra 1000`，每轮等 result，必须观察裁决确实发生。旧版只需第一组。重复时使用新建测试角色 |
| 已联机的专服 | `live` 重置角色，`inspect` 读状态，`strike` 施加伤害。`liveboth 190` 触发两项冷却，`livelow 40` 触发 1 级斩杀。用 `upgrade`、`morph`、`dimension`、`rebuild`、`death` 交错采样。`liveboss` 构造钢铁守护者破防后拒伤。重置必须在独立场景开始时进行 |
| 客户端 | `cast`、`release` 走 DS 客户端和发包路径。用 `openBoth` 等以 open 开头的标识打开技能面板并保存同名截图。检查器所需名称见 verify.py。另有 `watch`、`marks`、`leave`、`join`、`respawn`。join 仅连本机 26844 |
| 两个客户端 | 角色 TryCaster 与 TryWatcher 进入同一服。服务器 `pair` 让旁观者进入追踪范围，`livelibra 351 peer` 安排另一玩家补刀。施法过程中及打断后分别采样 watch |
| 各端 | `stop` 正常退出该测试进程。先停客户端，后停服 |

每个版本第一次进入未准备的区块时可能无法完成星座判定。若没有观测到均血，记录为无效样本，待该区块开始正常实体 tick 后重新采集。原始尝试全部保留，脚本只检验各指定命令的最后一轮。
