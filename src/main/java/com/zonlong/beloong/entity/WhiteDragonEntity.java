package com.zonlong.beloong.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 白龙娘。基础属性和行为沿用普通 NPC。 */
public final class WhiteDragonEntity extends NpcEntity {
    public WhiteDragonEntity(EntityType<? extends WhiteDragonEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected boolean blendsBackAfterAttack() {
        return true;
    }
}
