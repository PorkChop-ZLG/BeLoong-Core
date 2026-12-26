# 序章商店旧档兼容与教学材料

作者 2026-12-26 确认复用服务端登录事件，要求旧玩家能使用普通商品，序章结束后两件教学材料上锁。与[原教程设计](2026-12-24-npc-prologue-tutorial-design.md)冲突的两处以本页为准。

## 登录补偿

旧版已有两个进度，后来的 `beloong:prologue/unlock_shop` 只会在新授予时执行。旧玩家即使没有新版剧情书签也可能已经完成教程。

[StoryTutorial.enter](../../src/main/java/com/zonlong/beloong/npcstory/StoryTutorial.java) 保留登录时清除过期盾牌权限的处理。本人已有 `beloong_prologue_complete` 时跳过进度查询。否则只要 `beloong:beloong/finish_beginner_tutorial` 或 `beloong:beloong/skip_beginner_tutorial` 任一完成，调用 ViScriptShop 的 addStageFlag 补同一标记。既不重授进度、经验和龙币，也不写入剧情书签。无定时任务，无额外迁移标记。若管理员只撤销商店标记，下次登录会根据仍有的进度恢复。

## 权限边界 · rev 22

2026-12-26 作者将序章锁扩展到龙宫收购和兑换。三类商品均按玩家检查，普通商品显示「完成序章或跳过新手教程后解锁」。保留分类入口，避免阻断教学盾牌出售。

| 商品 | 开放条件 |
|---|---|
| 龙宫商店中其余 36 件 | 已有永久标记 |
| 龙宫收购除盾牌外 30 件 | 已有永久标记 |
| 龙宫兑换全部 8 件 | 已有永久标记 |
| 橡木木板 `bb47748e-c28d-46a0-8e75-2d288ed9e6fa` | 没有永久标记 |
| 铁锭 `9c75fdef-955d-423b-a285-11b291fc52f9` | 没有永久标记 |
| 盾牌收购 `9378804c-e4e4-4e43-a47f-8e56e2321314` | 拥有临时标记 `beloong_prologue_sell_shield` |

材料使用 ViScriptShop 的单标记 NOT 规则。首次严格采购仍按成交累计 6 木板、1 铁锭，买齐后直至结算仍可补买。若照搬盾牌的成交即撤，玩家在合成前丢失材料将无法补买。两件材料仅限原教学条目，其他分类同物品不变。盾牌在有效的出售教学期间临时开放，成交一面写入 sold 并收回权限，退出或离开有效教学也会清理。未成交重进该幕才会重新开放。

已核对本机 ViScriptShop 1.2.5fix 及其内嵌 ViScriptLib 1.2.1。参考 [MerchantFlagGroup](D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/gui/data/MerchantFlagGroup.java#L50) 和 [BuyMerchantPayload](D:/Minecraft/开源模组参考文件/ViScriptShop/src/main/java/com/viscriptshop/network/c2s/BuyMerchantPayload.java#L129)。商品条件在服务端成交前检查，保留带锁可见。沿用现有标记同步与启动重载，不改变库存和协议。
