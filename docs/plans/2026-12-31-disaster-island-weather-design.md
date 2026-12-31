# 天灾空岛自然积雪与结冰保护

2026-12-31，用户确认 C+A+B。天灾维度沿用 [BWG 结构保护名单](2026-12-30-disaster-bwg-island-protection-design.md)，包含灾变八座和逆卡巴拉三座，寒冰监狱也在内。其雪景留给后续建筑设计。整合包维护 `#beloong:protected_disaster_islands`，核心不另设开关。

## 入口与范围

Minecraft 1.21.1 的 `SnowAndFreezeFeature.place` 在生成时铺雪和冻水，`ServerLevel.tickPrecipitation` 在运行时处理降水和结冰。两者都调用 `Biome.shouldSnow(LevelReader, BlockPos)`。结冰的两参数方法委托给三参数 `Biome.shouldFreeze(LevelReader, BlockPos, boolean)`。只拦后者即可覆盖两条路径及使用同一判定的湖泊生成。升级时复核这三个签名、重载委托和调用点。

[DisasterIslandWeatherMixin](../../src/main/java/com/zonlong/beloong/mixin/minecraft/DisasterIslandWeatherMixin.java) 在上述两个判定返回时保留所有否决结果。原判定为真时，仅对天灾的生成区域和服务端世界查询有效结构起点。以完整三维包围盒为界，含边界和盒内空隙。雪层检查脚下支撑格，覆盖超过最高点一格的雪。水检查原水格。盒外与岛下地形继续遵循原判定。

保留降雪画面、天气、手动放置和模板自带的雪与冰。未处理直接写方块的其他机制，不清理已有积雪或冰。旧档不会因此丢失玩家的雪景。全局调整群系与游戏规则会影响自然地形，定期清扫还会误删装饰。

## 区块读取

[DisasterIslandGuard](../../src/main/java/com/zonlong/beloong/worldgen/DisasterIslandGuard.java) 依据目标区块引用解析受保护结构。生成线程只缓存上次查询的生成区域与区块的包围盒列表，区域使用弱引用。运行时读取就绪目标区块，并用 NeoForge 开放的 `ChunkMap.getVisibleChunkIfPresent` 查询可见起点的 `STRUCTURE_STARTS` 结果。不申请票据或等待异步生成。暂时缺失的引用跳过，本次无法确认保护时沿用原判定，因此极端加载边缘仍可能出现少量自然雪冰。原 BWG 拱门和圆石柱的冲突处理保持不变。
