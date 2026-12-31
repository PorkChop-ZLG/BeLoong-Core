# 锻造台龙模型预览修复设计

适用于化龙核心 1.1.10、龙之生存 2.0.78、GeckoLib 4.9.6 和 Minecraft 1.21.1。

## 原因

龙之生存的 `SmithingScreenMixin` 在 `renderBg` 中将盔甲架替换为虚拟龙，设置身体朝向 210°、俯仰 25°，未同步上一刻的角度。其 `DragonRenderer.actuallyRender` 对物品栏预览使用实时帧进度。GeckoLib 用前后两刻身体朝向做最短角度插值，上一刻保持 0° 时每刻都会重复一段 150° 的旋转。

## 实现与升级复核

[客户端 Mixin](../../src/main/java/com/zonlong/beloong/mixin/minecraft/SmithingScreenDragonPreviewMixin.java) 仅包装 `SmithingScreen.renderBg` 内的 `InventoryScreen.renderEntityInInventory`。优先级 900，读取龙之生存修改第 8 个实参后的实体。普通盔甲架直接绘制。对龙实体，暂时将 `yBodyRotO`、`xRotO` 对齐当前角度，并在 `finally` 中恢复。实时帧进度、坐姿动画和装备预览继续交给原渲染链。

升级时核对两个方法的描述符、龙之生存的 `@ModifyArg(index = 7)` 和渲染顺序。若上游已同步角度，复核后移除本补丁及客户端注册。
