# 延迟挖掘使用爪牙槽工具

来源：[BeLoong #462](https://github.com/PorkChop-ZLG/BeLoong/issues/462)

状态：已实施并通过[开发客户端验证](../reviews/2026-12-09-delayed-claw-mining-validation.md)。

## 问题与方案

服务端收到结束挖掘指令时，如果进度还没到 70%，就把方块交给后续的 `ServerPlayerGameMode.tick()` 处理。龙之生存在 `incrementDestroyProgress()` 中临时换上爪槽工具，退出该方法时归还。随后 `tick()` 调用 `destroyBlock()` 结算时，原版处理耐久和战利品用的是已恢复的主手。

新版龙之生存会用爪槽工具补判采集资格，因此可能生成普通掉落。这个判定只返回布尔值，实际消耗耐久和查询附魔的结算仍需要持有正确的工具。修复包住 `tick()` 内那次 `destroyBlock(BlockPos)` 调用，复用龙之生存的 `swapStart()` 和 `swapFinish()`。已经换手时沿用当前工具，成功换手时在 `finally` 归还，让同步的连锁破坏也使用同一次换手。挖掘进度、即时破坏、采集事件和客户端预测继续由既有方法处理。

早期方案用 `destroyBlock()` 的入口和返回注入。把注入移到延迟破坏的调用点后，换手的所有权只属于这一次调用，递归和异常退出都无需额外的全局或实例状态。

## 升级必查项

- 按 `gradle.properties` 和实际整合包的 NeoForge 版本分别用 `javap -p -s -c` 核对 `ServerPlayerGameMode`。确认受保护字段 `player:Lnet/minecraft/server/level/ServerPlayer;` 仍由该类声明，且 `tick()V` 中唯一的 `destroyBlock(Lnet/minecraft/core/BlockPos;)Z` 调用仍处于延迟破坏结算分支。
- 按 `build.gradle` 的文件 ID 和整合包实际 JAR 核对龙之生存的 `switchedTool`、`swapStart(Player, BlockState)`、`swapFinish(Player)` 及服务端换手点。确认范围破坏仍在原调用内同步结算。
- 启动开发客户端并进入世界，在 `run/logs/debug.log` 核对 Mixin 挂载。升级后重跑爪槽延迟、手持镐、精准采集、即时破坏、取消事件、连锁挖掘和工具耗尽对照。
