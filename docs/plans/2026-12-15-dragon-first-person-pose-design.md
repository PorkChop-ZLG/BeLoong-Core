# 龙之生存 · 按物种与姿态隐藏第一人称龙身

> 2026-12-15 · BeLoong-Core · master · 现行规则见 §七 rev 2，表情播放期间暂停姿态隐藏。待实机验收。  
> [实施与验收计划](2026-12-15-dragon-first-person-pose-plan.md) · [化形设计](2026-12-09-behuman-ability-effect-design.md)

## 一、玩家看到的效果

龙娘在第一人称下仍能看到自己的身体。只有当前物种带有 `#beloong:hide_first_person_on_pose`、没有正在播放的表情，且处于**潜行、坐姿、睡眠、快速游泳**之一时，化龙核心才跳过本地玩家的整套龙模型绘制。离开这些姿态后，恢复龙之生存（下称 DS）的原有显示规则。第三人称和其他玩家看到的动作保持完整。

DS 平时隐藏 `Neck` 子树。龙娘的躯干、四肢和服饰仍会随上级骨骼穿过镜头。例如青龙坐下时 `Root` 下移 13.58 个模型单位，快泳时旋转 72.5°。为了照顾固定视点而压缩这些动作，会损失第三人称的姿态表现。这里沿用 DS 滑翔时跳过整套模型绘制的做法，保留原动画和镜头。

**旋冲沿用原效果。** 2026-12-15，作者实机确认旋冲时的轻微穿模可接受，且能增加沉浸感，因此撤回调研阶段将旋冲列入隐藏范围的建议。水中旋冲即使同时满足游泳姿势，也不得被快泳规则隐藏。滑翔中旋冲仍受 DS 自身的滑翔设置控制，核心不强制显示。

## 二、物种标签

化龙核心声明 `TagKey<DragonSpecies>`，注册表为 `DragonSpecies.REGISTRY`，标签 ID 为 `beloong:hide_first_person_on_pose`。通过当前 `handler.species().is(tag)` 查询。标签不存在、为空或物种未命中时，完整保留 DS 行为。核心不内置名单，不按体型名后缀猜测，不新增 TOML、网络包或独立重载监听器。

整合包维护一个数据包文件。以下为示例，本次未写入整合包。

`kubejs/data/beloong/tags/dragonsurvival/dragon_species/hide_first_person_on_pose.json`

```json
{
  "replace": false,
  "values": [
    "dragonsurvival:aether_dragon_human",
    "dragonsurvival:tundra_dragon_human",
    "dragonsurvival:star_dragon_human"
  ]
}
```

当前三种龙娘均有独立物种。苔原龙娘的普通与图书管理员体型共用一个物种，加入一次即可。化形与解除化形后按当前物种重新判断。若未来同一物种同时提供人形和龙形体型，两种体型都会受影响。多人环境以服务端数据包同步给客户端的标签为准。

## 三、姿态判定

以 DS 基础动作的选择顺序为依据。下表的动画名供定位和验收，不能只读取上一帧播放的动画来决定是否恢复绘制。

| 场景 | 对应动画 | 进入条件与边界 |
|---|---|---|
| 潜行 | `sneak`、`sneak_walk`、`dig_sneak` | 地面潜行，包括按下潜行键和站立空间不足但可蹲伏。沿用 DS 的 `DragonSizeHandler.canPoseFit`。排除飞行下降、水中下潜、攀爬及跳落等优先动作。 |
| 坐姿 | `sit`、`sit_on_magic_source` | 普通乘坐，或 `handler.isOnMagicSource` 且 `MovementData` 无水平移动。DS 选用专属吊钩动作时不按普通乘坐处理。 |
| 睡眠 | `sleep_left` | `player.isSleeping()` 或 `TreasureRestData.getData(player).isResting()`。财宝堆休息有独立状态。 |
| 快速游泳 | `swim_fast` | DS 进入 `Pose.SWIMMING` 分支且未旋冲。普通 `swim` 保留。低矮通道中若 DS 也使用快泳动作，同样隐藏。 |

**重叠状态按实际动作处理。** 先保留 DS 已做出的跳过绘制决定。对剩余绘制，飞行和游泳分支中的 `ServerFlightHandler.isSpin(player)` 优先于快泳及潜行输入。不要仅用 Shift、疾跑、是否在水中或 `isPassenger()` 任一条件决定隐藏。四类姿态直接互切时，不应在中间闪现一帧。

**早期表情方案（已由 §七取代）。** 原建议把表情轮盘主动播放的同名动作也归入对应四类，按 `animationKey` 匹配。覆盖基础动作的表情优先，叠加表情不清除基础姿态。

## 四、客户端渲染方案

