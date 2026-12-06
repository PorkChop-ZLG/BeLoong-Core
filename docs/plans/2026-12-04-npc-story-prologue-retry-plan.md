# NPC 剧情开场与自动注视实施计划

状态：已实施，待实机验收。开场输入以文末修订为准。

对应设计见 [开场、重开和自动注视](2026-12-04-npc-story-prologue-retry-design.md)。

1. 在剧情结算层保存按玩家和剧情类型区分的待撤回状态及重开资格。兼容旧版离线记录。在 NPC 跟踪和服务端右键入口接入资格判断。
2. 将首次开场和锚点重开接入同一个准备流程。为传送、分身跟踪和实际 CG 接管建立客户端确认。开播前取消时释放输入和清理分身，完成或中断后的 CG 仍由服务端结算。
3. 在 NPC 自动注视目标内核验主人，将演出中的自动注视暂停与 CG 实例绑定。结束后恢复原版转向行为。
4. 执行 `gradlew.bat build --rerun-tasks --no-build-cache --offline --no-configuration-cache` 和 `git diff --check`。按设计文档的场景交由用户实机验收。

实施补充：结算时刷新实体追踪，使留在原地的玩家能看到锚点。开场时，目标区块发给客户端后也会刷新追踪，使客户端能确认看到演出分身。CG 开始与结束消息使用新的实例编号格式，联机双方需要使用同一版模组。

升级 NeoForge 或 FDLib 后核对三个注入点及其参数：`MouseHandler.turnPlayer`、`ServerGamePacketListenerImpl.handleMovePlayer` 对 `updateAwaitingTeleport` 的调用、`StartCutscenePacket.clientAction` 的返回点。

## 2026-12-04 修订（rev 1）｜移除开播前的输入锁

步骤 2 的输入锁和上方的三个注入点均已删除。保留一次传送、一次分身就绪通知和 CG 实例结算。CG 开播由客户端 tick 查询 FDLib 的公开接口确认。开场通知改变了编码，联机双方需使用同一版模组。
