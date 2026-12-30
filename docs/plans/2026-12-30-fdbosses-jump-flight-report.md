# 逆卡巴拉 3.2 三王高跳判定 · 实施与验收记录

2026-12-30 · [方案 C](2026-12-30-fdbosses-jump-flight-design.md) · [快速计划](2026-12-30-fdbosses-jump-flight-plan.md)

## 结论

旧核心可复现四处误罚，候选核心通过本轮五组隔离服对照。宣告跳跃之罪仍记 1 罪，第七罪仍致死。王国重砸后只抓受击者，接拳实扣 337.5，冷却 150 tick。未向整合包开发实例或正式服部署。

| 检查点 | A · 旧核心 | B · 候选核心 |
|---|---|---|
| 慈悲，玩家 120 tick、BOSS 5 tick | JumpOne 1930 → 1293.1，两名观察者合计收到 4 个粒子包 | 1930 → 1930，0 个粒子包 |
| 严厉，未宣告 / 已宣告，起跳瞬间 | 0 / 1 罪，后者冷却 40 | 同左 |
| 同一跳，主动清零后者冷却再过 120 tick 判定点 | 1 / 2 罪 | 0 / 1 罪 |
| 王国，纯跳、可出招 | 通过起手，选中两人 | 起手不通过，目标为空 |
| 王国，JumpOne 半空吃重砸，JumpTwo 仍在跳 | 向上 1.5，2 条链，2 人被抓 | 向上 1.5，1 条链，仅 JumpOne 被抓 |
| 拖拽、拳击、抛出 | 距离 8.52 → 2.36，1292.1 → 954.6，离链、抛出、失明，冷却 150 | 距离 8.52 → 2.36，1929 → 1591.5，离链、抛出、失明，冷却 150 |
| 重砸先于上升移动包 | 11.30 格，仍可抓，且顺抓主动跳跃者 | 仍可抓受击者，不顺抓，受击者免高度电击 |
| 骑士印记，场内跳至 +12.92 格 | 换成 60 tick 懦夫 | 仍是骑士 |
| 二段跳至 +7.11 格，另一人高跳后返回 | 两人都在飞爪列表，落地时另一人仍为懦夫 | 飞爪列表为空，两人均落地，另一人仍为骑士 |
| 真飞与横向离场 | DS 飞行谓词为真者遭电击、计罪、可抓。另一人横移至 X 40.3 后为 2 罪、懦夫 60 tick | 同左 |
| 6 罪后宣告跳跃之罪，起跳 | 生命 10 → 0 | 生命 10 → 0 |

## 复现与取证

