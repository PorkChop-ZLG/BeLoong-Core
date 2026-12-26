# 序章商店旧档兼容与教学材料

现行 rev 23 · 2026-12-26。按作者裁定保留旧档登录补偿，统一三件教学商品的权限，提前交易也计入教学。取代[原教程设计](2026-12-24-npc-prologue-tutorial-design.md)中仅在指定教学幕记录交易和临时授予盾牌权限的规则。

## 登录补偿

旧版已有两个进度，后来的 `beloong:prologue/unlock_shop` 只会在新授予时执行。旧玩家即使没有新版剧情书签也可能已经完成教程。

[StoryTutorial.enter](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java) 在已有 `beloong_prologue_complete` 时跳过进度查询。否则只要 `beloong:beloong/finish_beginner_tutorial` 或 `beloong:beloong/skip_beginner_tutorial` 任一完成，调用 ViScriptShop 的 addStageFlag 补同一标记。保留原进度、经验、龙币及剧情书签。无定时任务，无额外迁移标记。若管理员只撤销商店标记，下次登录会根据仍有的进度恢复。

## 权限边界 · rev 23

2026-12-26 作者将序章锁扩展到龙宫收购和兑换。三类商品均按玩家检查，普通商品显示「完成序章或跳过新手教程后解锁」。保留分类入口，避免阻断教学盾牌出售。

| 商品 | 开放条件 |
|---|---|
| 龙宫商店中其余 36 件 | 已有永久标记 |
| 龙宫收购除盾牌外 30 件 | 已有永久标记 |
| 龙宫兑换全部 8 件 | 已有永久标记 |
| 橡木木板 `bb47748e-c28d-46a0-8e75-2d288ed9e6fa` | 没有永久标记 |
| 铁锭 `9c75fdef-955d-423b-a285-11b291fc52f9` | 没有永久标记 |
| 盾牌收购 `9378804c-e4e4-4e43-a47f-8e56e2321314` | 没有永久标记 |

三件均使用单标记 NOT 规则。保留原价格、补货与个人库存，盾牌原有临时标记即使残留也不再参与判断。仅放宽权限会让提前售盾的玩家耗掉个人库存且没有出售记录，故同步修改核心。

已核对本机 ViScriptShop 1.2.5fix 及其内嵌 ViScriptLib 1.2.1。参考 [MerchantFlagGroup](D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/MerchantFlagGroup.java#L50) 和 [BuyMerchantPayload](D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/network/c2s/BuyMerchantPayload.java#L129)。商品条件在服务端成交前检查，保留带锁可见。沿用现有标记同步与启动重载，不改变库存和协议。

## 修订 rev 23 · 2026-12-26 · 提前成交

- 仅处理本人在 beloong 商店的 BuySuccess。序章书签存在、幕号非空且未结束时，按两份教学定义的分类和商品 ID 匹配各行，含非教学幕与混合订单。沿用玩家原有 tutorial 记录，跨切幕、重登和分身租约保留。不会从背包或更新前未记录的交易倒推。
- 木板与铁锭累计封顶 6、1。首次严格采购只限尚欠数量，同时允许盾牌收购。买齐后可自由补买。售盾与材料完成分别记账，不代替合成或真实排斥。若已卖掉唯一的盾牌且尚未排斥，引导再做一面。售盾所得 10 龙币足以按原价补齐一套材料。
- 保留末的对话、白龙区域和原有演出。已成交且离开区域则提示返回，已完成排斥且已出售时直接提示找末。旧客户端仍使用旧界面限制，可能缺少新增提示翻译。新旧端网络包、注册内容和版本保持一致。