1. DS 的 `LevelRendererMixin` 在世界第一人称视角补绘自身。`ClientDragonRenderer.renderDragon(RenderPlayerEvent.Pre)` 处理原版玩家模型、事件取消、兼容逻辑及滑翔判断。建议只在其最后的龙模型绘制调用前增加条件，保留此前处理。方法入口直接返回可能让原版玩家模型重新出现。
2. 仅在本地玩家、当前相机跟随本人、世界第一人称补绘时生效。排除分离相机、CG、背包与编辑器预览、独立骨骼计算。CG 继续遵循 `CompatDisplayNeckMixin` 的约定。只判断游戏选项中的第一人称不足以区分这些路径。
3. 命中物种和姿态后只跳过该次龙模型绘制。保留原版第一人称手持物渲染、动画更新、视角、碰撞、飞行物理和网络同步。不写入 DS 的 `renderingWasCancelled`，不伪造滑翔，不改全局配置或骨骼可见性。
4. 首版按当前状态即时恢复，不预设固定延迟。若实测退出过渡仍穿模，记录模型、动作与持续帧数后再决定是否缓冲。切视角、解除化形和退出世界不得遗留隐藏状态。

## 五、依据与升级必查项

核对基线为 `build.gradle` 中 DS 文件 `10073669`。本轮核对的整合包 DS 2.0.78 与开发依赖 JAR 的 SHA-256 一致。参考源码根为 `D:\Minecraft\开源模组参考文件\DragonSurvival\src\main\java\by\dragonsurvivalteam\dragonsurvival\`。

| 相对路径 | 升级时复核 |
|---|---|
| `mixins/client/LevelRendererMixin.java:53–81`、`client/render/ClientDragonRenderer.java:267–317` | 第一人称补绘入口、原版模型取消顺序、滑翔条件、最终绘制调用的声明类与描述符 |
| `client/render/entity/dragon/DragonRenderer.java:237–289` | 骨骼计算、预览与颈部隐藏例外 |
| `common/entity/DragonEntity.java:598–765`、`server/handlers/ServerFlightHandler.java:278–304` | 表情与基础动作优先级、旋冲、快泳和潜行条件 |
| `registry/dragon/DragonSpecies.java:43,110`、`common/capability/DragonStateHandler.java:332` | 物种注册表、同步与当前物种查询 |
| `client/emotes/EmoteHandler.java:68–79` | 表情强制第三人称的条件 |

整合包依据位于 `D:\BeLoong\.minecraft\versions\BeLoong\kubejs\`。核对 `data/dragonsurvival/dragonsurvival/` 下的 `dragon_species/`、`dragon_body/`、`dragon_emote_set/`，以及 `assets/dragonsurvival/animations/` 下的 `qinglong.animation.json`、`liebel.animation.json` 和 `mo.animation.json`。

## 六、修订 rev 1（2026-12-15）实施落点

本节将 §三的同名表情建议和 §四的注入位置确定为以下实现，四类姿态范围不变。

- [ModDragonSpeciesTags](../../src/main/java/com/zonlong/beloong/registry/ModDragonSpeciesTags.java) 声明物种标签。[核心默认标签](../../src/main/resources/data/beloong/tags/dragonsurvival/dragon_species/hide_first_person_on_pose.json) 的 `values` 为空，`replace` 为 `false`。仅安装核心不会改变任何物种的显示效果。
- [ClientDragonRendererMixin](../../src/main/java/com/zonlong/beloong/mixin/dragonsurvival/ClientDragonRendererMixin.java) 用 MixinExtras 的 `@WrapWithCondition` 限定 `renderDragon` 中唯一的 `EntityRenderer.render`。保留 DS 的前置处理和后续控制流。独立骨骼计算不走该调用。
- [FirstPersonDragonVisibility](../../src/main/java/com/zonlong/beloong/client/FirstPersonDragonVisibility.java) 复用 DS 的 `RenderingUtils.isFirstPerson`、`isInInventory` 和 `Compat.displayNeck()`，并检查主相机、实体渲染器相机和 GUI 正交投影。现有 `CompatDisplayNeckMixin` 已将 FDLib 过场纳入例外。
- **旧表情规则（已由 §七取代）。** 以 DS 的七个动画常量精确匹配同名表情。有效的非叠加表情接管基础动作，只有叠加表情时仍检查基础姿态。非循环表情还要检查 `getTicksForEmote(slot)`。

## 七、修订 rev 2（2026-12-15）表情预览优先

作者使用表情轮盘测试动画。按动画名隐藏会遮住正要观察的姿势，因此取消 §三和 §六的同名匹配。**实际骑乘时隐藏龙身，主动播放同名 `sit` 表情时保留龙身。** 潜行、睡眠和快速游泳同理。

1. 按 DS 的 `common/entity/DragonEntity.java` 中 `emotePredicate` 的语义检查所有表情槽。只要任一槽有循环表情，或非循环表情剩余时间大于零，核心就暂停四类姿态隐藏。叠加表情与独占表情均生效，无需维护动画名单。
2. 最后一个表情手动停止或自然到期后，当帧按当前姿态重新判断。若仍在潜行则恢复隐藏，若已起身则继续显示。已过期且尚未清空的槽位不影响判断。
3. 仅暂停化龙核心的额外隐藏。DS 的第一人称总开关、滑翔隐藏、头颈处理和表情自带的 `third_person` 行为保持原样。物种标签不变。
