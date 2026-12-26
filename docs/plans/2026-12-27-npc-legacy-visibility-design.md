# 序章旧存档中「末」的私人分身可见性修复设计

作者已确认 · rev 26 · 2026-12-27 · 基线为化龙 1.4.1、BeLoong-Core 1.1.9（`47aaf28`）。[实施与验收记录](2026-12-27-npc-legacy-visibility-plan.md)记录验证范围和待测项。

**目标**　保留玩家已有的 `beloong:npc/5_1`。新版序章进行中，玩家在追踪范围内关闭调试视角，仍能看到本轮属于自己的「末」，并在允许交谈的幕继续剧情。正常撤离、虚空跳关、超时重开和多人隔离沿用现有规则。

## 一、问题与依据

[现场交接](2026-12-27-npc-legacy-visibility-handoff.md)记录了旧终点已取得、调试视角可见、普通视角不可见。测试服在 01:10:18 提交开场，01:10:27 为分身续租，01:10:53 才完成注册认证。日志中没有回收记录，也没有记录画面消失的时刻。调试视角能同时显示公共锚点和他人分身，现场仍需核对演员归属。

整合包的 `npc_story/mo.json` 保留旧终点 `beloong:npc/5_1`，并设置 `keep_after_finish=false`。`npc_script/prologue.json` 中的新版序章与它共用起点 `beloong:npc/root`。[系统总设计](../NPC系统总设计.md#L1531)规定每条剧情单独保存幕名。两处判断在开场提交后发生分歧。

| 环节 | 当前行为 | 旧终点已有、新版仍在进行时的结果 |
| --- | --- | --- |
| [开场提交](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L385) | 登记演员、授予起点、写入开场幕，移除准备标记 | 分身失去准备期的临时放行 |
| [分身回收](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java#L523) | 通过 `StoryProgress.finished` 检查新版书签 | 本轮演员有效、租约未过期，保留分身 |
| [实体追踪](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1699) | `finishedAndReaped` 直接检查旧终点 | 下次重算追踪时，服务端停止向主人同步分身 |

修复范围限于服务端通关判断。认证前能启动序章的问题另行讨论。推迟开场仍会在准备结束后遇到同一冲突。

## 二、统一通关规则

开场、回收和可见性共同调用 [StoryProgress.finished](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L92)。先按剧情声明的起点匹配当前已加载的序章，再读取玩家状态。**匹配到了序章却缺少书签，仍按未完成处理。** 只有没有匹配序章时才查声明的终点进度。

下表假定普通视角、本人分身、声明有效、准备已结束、起点已获得，且满足原版追踪条件。“可见”只表示允许追踪，交谈和回收另有条件。

| 起点匹配序章 | 玩家书签 | 声明的终点进度 | 通关 | `keep_after_finish=false` 时可见 |
| --- | --- | --- | --- | --- |
| 是 | 进行中 | 已取得或未取得 | 否 | 是 |
| 是 | 无书签或无幕名 | 已取得或未取得 | 否 | 是 |
| 是 | `done` | 已取得或未取得 | 是 | 否 |
| 否 | 忽略 | 未取得 | 否 | 是 |
| 否 | 忽略 | 已取得 | 是 | 否 |

`keep_after_finish=true` 时，保留原有短路，跳过可见性中的通关查询。缺失书签时不推测幕号、不补开场、不重建轮次。没有有效轮次或可用话题的玩家仍受[剧本交谈检查](../../src/main/java/com/zonlong/beloong/npcstory/ScriptTalk.java#L69)约束。

## 三、实现方案

1. **在剧本快照中保存序章起点和剧本键。** [NpcScripts](../../src/main/java/com/zonlong/beloong/npcstory/NpcScripts.java#L470) 已限制最多一条序章。沿用此校验，从标记为 `prologue` 的条目提取一对值，起点解析为 `ResourceLocation`，剧本键取该条目的实际名称。给 [Snapshot](../../src/main/java/com/zonlong/beloong/npcstory/NpcScripts.java#L40) 增加一个可缺省的绑定，包内按起点直接查询。无序章及 `EMPTY` 均无绑定。成功重载随快照一次发布，拒绝重载保留上次结果，`clear()` 同步清空。每次查询只读一次当前快照，无需遍历全部剧本或缓存玩家的完成状态。
2. **让通关查询只读已有书签。** 匹配到序章时，用 [StoryProgress.saved](../../src/main/java/com/zonlong/beloong/npcstory/StoryProgress.java#L26) 读取 `BeloongStoryV1` 下对应剧本的 `stage`，仅与 `DONE` 相等时返回已完成。避开 `current → book → data` 创建缺失的持久化节点。未匹配时保留 `NpcDialogueStage.isEarned(player, story.endAdvancement())`。起点和独立剧情终点仍沿用原版进度查询。
3. **让实体复用同一个结果。** 在公开类 [NpcStoryHandler](../../src/main/java/com/zonlong/beloong/npcstory/NpcStoryHandler.java) 增加只返回布尔值的静态查询 `isFinished(ServerPlayer, NpcStory)`，直接转交包内的 `StoryProgress.finished`。在 [NpcEntity.finishedAndReaped](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1708) 保留 `!story.keepAfterFinish()`，只替换其后的终点检查。同步更正附近关于通关后必定显示锚点、直接读取终点进度的旧注释。

保留 [visibleTo](../../src/main/java/com/zonlong/beloong/entity/NpcEntity.java#L1675) 现有顺序。调试视角只影响显示。普通视角先核对主人和剧情声明，再判断开场准备与起点。无主实体仍走公共 NPC 或[超时重开锚点](../../src/main/java/com/zonlong/beloong/npcstory/NpcPrologueHandler.java#L122)分支。查询不查找实体、不发包、不强制刷新追踪，不改变 CG 的显隐时机。

## 四、存档与兼容边界

- 修复本身不授予或撤销进度，不迁移 NBT，不改变演员 UUID、轮次、租约和路线。已存在且有效的分身在重新建立追踪时即可显示。已被回收的分身不在本次恢复范围内。
- 保留旧终点在独立剧情、里程碑和撤回进度链中的用途。按角色名写死「末」或直接忽略全部终点，都会绕过现有数据定义。
- 不变更整合包数据、LoongAuth、网络协议、客户端渲染和配置。正常撤离与虚空跳关沿用 [PrologueExit.commit](../../src/main/java/com/zonlong/beloong/npcstory/PrologueExit.java#L90) 及[加载回收规则](../NPC系统总设计.md#L1629)。

## 五、复现与验收设计

使用隔离存档副本，在龙宫选取已结束登场 CG、处于可交谈幕且租约有效的玩家。记录书签、当前轮次、演员 UUID 和调试视角状态。由当事玩家在本人分身附近执行以下只读查询。

```mcfunction
/execute if entity @s[advancements={beloong:npc/root=true}]
/execute if entity @s[advancements={beloong:npc/5_1=true}]
/beloong mynpc beloong:mo route
```

路线查询返回“无路线”也表明找到了本人分身。若找不到，先核对维度、区块加载和归属。若没有对应旧档，保留无旧终点的对照副本，仅在另一份隔离副本中执行 `/advancement grant @s only beloong:npc/5_1`。两组均保持同一幕，离开再进入追踪范围或重连后观察。

| 编号 | 场景 | 通过判据 |
| --- | --- | --- |
| 1 | 旧终点已有，新版未完成 | 基线可复现普通视角消失、调试可见。修复后关闭调试仍可见，重连后演员 UUID 不变、无重复分身，保留旧终点，按 F 能继续当前幕 |
| 2 | 新玩家无旧终点 | 开场准备、CG、交谈与跟随正常。准备期不能提前交谈 |
| 3 | 两名玩家同场 | 普通视角各自只见本人分身。切换调试能看到其他分身，但无法与他人的分身交谈。关闭后恢复隔离 |
| 4 | 缺书签、缺幕名及重载 | 覆盖第二节判定表。重复查询不创建剧情 NBT。重载失败保留旧绑定，成功移除序章或清空快照后无残留绑定 |
| 5 | 新版已完成，分别有、无旧终点 | 均按 `done` 处理。正常撤离且分身已加载时记录 `prologue_exit`。虚空跳关由巡检或重新加载回收，核对 `finished` 或 `finished_on_load`，不撤销通关进度 |
| 6 | 超时重开、起点撤回、声明缺失 | 超时后仅符合重开条件的玩家能见锚点。准备期外无起点或缺声明的私人分身仍隐藏 |
| 7 | 独立剧情 | 按原有终点进度判断。通关后 `keep_after_finish=true` 保留，设为 `false` 则隐藏并按原规则回收 |
| 8 | 有、无 LoongAuth 的同条件副本 | 在同一剧情状态和追踪范围内，认证完成后与无认证环境的可见性一致 |
