# 化龙核心交接｜旧存档中「末」的私人分身仅调试视角可见

2026-12-27 · 化龙 1.4.1 · BeLoong-Core 1.1.9（`47aaf28`）· LoongAuth 1.1.0 · Minecraft 1.21.1

**状态：已定位，待修复。** 本次只做排查。接手仓库为 `D:\Minecraft\BeLoong-Core`。先读仓库 `AGENTS.md`，检查当前分支与本地改动。本文行号以以上提交为准。

**修复目标**　保留旧存档的 `beloong:npc/5_1`。在新版序章仍进行、私人分身归属正确且处于追踪范围时，玩家关闭调试视角也能看到并正常交互。真正通关后的回收、多人隔离和其他 NPC 的原有行为保持不变。

## 1. 现场证据

服主最初看到管理员完成认证后「末」消失，没有回收提示。后续亲自确认了两件事。

1. 开启 `/beloong npcdebug` 可见私人分身，关闭后又不可见。该命令会同时显示公共锚点和其他玩家的分身，复测时还要核对归属。
2. 当事玩家执行 `/execute if entity @s[advancements={beloong:npc/5_1=true}]` 检测成功，确认旧终点进度存在。

原始日志在本机 `D:\Downloads\1.4.1测试服日志1.log`，第 139、192 行记录两个模组版本。日志来自另一台测试服，本机未直接读取其玩家存档。以下为同一名玩家的服务端时间，省略账号和地址。

| 日志行 | 时间 | 事件 |
| --- | --- | --- |
| 1520、1525 | 01:09:47 | 玩家进入世界 |
| 1530–1532 | 01:10:18 | 在龙宫生成「末」的私人分身，租期 72,000 tick，播放登场 CG 并提交开场 |
| 1533–1534 | 01:10:27 | CG 完成，授予 `beloong:npc/1_0`，分身续租成功 |
| 1535 | 01:10:53 | LoongAuth 记录 `authenticated REGISTER`，本次为注册后自动放行 |
| 1536–1538 | 01:11:09 | 玩家离服，日志结束 |

这段日志没有分身被删、租期届满或开场中止的记录。能确认剧情早于认证推进，无法从日志确定画面消失的具体时刻。现有证据指向服务端对该玩家停止追踪分身。OP 身份和认证成功都不在出错的可见性条件里。

## 2. 根因与代码入口

整合包相对路径 `kubejs/data/beloong/beloong/npc_story/mo.json` 指定起点 `beloong:npc/root`、终点 `beloong:npc/5_1`、`keep_after_finish=false`、`clear_on_logout=false`。同目录树下的 `npc_script/prologue.json` 将新版序章绑定到同一起点。化龙 1.4 的 `kubejs/data/beloong/chatbox/dialogues/dragon_talk.json` 第 37 行曾在旧结尾授予 `5_1`。这解释了正常旧档也可能命中该条件。

| 环节 | 1.1.9 的实际判断 |
| --- | --- |
| 新版通关 | [StoryProgress.java 第 92–100 行](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L92) 按起点匹配序章剧本，以玩家当前幕是否为 `done` 判定通关。未匹配的独立剧情才回退到终点进度。 |
| 开场 | [NpcPrologueHandler.java 第 385–390 行](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L385) 登记演员、授予起点、写入新剧本开场、移除准备标记。此后分身不再享受 `isPreparing` 的临时放行。 |
| 分身回收 | [NpcStoryHandler.java 第 518–580 行](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L518) 用 `StoryProgress.finished`。本轮未完成且租约有效时，保留当前分身。实际移除会在第 646–649 行记录原因。 |
| 玩家可见性 | [NpcEntity.java 第 1632 行](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1632) 将 `broadcastToPlayer` 交给 [visibleTo 第 1680–1724 行](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1680)。调试视角直接放行。普通视角下，`finishedAndReaped` 仍直接读取旧终点进度。 |

