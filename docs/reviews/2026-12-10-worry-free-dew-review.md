# 忘忧露代码审查

审查范围为提交 `6345dd3`。核对饮用、技能增补、等级和冷却更新、双端同步，以及注册、模型和本地化。本轮由主智能体直接审阅。

## 重要

1. **施法期间饮用会重建客户端技能实例。** `WorryFreeDewItem.java:200` 即使技能列表已是最新，也会向玩家发整份 `SyncMagicData`。DS 的重建过程不保留主动技能实例的 `isActive` 与 `currentTick`。例如按住灵愈同时饮完忘忧露，服务端实例还能继续施法。随后松键，客户端重建的实例可能不进入冷却，服务端原实例仍按正常施法进入冷却。建议在施法收尾后发送全量同步，完全无变更时跳过该包。[忘忧露实现](/D:/Minecraft/BeLoong-Core/src/main/java/com/zonlong/beloong/item/effect/WorryFreeDewItem.java:200) · [DS 全量包处理](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/network/magic/SyncMagicData.java:21) · [DS 停施法](/D:/Minecraft/开源模组参考文件/DragonSurvival/src/main/java/by/dragonsurvivalteam/dragonsurvival/registry/attachments/MagicData.java:388)

## 验证

`compileJava --rerun-tasks --no-build-cache` 退出码 0，编译告警 0。语言键、占位符与颜色一致，物品模型路径与 16×16 RGBA 贴图匹配。

## 未能验证

未实机复现饮用与施法重叠。本项结论来自当前提交及其直接调用的 DS 源码。
