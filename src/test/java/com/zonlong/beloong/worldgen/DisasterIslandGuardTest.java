package com.zonlong.beloong.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import static com.zonlong.beloong.worldgen.DisasterIslandGuard.coversSurface;
import static org.junit.jupiter.api.Assertions.*;

class DisasterIslandGuardTest {
    // 烬冠岛验收存档中的实际三维边界。
    private static final BoundingBox ARENA = new BoundingBox(-384, 221, -1009, -237, 386, -846);
    private static final List<BoundingBox> BOXES = List.of(ARENA);

    @Test void snowUsesSupportIncludingSwordTip() {
        assertTrue(coversSurface(BOXES, new BlockPos(-237, 387, -846), true));
        assertTrue(coversSurface(BOXES, new BlockPos(-384, 222, -1009), true));
        assertFalse(coversSurface(BOXES, new BlockPos(-237, 388, -846), true));
        assertFalse(coversSurface(BOXES, new BlockPos(-384, 221, -1009), true));
    }

    @Test void iceUsesWaterCellAtBothBoundaries() {
        assertTrue(coversSurface(BOXES, new BlockPos(-384, 221, -1009), false));
        assertTrue(coversSurface(BOXES, new BlockPos(-237, 386, -846), false));
        assertFalse(coversSurface(BOXES, new BlockPos(-237, 387, -846), false));
        assertFalse(coversSurface(BOXES, new BlockPos(-384, 220, -1009), false));
    }

    @Test void ignoresGroundUnderIslandAndNeighbouringColumns() {
        for (boolean snow : new boolean[]{false, true}) {
            assertFalse(coversSurface(BOXES, new BlockPos(-300, 63, -900), snow));
            assertFalse(coversSurface(BOXES, new BlockPos(-385, 300, -900), snow));
            assertFalse(coversSurface(BOXES, new BlockPos(-300, 300, -845), snow));
            assertFalse(coversSurface(List.of(), new BlockPos(-300, 300, -900), snow));
        }
    }

    @Test void disjointIslandsDoNotProtectGapOrMutateCursor() {
        var both = List.of(new BoundingBox(-350, 112, -950, -250, 154, -850), ARENA);
        var cursor = new BlockPos.MutableBlockPos(-300, 300, -900);
        assertTrue(coversSurface(both, cursor, true));
        assertEquals(300, cursor.getY());
        cursor.setY(200);
        assertFalse(coversSurface(both, cursor, true));
        assertFalse(coversSurface(both, cursor, false));
    }
}
