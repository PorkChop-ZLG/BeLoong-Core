package lab;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.FlightData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.server.handlers.ServerFlightHandler;
import com.finderfeed.fdbosses.content.entities.geburah.GeburahEntity;
import com.finderfeed.fdbosses.content.entities.geburah.sins.PlayerSinsHandler;
import com.finderfeed.fdbosses.content.entities.geburah.sins.attachment.*;
import com.finderfeed.fdbosses.content.entities.malkuth_boss.MalkuthEntity;
import com.finderfeed.fdbosses.content.entities.malkuth_boss.malkuth_chain.MalkuthChainEntity;
import com.finderfeed.fdbosses.content.entities.malkuth_boss.malkuth_crush.MalkuthCrushAttack;
import com.finderfeed.fdbosses.content.util.WorldBox;
import com.finderfeed.fdbosses.init.*;
import com.finderfeed.fdlib.systems.entity.action_chain.AttackInstance;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.*;

// Test-only server tick driver. No FDBosses events are cancelled or replaced.
public class Probe {
    static ServerLevel w;
    static ServerPlayer a,b;
    static double va,vb;
    static String mode;
    static int tick, particles, speeds;
    static final List<Entity> added = new ArrayList<>();
    static void log(String s) { System.out.println("FDBTEST "+w.getGameTime()+" "+s); }
    static Object call(Object o,String method,Object... args) throws Exception {
        var m=o.getClass().getDeclaredMethod(method,args.length==0?new Class<?>[0]:new Class<?>[]{AttackInstance.class});
        m.setAccessible(true);
        return m.invoke(o,args);
    }
    static <T extends Entity> T boss(EntityType<T> type,double x,double z) {
        T e=type.create(w);
        e.setPos(x,250,z);
        if(e instanceof Mob mob) mob.setNoAi(true);
        w.addFreshEntity(e);
        added.add(e);
        return e;
    }
    static ServerPlayer player(MinecraftServer s,String name,int x) throws Exception {
        var p=new ServerPlayer(s,w,new GameProfile(UUID.randomUUID(),name),ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(s,new Connection(PacketFlow.SERVERBOUND) {
            final io.netty.channel.embedded.EmbeddedChannel local=new io.netty.channel.embedded.EmbeddedChannel();
            @Override public io.netty.channel.Channel channel() {return local;}
        },p,
                CommonListenerCookie.createInitial(p.getGameProfile(),false)) {
            @Override public void send(Packet<?> packet,PacketSendListener listener) {
                if(packet instanceof ClientboundLevelParticlesPacket) particles++;
                if(packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket data
                        && data.payload().getClass().getSimpleName().equals("PlayerMovePacket")) speeds++;
            }
        };
        w.setBlockAndUpdate(new BlockPos(x,249,3),Blocks.STONE.defaultBlockState());
        p.setPos(x+.5,250,3.5);
        w.addNewPlayer(p);
        added.add(p);
        var h=DragonStateProvider.getData(p);
        var key=ResourceKey.create(DragonSpecies.REGISTRY,ResourceLocation.parse("dragonsurvival:cave_dragon"));
        h.setSpecies(p,w.registryAccess().registryOrThrow(DragonSpecies.REGISTRY).getHolderOrThrow(key));
        h.setDesiredGrowth(p,300);
        h.setGrowth(p,300,true);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(950);
        p.setHealth(p.getMaxHealth());
        var timer=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        timer.setAccessible(true);
        timer.setInt(p,0);
        p.setOnGround(true);
        return p;
    }
    static void move(ServerPlayer p,double dx,double dy) {
        p.connection.resetPosition();
        p.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(p.getX()+dx,p.getY()+dy,p.getZ(),false));
    }
    static PlayerSins sins(ServerPlayer p) { return PlayerSins.getPlayerSins(p); }
    static void declare(ServerPlayer p) {
        PlayerSinsHandler.setActiveSins(p,new ArrayList<>(List.of(new ActivePlayerSinInstance(
                GeburahSins.JUMPING_SIN.get(),new WorldBox(w.dimension(),p.getBoundingBox().inflate(70)),0))));
    }
    static final java.util.function.Consumer<net.neoforged.neoforge.event.tick.EntityTickEvent.Pre> freeze = event->{
        if (added.contains(event.getEntity()) && !(event.getEntity() instanceof ServerPlayer)) event.setCanceled(true);
    };
    static void finish() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(freeze);
        Hook.action=null;
        for(var e:added) {
            if(e instanceof ServerPlayer p) w.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
            else e.discard();
        }
        added.clear();
    }
    static void descend(ServerPlayer p,double v) {
        if (p.getY()+v<=250) {
            p.connection.resetPosition();
            p.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(p.getX(),250,p.getZ(),true));
        } else move(p,0,v);
    }

    static void returnTrip() throws Exception {
        if (tick==13) {
            Class.forName("artifacts.component.ability.DoubleJump").getMethod("jump",net.minecraft.world.entity.player.Player.class).invoke(null,a);
            va=a.getDeltaMovement().y;
            log("second jump speed="+va);
        }
        descend(a,va);
        descend(b,vb);
        va=(va-.08)*.98;
        vb=(vb-.08)*.98;
        for (var p:List.of(a,b)) net.neoforged.neoforge.event.EventHooks.firePlayerTickPost(p);
        if (tick==20) {
            var m=BossEntities.MALKUTH.get().create(w);
            m.setPos(7,250,9);
            log("double height="+(a.getY()-250)+" targets="+call(m,"getPullAndPunchTargets"));
        }
        if (tick==45) {
            log("return ground="+a.onGround()+","+b.onGround()+" knight="+b.hasEffect(BossEffects.MARK_OF_A_KNIGHT)+" coward="+b.hasEffect(BossEffects.MARK_OF_A_COWARD));
            finish();
        }
    }

    static void step() throws Exception {
        tick++;
        if(tick==1) {
            a.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(.42);
            b.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(1.11);
        }
        if(mode.equals("return") && tick>12) {returnTrip();return;}
        if(tick<=12) {
            if(tick==1 && mode.equals("forced")) {
                var attack=MalkuthCrushAttack.summon(w,a.position().add(0,-.1,0),1);
                added.add(attack);
                call(attack,"doDamage");
                va=a.getDeltaMovement().y;
                log("ground crush speed="+va);
            }
            move(a,0,va);
            move(b,mode.equals("control")?2.4:0,vb);
            if(tick==4 && mode.equals("control")) {
                var flight=FlightData.getData(a);
                flight.hasFlight=true;flight.areWingsSpread=true;
            }
            if(tick==1) {
                if(!mode.equals("forced")) va=a.getDeltaMovement().y;
                vb=b.getDeltaMovement().y;
                log("jump v="+va+","+vb+" sins="+sins(a).getSinnedTimes()+","+sins(b).getSinnedTimes()+" cd="+sins(b).getSinGainCooldown());
            }
            va=(va-.08)*.98;
            vb=(vb-.08)*.98;
        }
        // Test connections have no packet listener tick loop. Deliver the usual player Post once per server tick.
        for (var p:List.of(a,b)) net.neoforged.neoforge.event.EventHooks.firePlayerTickPost(p);
        if(tick!=12) return;

        if(mode.equals("return")) return;
        a.tickCount=b.tickCount=120;
        if(mode.equals("control")) {
            FlightData.getData(a).areWingsSpread=true;
            log("DS flying="+ServerFlightHandler.isFlying(a)+" x2="+b.getX());
        }
        log("heights="+(a.getY()-250)+","+(b.getY()-250)+" clock=120");
        sins(b).setSinGainCooldown(0); // expose even a second request masked by the 40-tick cooldown
        for(var p:List.of(a,b)) GeburahEntity.Events.handleSinnerEffect(new PlayerTickEvent.Pre(p));
        MalkuthEntity.Events.livingTick(new PlayerTickEvent.Post(b));
        log("after height sins="+sins(a).getSinnedTimes()+","+sins(b).getSinnedTimes()+" knight="+b.hasEffect(BossEffects.MARK_OF_A_KNIGHT)+" coward="+b.getEffect(BossEffects.MARK_OF_A_COWARD));
        var c=BossEntities.CHESED.get().create(w);
        c.setPos(5,250,10);c.tickCount=5;
        a.invulnerableTime=0;
        particles=0;
        float hp=a.getHealth();
        call(c,"electrifiedAir");
        log("jump hp="+hp+"->"+a.getHealth()+" particles="+particles);
        var m=boss(BossEntities.MALKUTH.get(),7,9);
        m.setTarget(a);
        log("jump punch="+call(m,"checkCanPunch")+" targets="+call(m,"getPullAndPunchTargets"));
        if(!mode.equals("test")) {
            finish();
            return;
        }
        a.invulnerableTime=0;
        speeds=0;
        var crush=MalkuthCrushAttack.summon(w,a.position().add(0,-.1,0),1);
        added.add(crush);
        call(crush,"doDamage");
        log("crush move="+a.getDeltaMovement()+" packets="+speeds+" punch="+call(m,"checkCanPunch")+" mixed="+call(m,"getPullAndPunchTargets"));
        AttackInstance inst=new AttackInstance("pull",null);
        call(m,"pullAndPunch",inst);
        inst.tick=10;
        call(m,"pullAndPunch",inst);
        var chains=w.getEntitiesOfClass(MalkuthChainEntity.class,m.getBoundingBox().inflate(30));
        added.addAll(chains);
        double before=a.distanceTo(m);
        for(int i=1;i<=21;i++) for(var chain:chains) {
            chain.tickCount=i;chain.tick();
            for(var rider:chain.getPassengers()) chain.positionRider(rider);
        }
        log("chains="+chains.size()+" riding="+a.isPassenger()+","+b.isPassenger()+" distance="+before+"->"+a.distanceTo(m));
        a.invulnerableTime=0;
        hp=a.getHealth();
        speeds=0;
        inst.tick=25;call(m,"pullAndPunch",inst);
        inst.tick=40;call(m,"pullAndPunch",inst);
        log("punch hp="+hp+"->"+a.getHealth()+" ejected="+!a.isPassenger()+" move="+a.getDeltaMovement()+" packets="+speeds+" blind="+a.hasEffect(MobEffects.BLINDNESS)+" cd="+m.pullAndPunchCooldown);
        finish();
    }
    public static void run(Object host,String cmd) throws Exception {
        var s=(MinecraftServer)host;
        w=s.overworld();
        if(cmd.equals("stop")) { s.halt(false);return; }
        mode=cmd;
        log("start "+mode);
        for(int x=0;x<=2;x++) {
            w.setChunkForced(x,0,true);
            w.getChunk(x,0);
        }
        if(cmd.equals("warm"))return;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(freeze);
        try {
            boss(BossEntities.GEBURAH.get(),7,12);
            boss(BossEntities.MALKUTH_BOSS_SPAWNER.get(),7,14);
            a=player(s,"JumpOne",3);b=player(s,"JumpTwo",11);
            if (!w.getEntitiesOfClass(ServerPlayer.class,a.getBoundingBox().inflate(10)).contains(a))
                throw new IllegalStateException("Warm the arena chunks before running the scenario");
            a.addEffect(new MobEffectInstance(BossEffects.SINNER,200));
            b.addEffect(new MobEffectInstance(BossEffects.SINNER,200));
            b.addEffect(new MobEffectInstance(BossEffects.MARK_OF_A_KNIGHT,200));
            declare(b);
            if(mode.equals("limit")) {
                declare(a);
                sins(a).setSinnedTimes(6);
                a.setHealth(10);a.invulnerableTime=0;
                move(a,0,.96);
                log("seventh hp="+a.getHealth()+" dead="+a.isDeadOrDying());
                finish();return;
            }
            va=.96;vb=1.65;
            Hook.action=()->{try{step();}catch(Throwable t){finish();throw new RuntimeException(t);}};
            step();
        } catch(Throwable t) {finish();throw t;}
    }
}