**冲突条件**　玩家拥有本轮分身，已取得起点，准备阶段结束，新版幕尚未到 `done`，旧 `5_1` 已完成。此时回收逻辑得到 `finished=false`，可见性逻辑却得到 `finishedAndReaped=true`。实体留在服务端，正常视角下客户端收不到它。已对照本机 1.1.9 成品字节码。设计依据见 [NPC 系统总设计的剧本进度规则](../NPC系统总设计.md#L1527)与[结局回收规则](../NPC系统总设计.md#L1625)。

## 3. 推荐修复

1. 让实体可见性复用 `StoryProgress.finished(player, story)` 的通关语义。`StoryProgress` 是 `npcstory` 包内类，`NpcEntity` 位于 `entity` 包。建议通过已有公开类 `NpcStoryHandler` 暴露一个窄的只读查询入口，避免复制剧本匹配逻辑或公开整个进度管理类。
2. 修改 `NpcEntity.finishedAndReaped`，保留 `!story.keepAfterFinish()` 短路，仅将其后的终点进度查询替换为统一通关判断。同步修正附近仍描述旧判据的注释。保留调试、归属、缺失声明时隐藏、开场准备、起点和重开锚点检查。
3. 注意实体追踪的调用频率。当前 [StoryProgress.java 第 26–43 行](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L26) 中 `current → book → data` 可能创建缺失的 NBT 节点。优先用已有 `saved(player)` 只读查询，缺失书签按未完成处理。匹配到序章但没有书签时，不能回退到旧终点。避免每次追踪都扫描全部剧本，可在剧本重载时建立起点到剧本键的索引，跟随成功重载一起替换。
4. 保留原有旧进度、玩家 NBT、演员 UUID 和租约。不要自动撤销 `5_1`、重置 `root`、重建分身或长期打开调试视角。终点进度仍用于独立剧情、进度链遍历和兼容逻辑，勿全局替换。

LoongAuth 在认证前已允许序章启动的问题可另案处理。单独延迟开场无法消除旧终点与新剧本状态的冲突。本缺陷的修复无需改登录数据库、登录模组或整合包剧情数据。

## 4. 复现与验收

优先在隔离副本复现。使用一个新版序章尚未完成、已生成「末」私人分身的玩家，在龙宫内结束 CG、关闭对话，留在分身附近。先记录以下只读查询结果。

```mcfunction
/execute if entity @s[advancements={beloong:npc/root=true}]
/execute if entity @s[advancements={beloong:npc/5_1=true}]
/beloong mynpc beloong:mo route
```

第三条只查当前维度中属于执行者的分身。返回“无路线”也表示找到了分身。若报告找不到所属 NPC，先核对所在维度、区块加载和归属，不能仅凭调试视角看到一只「末」认定本轮分身存在。

若没有同类旧档，先保留一个无 `5_1` 的对照副本。仅在隔离测试副本中，给该玩家单独授予旧终点 `/advancement grant @s only beloong:npc/5_1`，保持新版剧本未完成。走出再进入追踪范围，或断线重连以刷新追踪。修复前应能复现普通视角消失、调试可见、归属查询成功。两次切换 `/beloong npcdebug` 后确认最终为关闭状态。

| 验收场景 | 修复后的预期 |
| --- | --- |
| 旧终点已获得，新版序章进行中 | 普通视角可见本人分身，能按当前幕继续对话。重连后仍可见，旧终点保留，无重复分身。 |
| 新玩家无旧终点 | 开场、CG、对话和后续路线正常。 |
| 两名玩家同时在场 | 普通视角只看见本人分身。开启调试不会获得操作他人分身的权限。 |
| 新版正常结局、虚空跳关 | 分别验证新版通关状态和原有回收行为，含已加载与重新加载场景。 |
| 未绑定新版序章的独立剧情 | 仍按终点进度判断。分别覆盖 `keep_after_finish` 为真和假。 |
| 有、无 LoongAuth 的同条件副本 | 两组的分身可见性一致，认证先后不影响结果。 |

接手后按仓库约定补齐实现设计、计划、回归测试及验收记录。本文未执行修复、构建或修复后实机验证。
