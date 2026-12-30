package lab;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.*;
import by.dragonsurvivalteam.dragonsurvival.network.syncing.SyncComplete;
import by.dragonsurvivalteam.dragonsurvival.network.magic.SyncMagicData;
import com.zonlong.beloong.registry.ExecuteCooldown;
import com.zonlong.beloong.registry.ModMobEffects;
import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
/** Isolated server, invoked at tick start by the test-only agent. */
public class Probe {
    static ServerLevel w;
    static ServerPlayer a;
    static MagicData m;
    static DragonAbilityInstance heal, exec, star;
    static Cow cow;
    static int ticks, cooldownPackets;
    static void log(String msg) {System.out.println("SKILL "+w.getGameTime()+" "+msg);}
    static DragonAbilityInstance learn(String id,int n) {
        var k=ResourceKey.create(DragonAbility.REGISTRY,ResourceLocation.parse(id));
        var v=new DragonAbilityInstance(w.registryAccess().registryOrThrow(DragonAbility.REGISTRY).getHolderOrThrow(k),n);
        m.getAbilities().put(k,v);
        return v;
    }
    static ServerPlayer caster(MinecraftServer s) {
        var caster=s.getPlayerList().getPlayerByName("TryCaster");
        return caster!=null ? caster : s.getPlayerList().getPlayers().getFirst();
    }
    static ServerPlayer player(MinecraftServer s) {
        var p=new ServerPlayer(s,w,new GameProfile(UUID.randomUUID(),"LabDragon"),ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(s,new Connection(PacketFlow.SERVERBOUND),p,
                CommonListenerCookie.createInitial(p.getGameProfile(),false)) {
            @Override public void send(Packet<?> packet,PacketSendListener listener) {
                if (packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket data
                        && data.payload() instanceof by.dragonsurvivalteam.dragonsurvival.network.syncing.SyncCooldown)
                    cooldownPackets++;
            }
        };
        p.setPos(3,250,3);
        return p;
    }
    static void sync() {
        var h=DragonStateProvider.getData(a);
        PacketDistributor.sendToPlayer(a,new SyncComplete(a.getId(),h.serializeNBT(a.registryAccess())));
        PacketDistributor.sendToPlayer(a,new SyncMagicData(m.serializeNBT(a.registryAccess())));
    }
    static void status(String tag) {
        log(tag+" hp="+a.getHealth()+" mana="+m.getAvailableMana()+" cast="+m.isCasting()+" t="+heal.getCurrentTick()+
            " healCD="+heal.cooldown()+" execCD="+exec.cooldown()+" remaining="+ExecuteCooldown.remaining(a)+
            (cow==null?"":" cow="+cow.getHealth()+"/"+cow.getMaxHealth()+" age="+cow.tickCount+" mark="+cow.getEffect(ModMobEffects.EXECUTE_THRESHOLD)+" owner="+(cow.hasEffect(ModMobEffects.EXECUTE_THRESHOLD)?((by.dragonsurvivalteam.dragonsurvival.util.AdditionalEffectData)cow.getEffect(ModMobEffects.EXECUTE_THRESHOLD)).dragonSurvival$getApplier(w):null)+" usable="+exec.isUsable()));
    }
    static void damage(LivingDamageEvent.Post e) {
        if(e.getEntity()==cow||e.getEntity()==a)
            log("post "+e.getSource().getMsgId()+" final="+e.getNewDamage()+" hp="+e.getEntity().getHealth());
    }
    static void setup(MinecraftServer s,boolean real,boolean libra,int level) throws Exception {
        a=real?caster(s):player(s);
        log("dimension="+a.serverLevel().dimension()+" same="+(a.serverLevel()==w));
        w=a.serverLevel();
        var h=DragonStateProvider.getData(a);
        var id=ResourceLocation.parse(net.neoforged.fml.ModList.get().isLoaded("star_dragon") ? "star_dragon:star_dragon":"dragonsurvival:cave_dragon");
        var species=w.registryAccess().registryOrThrow(DragonSpecies.REGISTRY).getHolderOrThrow(ResourceKey.create(DragonSpecies.REGISTRY,id));
        h.setSpecies(a,species);
        h.setDesiredGrowth(a,300);
        h.setGrowth(a,300,true);
        m=MagicData.getData(a);
        m.setCurrentSpecies(a,species.getKey());
        m.getAbilities().clear();
        heal=learn("beloong:life_heal",6);
        exec=learn("beloong:execute",level);
        m.moveAbilityToSlot(heal.key(),0);
        m.setCurrentMana(a,999);
        if(libra) {
            star=learn("star_dragon:constellation_passive",5);
            var field=Class.forName("com.tangwenjun.stardragon.init.ModAttachments").getField("CONSTELLATION");
            @SuppressWarnings("unchecked")
            var type=(AttachmentType<Integer>)((Supplier<?>)field.get(null)).get();
            a.setData(type,6);
        }
        if(real) sync();
        a.getAttribute(Attributes.MAX_HEALTH).setBaseValue(400);
        a.setHealth(20);
        var spawn=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        spawn.setAccessible(true);
        spawn.setInt(a,0);
        a.invulnerableTime=0;
        a.setAbsorptionAmount(0);
        ExecuteCooldown.mark(a,0);
        status("setup level="+exec.level()+" castTime="+heal.value().activation().getCastTime(6)+" total="+exec.value().activation().getCooldown(level));
    }
    static void target(float hp) {
        cow=new Cow(EntityType.COW,w);
        cow.setPos(a.getX()+1,a.getY()+1,a.getZ());
        cow.setNoAi(true);cow.setNoGravity(true);cow.setPersistenceRequired();
        w.setChunkForced(cow.chunkPosition().x,cow.chunkPosition().z,true); w.getChunkAt(cow.blockPosition());
        if(!w.addFreshEntity(cow))throw new AssertionError("spawn");
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        cow.setHealth(hp);
        cow.hurt(a.damageSources().playerAttack(a),1);
        status("hit");
    }
    static void check(boolean ok,String label) {
        log((ok?"PASS ":"FAIL ")+label);
        if(!ok) throw new AssertionError(label);
    }
    static void healing(MinecraftServer s)throws Exception {
        for (int step:new int[]{1,50,99,100,101,110,120}) {
            setup(s,false,false,16);
            check(m.attemptCast(a,0),"begin "+step);
            for(int i=1;i<=step;i++) heal.tick(a);
            status("before hit "+step);
            check(a.getHealth()==20+(step<100?0:(1+(step-100)/10)*50),"health "+step);
            check(Math.abs(m.getAvailableMana()-(step<100?65:60-(step-100)*0.5))<0.01,"mana "+step);
            a.hurt(a.damageSources().generic(),1);
            status("interrupted "+step);
            check(!m.isCasting()&&heal.cooldown()==1200,"interrupt "+step);
            m.stopCasting(a,heal);
            for(int i=0;i<1199;i++)heal.tickCooldown(a);
            check(!m.attemptCast(a,0)&&heal.cooldown()==1,"early "+step);
            heal.tickCooldown(a);
            check(m.attemptCast(a,0),"ready "+step);
            m.stopCasting(a);
        }
        for(int step:new int[]{99,100,111}) {
            setup(s,false,false,16);
            m.attemptCast(a,0);
            for(int i=1;i<=step;i++) heal.tick(a);
            m.stopCasting(a);
            check(!m.isCasting()&&heal.cooldown()==(step<100?0:1200),"release "+step);
        }
        setup(s,false,false,16);
        a.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);
        a.setAbsorptionAmount(10);
        m.attemptCast(a,0);
        heal.tick(a);
        a.hurt(a.damageSources().generic(),1);
        check(a.getHealth()==20&&heal.cooldown()==1200,"absorbed interrupt");
        setup(s,false,false,16);
        m.setCurrentMana(a,5);
        m.attemptCast(a,0);
        for(int i=0;i<=100;i++)heal.tick(a);
        check(!m.isCasting()&&heal.cooldown()==1200,"exhausted");
        setup(s,false,false,16);
        a.setHealth(a.getMaxHealth());
        m.attemptCast(a,0);
        for(int i=0;i<110;i++)heal.tick(a);
        check(a.getHealth()==a.getMaxHealth()&&m.getAvailableMana()==55,"full");
        log("healing complete");
    }
    static void cases(MinecraftServer s,int i)throws Exception {
        String[] scenarios={"above","equal","below","direct","sameTick","extra","fullyAbsorbed","ordinaryKill",
                "healed","removed","self","disabled","twoHits","twoTargets","deny","low","team","weak","newMax","dot"};
        if(i==scenarios.length){Hook.action=null;log("cases complete");return;}
        String mode=scenarios[i];
        setup(s,false,false,mode.equals("low")?1:16);
        log("case "+mode);
        float hp=switch(mode){
            case "above" -> 202;
            case "equal" -> 201;
            case "ordinaryKill" -> 1;
            case "low" -> 49;
            case "direct","sameTick","extra","fullyAbsorbed","self","team","weak","newMax","dot" -> 351;
            default -> 200;
        };
        target(hp);
        Cow first=cow;
        cow.invulnerableTime=0;
        switch(mode) {
            case "direct" -> cow.setHealth(185);
            case "sameTick" -> {cow.hurt(a.damageSources().generic(),1); cow.setHealth(185);}
            case "extra" -> {cow.setHealth(185); cow.hurt(a.damageSources().generic(),1);}
            case "fullyAbsorbed" -> {
                cow.setHealth(185);
                cow.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);
                cow.setAbsorptionAmount(10);
                cow.hurt(a.damageSources().generic(),1);
                check(cow.getHealth()==185,"no hp lost");
            }
            case "healed" -> cow.setHealth(250);
            case "removed" -> cow.removeEffect(ModMobEffects.EXECUTE_THRESHOLD);
            case "disabled" -> exec.setDisabled(a,true,true);
            case "self" -> {a.hurt(a.damageSources().playerAttack(a),1);check(!a.hasEffect(ModMobEffects.EXECUTE_THRESHOLD),"no self mark");}
            case "twoHits" -> cow.hurt(a.damageSources().generic(),1);
            case "twoTargets" -> target(180);
            case "deny" -> cow.setInvulnerable(true);
            case "newMax" -> cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(2000);
            case "dot" -> {cow.setHealth(185);cow.hurt(a.damageSources().inFire(),1);}
            case "team","weak" -> {
                var other=player(s);
                if(mode.equals("weak")){
                    var magic=MagicData.getData(other);
                    magic.setCurrentSpecies(other,DragonStateProvider.getData(a).speciesKey());
                    magic.getAbilities().put(exec.key(),new DragonAbilityInstance(exec.ability(),1));
                }
                cow.setHealth(185);
                cow.hurt(other.damageSources().playerAttack(other),1);
            }
        }
        Hook.action=()->{
            status(mode);
            boolean executed=switch(mode){
                case "below","extra","twoHits","twoTargets","low","team","weak","dot"->true;
                default->false;
            };
            boolean charged=executed||mode.equals("deny");
            check((!first.isAlive())==(executed||mode.equals("ordinaryKill"))
                    &&ExecuteCooldown.remaining(a)==(charged?(mode.equals("low")?2400:1200):0)
                    &&exec.cooldown()==ExecuteCooldown.remaining(a),mode);
            if(charged)check(!first.hasEffect(ModMobEffects.EXECUTE_THRESHOLD),"mark consumed");
            if(mode.equals("twoTargets"))check(cow.isAlive(),"shared cooldown");
            first.discard();cow.discard();
            try { cases(s,i+1); } catch(Exception e) {throw new RuntimeException(e);}
        };
    }
    static void boss(){
        var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse("mowziesmobs:ferrous_wroughtnaut"));
        var mob=(Mob)type.create(w);
        mob.setPos(a.getX(),a.getY(),a.getZ()+3);
        mob.setNoAi(true);mob.setNoGravity(true);
        w.addFreshEntity(mob);
        mob.setHealth(mob.getMaxHealth()*0.15f);
        try {
            var field=mob.getClass().getField("vulnerable");
            field.setBoolean(mob,true);
            mob.yBodyRot=0;
            mob.hurt(a.damageSources().playerAttack(a),5);
            field.setBoolean(mob,false);
        } catch(Exception ex){throw new RuntimeException(ex);}
        log("boss "+mob+" health="+mob.getHealth()+" mark="+mob.hasEffect(ModMobEffects.EXECUTE_THRESHOLD));
        Hook.action=()->{
            log("boss after health="+mob.getHealth()+" cooldown="+ExecuteCooldown.remaining(a));
            check(mob.isAlive()&&!mob.hasEffect(ModMobEffects.EXECUTE_THRESHOLD)&&ExecuteCooldown.remaining(a)==1200,"boss refused");
            mob.discard();Hook.action=null;
        };
    }
    static void guards(MinecraftServer s) throws Exception {
        setup(s,false,false,16);
        var source=a.damageSources().playerAttack(a);
        var mark=ModMobEffects.EXECUTE_THRESHOLD;
        var pet=new net.minecraft.world.entity.animal.Wolf(EntityType.WOLF,w);
        pet.setOwnerUUID(a.getUUID());
        pet.hurt(source,1);
        check(!pet.hasEffect(mark),"own pet");
        var summon=new Cow(EntityType.COW,w);
        summon.getData(by.dragonsurvivalteam.dragonsurvival.registry.attachments.DSDataAttachments.SUMMON).setOwnerUUID(a);
        summon.hurt(source,1);
        check(!summon.hasEffect(mark),"own summon");
        var friend=new Cow(EntityType.COW,w);
        var board=w.getScoreboard();
        var team=board.addPlayerTeam("guard"+w.getGameTime());
        team.setAllowFriendlyFire(false);
        board.addPlayerToTeam(a.getScoreboardName(),team);
        board.addPlayerToTeam(friend.getScoreboardName(),team);
        try {
            friend.hurt(source,1);
            check(!friend.hasEffect(mark),"team mob");
        } finally {board.removePlayerTeam(team);}
        var other=player(s);
        var timer=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
        timer.setAccessible(true);
        timer.setInt(other,0);
        boolean initial=s.isPvpAllowed();
        try {
            for(boolean enabled:new boolean[]{false,true}){
                s.setPvpAllowed(enabled);
                other.invulnerableTime=0;
                other.hurt(source,1);
                check(other.hasEffect(mark)==enabled,"pvp "+enabled);
            }
        } finally {s.setPvpAllowed(initial);}
        check(m.attemptCast(a,0),"guards start");
        var handler=new com.zonlong.beloong.ability.LifeHealInterruptHandler();
        for(int amount:new int[]{0,1}){
            var damage=new net.neoforged.neoforge.common.damagesource.DamageContainer(a.damageSources().generic(),amount);
            var incoming=new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(a,damage);
            if(amount==1)incoming.setCanceled(true);
            handler.onIncomingDamage(incoming);
            check(m.isCasting()&&heal.cooldown()==0,"ignored damage "+amount);
        }
        m.stopCasting(a);
        ExecuteCooldown.mark(a,1200);
        var next=new Cow(EntityType.COW,w);
        next.hurt(source,1);
        check(!next.hasEffect(mark),"cannot mark on cooldown");
        log("guards complete");
    }
    public static void run(Object host,String cmd)throws Exception{
        var s=(MinecraftServer)host;
        w=s.overworld();
        Hook.action=null;
        log("request "+cmd);
        if(cmd.equals("edges")) {
            setup(s,false,false,16);
            // A controlled victim rejects normal status effects and caps execute damage.
            var capped=new Cow(EntityType.COW,w) {
                @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
                    return false;
                }
                @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource src,float damage) {
                    return super.hurt(src,Math.min(5,damage));
                }
            };
            capped.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            capped.setHealth(200);
            capped.hurt(a.damageSources().playerAttack(a),1);
            check(capped.hasEffect(ModMobEffects.EXECUTE_THRESHOLD),"immune marked");
            var firstOwner=a;
            setup(s,false,false,16);
            target(200);
            var moved=cow;
            a.setServerLevel(s.getLevel(net.minecraft.world.level.Level.NETHER));
            var movedOwner=a;
            setup(s,false,false,16);
            target(200);
            var abandoned=cow;
            a.discard();
            var removedOwner=a;
            setup(s,false,false,16);
            target(200);
            var dead=cow;
            dead.setHealth(0);
            var deadOwner=a;
            setup(s,false,false,16);
            target(200);
            Hook.action=()->{
                Hook.action=null;
                log("capped hp="+capped.getHealth()+" cd="+ExecuteCooldown.remaining(firstOwner));
                check(capped.getHealth()==194&&!capped.hasEffect(ModMobEffects.EXECUTE_THRESHOLD)
                    &&ExecuteCooldown.remaining(firstOwner)==1200,"capped survival");
                check(moved.isAlive()&&ExecuteCooldown.isReady(movedOwner),"dimension before settlement");
                check(abandoned.isAlive()&&ExecuteCooldown.isReady(removedOwner),"removed owner");
                check(ExecuteCooldown.isReady(deadOwner),"already dead before settlement");
                check(!cow.isAlive()&&ExecuteCooldown.remaining(a)==1200,"independent owners");
                for(var v:List.of(capped,moved,abandoned,dead,cow))v.discard();
                log("edges complete");
            };
            return;
        }
        if(cmd.equals("levels")) {
            double[] amount={1.25,2.5,5,15,30,50};
            for(int i=0;i<amount.length;i++){
                setup(s,false,false,16);
                heal.setLevel(i+1);
                check(m.attemptCast(a,0),"start level "+(i+1));
                for(int n=1;n<=120;n++){
                    heal.tick(a);
                    double expected=20+(n<100?0:1+(n-100)/10)*amount[i];
                    double mana=65-(n<100?0:amount[i]*(0.1+(n-100)*0.01));
                    if(Math.abs(a.getHealth()-expected)>0.001||Math.abs(m.getAvailableMana()-mana)>0.001){
                        status("unexpected level="+(i+1)+" tick="+n+" expected="+expected+" mana="+mana);
                        throw new AssertionError("pulse");
                    }
                }
                m.stopCasting(a);
                check(heal.cooldown()==1200,"pulses level "+(i+1));
            }
            log("levels complete");
            return;
        }
        if(cmd.equals("duration")) {
            setup(s,false,false,1);
            cooldownPackets=0;
            target(40);
            // ServerTickEvent.Post follows this tick's level time increment.
            long start=w.getGameTime()+1;
            Hook.action=()->{
                int age=(int)(w.getGameTime()-start);
                // The isolated ServerPlayer is not in the player list, drive the same post-tick hook.
                exec.tickCooldown(a);
                ExecuteCooldown.reconcile(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(a));
                int left=ExecuteCooldown.remaining(a);
                if(age==1||age%600==0||age==2399)status("age="+age+" packets="+cooldownPackets);
                if(left!=2400-age||left!=exec.cooldown()||ExecuteCooldown.isReady(a)!=(age>=2400))
                    throw new AssertionError("deadline at "+age);
                if(age==2400) {
                    Hook.action=null;
                    check(cooldownPackets==1,"single DS cooldown packet");
                    log("duration complete");
                }
            };
            return;
        }
        if(cmd.equals("stop")) {s.halt(false);return;}
        if(cmd.equals("list")){log(s.getPlayerList().getPlayers().toString());return;}
        String[] args=cmd.split(" ");
        String mode=args[0];
        if(mode.equals("away") || mode.equals("return") || mode.equals("peercheck")){
            a=caster(s);
            var peer=s.getPlayerList().getPlayerByName("TryWatcher");
            w=a.serverLevel();
            if(!mode.equals("peercheck")){
                peer.teleportTo(w,a.getX()+(mode.equals("away")?105:4),a.getY(),a.getZ(),90,0);
            }
            log("participants owner="+ExecuteCooldown.remaining(a)+" peer="+ExecuteCooldown.remaining(peer));
            return;
        }
        if(mode.equals("legacy")){
            a=caster(s);
            w=a.serverLevel();
            a.setData(com.zonlong.beloong.registry.ModAttachments.EXECUTE_READY_AT.get(),w.getGameTime()+80);
            log("legacy restored 80");
            return;
        }
        if(mode.equals("pair")){
            a=caster(s);
            var watcher=s.getPlayerList().getPlayerByName("TryWatcher");
            w=a.serverLevel();
            watcher.teleportTo(w,a.getX()-3,a.getY(),a.getZ(),-90,0);
            log("observer joined "+watcher+" caster="+a);
            return;
        }
        if(mode.equals("guards")){guards(s);return;}
        if(mode.equals("cases")){cases(s,0);return;}
        if(mode.equals("healing")){healing(s);return;}
        if(Set.of("inspect","strike","upgrade","morph","rebuild","dimension","death").contains(mode)){
            a=caster(s);
            w=a.serverLevel();
            m=MagicData.getData(a);
            for(var ab:m.getAbilities().values()){
                if(ab.id().equals("beloong:execute"))exec=ab;
                if(ab.id().equals("beloong:life_heal"))heal=ab;
            }
            if(mode.equals("morph")){
                var morph=learn("dragonsurvival:be_star_human",1);
                for(var act:morph.value().actions()) for(var entity:act.effect().target().right().orElseThrow().effects())
                    if(entity instanceof com.zonlong.beloong.ability.BeHumanEffect effect) {
                        effect.apply(a,morph,a);
                        log("transformed "+DragonStateProvider.getData(a).speciesKey());
                    }
            }
            if(mode.equals("dimension")) {
                a.teleportTo(w==s.overworld()?s.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,ResourceLocation.parse("beloong:loong_palace"))):s.overworld(),0,72,0,0,0);
            }
            if(mode.equals("strike")){
                status("incoming");
                a.hurt(a.damageSources().generic(),1);
            }
            if(mode.equals("death"))a.kill();
            if(mode.equals("rebuild")){
                m.getAbilities().remove(exec.key());
                exec=learn("beloong:execute",16);sync();
            }
            if(mode.equals("upgrade")){
                var h=DragonStateProvider.getData(a);
                h.setDesiredGrowth(a,300);
                h.setGrowth(a,300,true);
                exec.setLevel(16);exec.setCooldown(0);
                sync();
            }
            status(mode);return;
        }
        boolean real=mode.startsWith("live");
        boolean libra=mode.endsWith("libra");
        setup(s,real,libra,mode.endsWith("low")?1:16);
        java.util.function.Consumer<LivingDamageEvent.Post> listener=Probe::damage;
        if (libra) NeoForge.EVENT_BUS.addListener(listener);
        if(mode.endsWith("boss")){boss();return;}
        if(mode.endsWith("low")){
            var h=DragonStateProvider.getData(a);
            h.setDesiredGrowth(a,150);h.setGrowth(a,150,true);
            if(real)sync();
        }
        if(mode.equals("liveboth")){
            m.attemptCast(a,0);
            heal.tick(a);
            a.hurt(a.damageSources().generic(),1);
            status("interrupted");
        }
        if(mode.startsWith("heal")||mode.startsWith("liveheal")){
            log("start="+m.attemptCast(a,0));
            int time=Integer.parseInt(args[1]);
            for(int i=1;i<=time;i++) {
                heal.tick(a);
                if(i==1||i==99||i==100||i==101||i==110||i==120) status("heal "+i);
            }
            if(cmd.endsWith("hit")) a.hurt(a.damageSources().generic(),1);
            else m.stopCasting(a);
            status("end");
            return;
        }
        if(mode.equals("live"))return;
        target(args.length>1?Float.parseFloat(args[1]):351);
        if(mode.equals("direct"))cow.setHealth(185);
        Hook.action=()->{
            ticks++;
            if(!real) {
                if(libra)star.tick(a);
                if (cow.isAlive()) exec.tickCooldown(a);
            }
            if(ticks==1||ticks==15||ticks==23||ticks%20==0)status("follow "+ticks);
            if(ticks==100&&cmd.endsWith("peer")) {
                var peer=s.getPlayerList().getPlayerByName("TryWatcher");
                cow.invulnerableTime=0;
                cow.hurt(peer.damageSources().playerAttack(peer),1);
                log("peer hit cooldown="+ExecuteCooldown.remaining(peer));
            }
            if(ticks==45&&cmd.endsWith("extra")) {
                cow.invulnerableTime=0;
                cow.hurt(a.damageSources().generic(),1);
            }
            if(ticks>=221||!cow.isAlive()) {
                status("result "+ticks);
                cow.discard();
                if (libra) NeoForge.EVENT_BUS.unregister(listener);
                Hook.action=null;
            }
        };
    }
}
