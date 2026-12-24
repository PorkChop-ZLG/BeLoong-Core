package com.zonlong.beloong.cg.instances;

import com.finderfeed.fdlib.init.FDScreenEffects;
import com.finderfeed.fdlib.systems.cutscenes.CameraPos;
import com.finderfeed.fdlib.systems.cutscenes.CurveType;
import com.finderfeed.fdlib.systems.cutscenes.CutsceneData;
import com.finderfeed.fdlib.systems.cutscenes.EasingType;
import com.finderfeed.fdlib.systems.screen.screen_effect.instances.datas.ScreenColorData;
import by.dragonsurvivalteam.dragonsurvival.common.blocks.TreasureBlock;
import com.zonlong.beloong.cg.CgAnimation;
import com.zonlong.beloong.cg.CgContext;
import com.zonlong.beloong.entity.NpcEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 东南财宝堆。演员原点在北侧，幼龙伏在南侧，最后向东看日出。 */
public final class MoTreasureRest extends CgAnimation {
    public static final String NAME = "mo_treasure_rest";

    public static boolean place(ServerPlayer player, NpcEntity mo) {
        var level = player.serverLevel();
        var north = new BlockPos(31,65,233);
        var south = north.south(2);
        var a = level.getBlockState(north);
        var b = level.getBlockState(south);
        if (!(a.getBlock() instanceof TreasureBlock) || !(b.getBlock() instanceof TreasureBlock)) return false;
        double y = north.getY() + a.getCollisionShape(level,north).max(Direction.Axis.Y);
        double feet = south.getY() + b.getCollisionShape(level,south).max(Direction.Axis.Y);
        mo.stopMoving();
        mo.teleportTo(31.5,y,233.75);
        mo.setDeltaMovement(Vec3.ZERO);
        player.setDeltaMovement(Vec3.ZERO);
        player.connection.teleport(31.5,feet,235.25,-90,0);
        return true;
    }

    @Override public String name() { return NAME; }
    @Override public String animationName() { return ""; }
    @Override public boolean facesViewerOnStart() { return true; }
    @Override public int emoteClearDelayTicks() { return 348; }
    @Override protected int viewerInvisibilityTicks(int totalTicks) { return 0; }
    @Override protected List<EmoteCue> emoteSequence() {
        return List.of(new EmoteCue(60,"sleep_start",NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD),
                new EmoteCue(112,"sleep",NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD),
                new EmoteCue(300,"sleep_end",NpcEntity.EMOTE_MODE_CG_PLAY_AND_HOLD));
    }

    private record Key(int tick, Vec3 eye, Vec3 focus) {
        Key(int tick,double x,double y,double z,double u,double v,double w) {
            this(tick,new Vec3(x,y,z),new Vec3(u,v,w));
        }
    }
    private static final List<Key> SHOTS = List.of(
            new Key(0,   -1.6,1.54,3.8, 0,.86,.65),
            new Key(60,  -.95,1.36,3.25, 0,.8,.65),
            new Key(112, -.36,1.18,3.06, .14,.46,.78),
            new Key(180, -.92,1.43,2.95, .10,.46,.83),
            new Key(260,-6.6,4.35,4.9, 1.2,3,.8),
            new Key(300,-5.8,2.8,1.6, 1.4,2.36,.8),
            new Key(348,-1.45,1.62,3.45, .05,.85,.7));
    private static Vec3 at(double tick, boolean camera) {
        Key a = SHOTS.getFirst();
        for (int i=1;i<SHOTS.size();i++) {
            Key b = SHOTS.get(i);
            if (tick <= b.tick) {
                double t = (tick-a.tick)/(b.tick-a.tick);
                double ease = t*t*(3-2*t);
                return camera ? a.eye.lerp(b.eye,ease) : a.focus.lerp(b.focus,ease);
            }
            a = b;
        }
        return camera ? a.eye : a.focus;
    }

    @Override protected CutsceneData build(CgContext ctx) {
        var data = CutsceneData.create().time(360).stopMode(CutsceneData.StopMode.AUTOMATIC)
                .moveCurveType(CurveType.LINEAR).timeEasing(EasingType.LINEAR).lookEasing(EasingType.LINEAR);
        for (CameraPos pos : ctx.track3D(360,3,t -> ctx.anchor().add(at(t,true)),
                t -> ctx.anchor().add(at(t,false)),t -> 0)) data.addCameraPos(pos);
        data.addScreenEffect(0,FDScreenEffects.SCREEN_COLOR,new ScreenColorData(0,0,0,1),1,9,10);
        data.addScreenEffect(348,FDScreenEffects.SCREEN_COLOR,new ScreenColorData(0,0,0,1),8,4,8);
        return data;
    }
}
