# 序章交互审查 · 青年后看得见 F 却无法与末交谈

2026-12-25 · [体验打磨设计 §3.3](../plans/2026-12-25-npc-prologue-polish-design.md) · 前文保留 1.1.5 审查基线，文末补充 1.1.6 复验

作者取得青年进度后打开过背包等面板，暂停回来时末身旁仍有 F 提示，按 F 和右键都没有回应。按作者要求，由一名子代理独立审查交互链路，主会话复核核心源码、龙之生存、实例配置与当次日志。基线为核心 `196b858`、整合包 `6d94231b`、Dragon Survival 2.0.78。

**结论**　龙背包切换到技能页再退出，存在让服务端继续持有龙背包容器的路径。它能同时解释提示仍在、两个入口都被拒绝、重进后恢复。尚无证据表明暂停会直接破坏剧情，也无法从本次日志确定玩家当时走过哪条退屏路径。

## 严重

未发现。

## 重要

### 1. 切换龙族页面后，容器可能没有随界面关闭

**现象与影响**　世界画面已经恢复，服务端仍认定玩家正在操作一个容器。任何走同一交谈入口的角色都可能受影响。青年进度后正好需要主动找末，因而容易在这里察觉。

| 环节 | 已核对的行为 |
|---|---|
| 打开背包 | 实例 [dragonsurvival-client.toml:183](D:/BeLoong/.minecraft/versions/BeLoong/config/dragonsurvival-client.toml#L183) 启用龙背包。[InventoryScreenHandler.java:63–78](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/gui/screens/InventoryScreenHandler.java#L63) 接管背包键，[RequestOpenDragonInventory.java:26–27](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/network/container/RequestOpenDragonInventory.java#L26) 在服务端打开龙背包。 |
| 切标签 | [TabButton.java:57–60](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/gui/widgets/buttons/TabButton.java#L57) 直接切换界面。[技能页](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/client/gui/screens/DragonAbilityScreen.java) 属于普通 Screen。独立审查核对了实例 JAR 中对应的切页逻辑。 |
| 从技能页退出 | 开发源码 `AbstractContainerScreen.java:721,763`、`LocalPlayer.java:362`、`Screen.java:224` 显示，换屏触发的移除和关闭容器是不同操作。普通页面按 Esc 可能绕开给服务端发送关窗包的步骤。[DragonContainer.java:267–269](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/server/containers/DragonContainer.java#L267) 的 `stillValid` 恒为真。 |
| 看到 F | [ScriptTalk.java:124–138](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L124) 与 [同文件:293–306](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L293) 生成、同步附近可交谈目标时没有同等容器限制。 |
| 两种操作都无响应 | [InteractionPayload.java:39](../../src/main/java/com/zonlong/beloong/npcstory/InteractionPayload.java#L39) 让 F 和右键共用 [ScriptTalk.java:139–141](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L139)。只要 `p.containerMenu != p.inventoryMenu`，请求便直接返回失败。 |
| 现有补救范围 | [StoryTutorial.java:221–232](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java#L221) 已有注释指出切技能页后按 Esc 可能残留菜单，但仅在技能槽和诅咒教学中补关。成长后等待交谈的 `curse_talk` 不在覆盖范围内。 |

**建议修法**　只跟踪由龙背包切入非容器龙族页面的这一次操作。真正回到世界时核对同一玩家、世界和原龙背包菜单对象。若仍持有原菜单，走一次原生关闭流程。已正常关闭、切换容器、切世界或离线即丢弃记录。与现有教学补关去重，等服务端允许交谈后再显示 F。真实容器、其他会话、准星和距离检查继续生效。

**物品与时序风险**　参考 [DragonContainer.java:240–243](D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/server/containers/DragonContainer.java#L240)，正常移除会处理合成栏。不得直接改写菜单字段或在交谈时强关任意容器。开发源码 `ServerGamePacketListenerImpl.java:1692–1694` 的关窗处理未按包中的菜单编号核对当前窗口。禁止延迟重发旧关窗包。若由服务端补关，须核对菜单类型、编号及本次打开记录，避免误关随后打开的箱子。

## 可选

### 2. 给实际被拒的交谈请求留下诊断依据

[ScriptTalk.java:139–141](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L139) 目前对角色无效、会话忙、容器占用统一返回失败。若实施时仍难复现，建议在调试日志中限频记录主动交谈被拒时的幕名、交互方式、拒绝原因和菜单类型、编号。避免逐刻打印或记录背包内容。这样可区分容器残留和会话未结束。

## 已知取舍

保留服务端交谈校验。仅隐藏 F 会让玩家失去唯一提示，放宽所有容器限制又可能打断真实交易。修复目标是正常退屏后交谈立即恢复，且鼠标物品和合成材料均按原逻辑回收。

## 当次日志能证明什么

依据实例 2026-12-25 的 [latest.log](D:/BeLoong/.minecraft/versions/BeLoong/logs/latest.log) 与 [debug.log](D:/BeLoong/.minecraft/versions/BeLoong/logs/debug.log)。两者会随启动轮换，以下保留当次行号和本地时间。界面首次注册只能证明该界面已出现过。

| 时间 | latest.log 行号 | 记录 |
|---|---:|---|
| 10:00:37、10:07:24 | 4213、4384 | 分别首次注册龙背包和技能页 |
| 10:18:43 | 4400 | 取得青年进度 |
| 10:20:10、10:22:43 | 4405、4416 | 两次暂停保存 |
| 10:22:52、10:23:07 | 4450、6063 | 断开并重新进入 |
| 10:24:57、10:25:13 | 6226、6227 | 首次注册种族页，随后取得诅咒进度 |

青年至断开之间没有交谈拒绝原因和菜单快照。种族页首次注册在重进之后，不能当作故障前打开过种族页的证据。

## 尚未验证

- 优先用青年进度后的同一幕，按 E 开龙背包，鼠标切技能页，直接 Esc 回世界，再分别尝试 F 和准星对准末的近距离右键。比较有无暂停，观察客户端与服务端菜单类型及编号。
- 对照背包直接 Esc、重开龙背包后直接 Esc、只暂停不打开背包。若失败时服务端已回到普通物品栏，转查 [ScriptTalk.java:37–39](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L37) 的会话占用与目标同步。
- 检查鼠标持物、3×3 有材料、背包已满、快速打开箱子、连续切标签和技能教学退屏。应无丢失、复制、误关和重复提交。
- 原版行号取自核心开发环境 `build/moddev/artifacts/neoforge-21.1.236-sources.jar`。正式实例为 NeoForge 21.1.268，实际加载后的关窗顺序及与其他界面模组的组合仍需实测。本轮没有动态复现或验证修复。

## 2026-12-25 · 1.1.6 修复与复验

在整合包副本中由测试驱动打开真正的龙背包、点击技能标签并按 Esc。两个版本都能看到退屏前的龙背包菜单。下列证据以核心仓库的 `build/polish-evidence/` 为根。

| 样本 | 回世界后的服务端菜单 | 交谈结果 |
|---|---|---|
| `legacy/trace.log`，1.1.5，受控授予青年进度并切到 curse_talk | 11:38:35–39 连续为 DragonContainer，编号 1 | 11:38:36 近距离、视线通过，交谈入口仍返回 false |
| `retry/trace.log`，1.1.6，主线成长后进入 curse_talk | 11:31:46 为 InventoryMenu，编号 0 | 同秒交谈入口返回 true，显示 NpcDialogueScreen，11:31:53 进入教学，等级从 23 增至 53 |

旧版可以在没有暂停的情况下留下容器。两版均从服务端调用交谈入口，实测证明了一条可复现的故障路径。作者当次操作没有逐帧记录，尚不能确定完全一致。F 与右键共用容器拒绝条件，物理按键和右键各自的端到端输入仍未分别复验。

客户端 `DragonMenuExit` 只记录龙背包切往非容器龙族页时的玩家、世界与原菜单。回到世界后按身份校验，仅关闭原菜单一次。登出、死亡、换世界、换菜单或重开背包时放弃旧记录。服务端保留真实容器和交互距离校验，限频记录拒绝原因。物品满载、合成格、快速换箱与多人延迟仍列为未覆盖。