- 基线为 `eea795e` 加 3.2 开发依赖。A、B 均从 `build/dragon-soul-sync/world` 战前存档副本启动，使用 NeoForge 21.1.268、FDBosses 3.2、FDLib 1.0.9，模组清单仅 `core.jar` 不同。两份 `config/fdbosses/bosses.json` 的 SHA-256 均为 `d0bdb35aabe7db7b40d1745ade1672b8104e6bf16e93c2013881e2441a8a0f10`。
- 测试驱动见 [Probe.java](../../src/test/fdbosses/Probe.java)。在隔离服放入两名生存模式 ServerPlayer，洞穴龙成长 300，地面 Y 250，跳跃力量基础值 0.42 / 1.11，实测初速 0.96 / 1.65。逐刻经 `handleMovePlayer` 输入上升与回落包，首跳由原版触发。第 12 步脚部高度为 +5.489 / +12.916。无真实客户端连接，驱动补发玩家 Post，按检查点设置 tickCount。为隔离开场传送，暂停测试战斗实体的自动 tick，直接驱动原方法与链条 tick，未取消跳跃或受伤事件。
- 严厉以原版激活列表设置宣告，起跳后记录罪数和冷却，在高度判定前将冷却清零以暴露额外计罪。王国使用真实重砸 `doDamage` 和飞爪条件查询，驱动阶段 0、阶段 1 第 10 tick、21 次链条 tick、阶段 2 第 25 与 40 tick。记录速度包、乘客与伤害。二段跳直接调用 Artifacts 13.2.5 的 `DoubleJump.jump`。真飞对照切换龙翼状态并检查 DS 原谓词。
- [测试编译任务](../../src/test/fdbosses/probe.gradle) 复用技能测试的 Agent 与 Hook。执行 `.\gradlew.bat -I src/test/fdbosses/probe.gradle compileBossProbe --offline --no-configuration-cache --console=plain`，退出 0。复现场景只在隔离服执行，工作目录为 `build/fd-lab/{A,B}/game`，服务端 JVM 附加 `--add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED -javaagent:../../agent.jar`。先向上一级 `trigger` 写入 `warm`，待区块可查询后逐次写入 `test`、`control`、`limit`、`forced`、`return`，上一项结束再运行下一项。`stop` 关闭测试服。
- [断言脚本](../../src/test/fdbosses/check.py) 直接读保留的清单和原始日志。仓库根执行 `python -B src/test/fdbosses/check.py`，两组均 PASS，退出 0。每个场景采用最后一轮。首次测试连接缺少通道，另有区块未就绪、严厉开场传送干扰的预试样本，均未用于结论。有效主场景 A 世界刻 324–335，B 世界刻 204–215。
- 测试覆盖服务端实际方法、命中及结算。没有跑完整 AI 自主选招、两个真人客户端、云朵瓶穿戴与按键链路，也没有逐项实战触发其余击飞来源或所有传送、换维度组合。生成器自主恢复印记不在本次场景内。

## 改动与构建

- [BossJumpTracker](../../src/main/java/com/zonlong/beloong/compat/fdbosses/BossJumpTracker.java) 维护服务端玩家的临时离地状态，起跳时只为携带对应效果的玩家保存场内锚点。原查询失败时以当前 X/Z、起跳 Y 复查原锚点。[JumpArc](../../src/main/java/com/zonlong/beloong/compat/fdbosses/JumpArc.java) 限制弧线、时间、二段跳和强制位移优先级。九项公共注入见 [beloong.mixins.json](../../src/main/resources/beloong.mixins.json#L48)。没有更改计罪函数、连招调度、全局速度、禁空药水或属性配置。
- 17:46:19–17:46:40 运行 `.\gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache --console=plain`，退出 0。91 项 JUnit 全过，含 [7 项新增轨迹测试](../../src/test/java/com/zonlong/beloong/compat/fdbosses/JumpArcTest.java)。显式编译警告 0，保留 API 和 Gradle 弃用提示、4 条无效音效输入测试警告。
- 17:47:08–17:48:55 首次开发客户端加载成功，过早停止时 `TextureManager.close` 报并发修改。17:49:52–17:51:36 再次执行 `.\gradlew.bat runClient -I build/fd-lab/dev/client.gradle --offline --no-configuration-cache --console=plain`，改为资源加载完成、无覆盖层后再运行 80 tick，正常退出。两次退出码均 0。开发客户端 21.1.236 的 `run/logs/debug.log` 及候选服日志均找到全部 9 项 Mixing。第二次客户端日志 224 条 WARN、403 条 ERROR，含 ViScriptShop 缺 JEI、FTB 图标和其他资源错误。两服各 202 条 WARN、19 条 ERROR，未见本次注入错误。
- `build/libs/beloong-1.1.10.jar` 与 B 相同，SHA-256 为 `b079b40016361b9e7e3b0bee85f463821f0090cc84277af12454dea475525de9`。A 为 `febfbdc52b7c7ba79f6cb2ea8b4aad262582239dacc7c997570ce13e62ca554f`。已核对新类、混入注册和依赖声明，无 lab 探针及第三方本体。
- 本机证据位于 `build/fd-lab/`，包括 A.jar、B.jar、两侧各自的 out.log、results.txt、manifest.json、logs/debug.log、bosses.json，以及 dev/ 和 build.log。两服已关闭。自动审批拦截递归删除，临时副本仍在 `build/fd-lab/A/game` 与 `build/fd-lab/B/game`。
