package lab;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiConsumer;
import com.mojang.authlib.GameProfile;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.network.flight.ToggleFlight;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import io.redspace.ironsspellbooks.item.curios.VisibilityRing;
import top.theillusivec4.curios.api.SlotContext;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.common.EffectCures;

/** Isolated disposable server only. Players are server objects with a recording, non-network listener. */
public final class Probe implements BiConsumer<Object,Object> {
    MinecraftServer server;
    ServerLevel level;
    Object handler;
    ServerTickEvent.Post event;
    Method post;
    List<ServerPlayer> roster;
    Holder<MobEffect> ban, glow;
    Holder<MobEffect> fatigue=MobEffects.DIG_SLOWDOWN;
    VisibilityRing ring;
    LevelChunk chunk;
    Structure structure;
    final List<String> failures=new ArrayList<>();
    String mode;
    boolean done;
    int serial;
    static ResourceLocation id(String s) { return ResourceLocation.parse(s); }
    static Holder<MobEffect> effect(String s) { return BuiltInRegistries.MOB_EFFECT.getHolder(id(s)).orElseThrow(); }

    static final class TestPlayer extends ServerPlayer {
        int packets;
        Holder<MobEffect> denied;
        int denials;
        @Override public boolean addEffect(MobEffectInstance incoming,net.minecraft.world.entity.Entity source) {
            if (incoming.getEffect()==denied) denials++;
            return super.addEffect(incoming,source);
        }
        @Override @SuppressWarnings("deprecation")
        public boolean canBeAffected(MobEffectInstance incoming) {
            return incoming.getEffect()!=denied && super.canBeAffected(incoming);
        }
        TestPlayer(MinecraftServer server, int number) {
            super(server,server.overworld(),new GameProfile(UUID.randomUUID(),"Struct"+number),ClientInformation.createDefault());
            new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),this,
                    CommonListenerCookie.createInitial(getGameProfile(),false)) {
                @Override public void send(Packet<?> packet,PacketSendListener listener) {
                    if (packet instanceof ClientboundUpdateMobEffectPacket) packets++;
                }
            };
        }
        void effects() { tickEffects(); }
    }
    void log(String msg) { System.out.println("STRUCT "+msg); }
    void check(boolean ok,String msg) {
        if (!ok) failures.add(msg);
        log((ok?"PASS ":"FAIL ")+msg);
    }
    @Override public void accept(Object obj,Object arg) {
        if (done) return;
        try {
            if ("stress".equals(mode)) {stress();return;}
            if (mode!=null && mode.equals("frames")) {frames(); return;}
            done=true;
            mode=Files.readString(Path.of("../mode")).strip();
            handler=obj; event=(ServerTickEvent.Post)arg;
            server=event.getServer(); level=server.overworld();
            post=obj.getClass().getMethod("onServerTick",ServerTickEvent.Post.class);
            Field players=PlayerList.class.getDeclaredField("players");
            players.setAccessible(true);
            @SuppressWarnings("unchecked") var list=(List<ServerPlayer>)players.get(server.getPlayerList());
            if (!list.isEmpty()) throw new IllegalStateException("lab must be empty");
            roster=list;
            ban=effect("beloong:flight_ban"); glow=effect("frostfire_dragon:frostfire_glow");
            ring=(VisibilityRing)BuiltInRegistries.ITEM.get(id("irons_spellbooks:visibility_ring"));
            chunk=level.getChunk(0,0);
            structure=level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(id("irons_spellbooks:catacombs"));
            var piece=new DesertPyramidPiece(RandomSource.create(1),4,4);
            var start=new StructureStart(structure,chunk.getPos(),0,new PiecesContainer(List.of(piece)));
            chunk.setStartForStructure(structure,start);
            chunk.addReferenceForStructure(structure,chunk.getPos().toLong());
            log("BEGIN "+mode+" bounds="+start.getBoundingBox());
            if (!start.getBoundingBox().isInside(new BlockPos(8,68,8)) ||
                    start.getBoundingBox().isInside(new BlockPos(8,110,8))) throw new AssertionError("fixture");
            if (mode.equals("frames")) {done=false;frames();return;}
            if (mode.equals("stress")) {done=false;stress();return;}
            if (mode.equals("seed")||mode.equals("cold")) cold(mode.equals("seed"));
            else if (mode.equals("profile")) profile();
            else if (mode.equals("edges")) edges();
            else if (mode.equals("scale")) scale();
            else if (mode.equals("cases")) tests();
            else if(mode.equals("extra")) extra();
            else bench();
            log("END "+mode+" failures="+failures);
        } catch(Throwable e) { done=true; e.printStackTrace(); log("ABORT "+e); }
        finally { if (roster!=null) roster.clear(); }
    }
    TestPlayer player(int y) {
        roster.clear();
        TestPlayer p=new TestPlayer(server,++serial);
        p.setPos(8.5,y,8.5);
        roster.add(p);
        return p;
    }
    void tick() throws Exception { post.invoke(handler,event); }
    void gate(TestPlayer p, boolean grant) {
        var adv=Objects.requireNonNull(server.getAdvancements().get(id("beloong:beloong/dead_king")));
        for (String c:adv.value().criteria().keySet()) {
            if (grant) p.getAdvancements().award(adv,c);
            else p.getAdvancements().revoke(adv,c);
        }
        if (p.getAdvancements().getOrStartProgress(adv).isDone()!=grant) throw new AssertionError("gate");
    }
    void dragon(TestPlayer p) {
        var species=p.registryAccess().lookupOrThrow(DragonSpecies.REGISTRY)
                .getOrThrow(ResourceKey.create(DragonSpecies.REGISTRY,id("dragonsurvival:frostfire_dragon")));
        var data=DragonStateProvider.getData(p);
        data.setBody(p,p.registryAccess().lookupOrThrow(by.dragonsurvivalteam.dragonsurvival.registry.dragon.body.DragonBody.REGISTRY)
                .listElements().filter(species.value()::isValidForBody).findFirst().orElseThrow());
        data.setSpecies(p,species);
        data.setGrowth(p,species.value().getStartingGrowth(p.registryAccess()),true);
        if (!DragonStateProvider.isDragon(p)) throw new AssertionError("wrong species");
        p.addEffect(new MobEffectInstance(glow,-1,0));
        if (!p.hasEffect(glow)) throw new AssertionError("glow missing");
    }
    void tests() throws Exception {
        var p=player(110); tick();
        var slot=new SlotContext("ring",p,0,false,true);var stack=new ItemStack(ring);
        Bridge.reset();
        for(int i=0;i<600;i++) ring.curioTick(slot,stack);
        log("ring600 scans="+Bridge.scans+" lookups="+Bridge.lookups+" removes="+Bridge.removals);
        check(Bridge.removals==1200 && Bridge.lookups==0 && Bridge.scans==0,"R1 no empty removal work");
        p.setPos(8.5,68,8.5); tick();
        check(p.hasEffect(ban)&&p.hasEffect(fatigue),"R5 vertical entry");
        p=player(68);tick();
        check(p.hasEffect(ban)&&p.hasEffect(fatigue),"R5 direct entry");
        p.packets=0;
        Bridge.reset();
        slot=new SlotContext("ring",p,0,false,true);
        for (int i=0;i<600;i++) {p.effects();ring.curioTick(slot,stack);tick();}
        log("inside600 scans="+Bridge.scans+" lookups="+Bridge.lookups+" adds="+Bridge.adds+" packets="+p.packets);
        check(p.packets<=12 && p.hasEffect(ban) && p.hasEffect(fatigue),"R2 bounded updates");
        check(!p.removeEffect(ban)&&p.hasEffect(ban),"R4 full clear protection");
        Bridge.reset();gate(p,true);tick();
        log("grant scans="+Bridge.scans+" lookups="+Bridge.lookups);
        check(!p.hasEffect(ban)&&!p.hasEffect(fatigue),"R7 grant");
        gate(p,false);tick();
        check(p.hasEffect(ban)&&p.hasEffect(fatigue),"R7 revoke");
        for(int i=0;i<4;i++){
            p=player(68); gate(p,true);tick();
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS,i==2?1:40,0));
            gate(p,false);
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,20,0));
            if(p.hasEffect(ban)||!p.hasEffect(MobEffects.DARKNESS))throw new AssertionError("invalid R3");
            boolean cme=false;
            try {
                if(i==0)p.removeAllEffects();
                if(i==1)p.removeEffectsCuredBy(EffectCures.MILK);
                if(i==2)p.effects();
                if(i==3)p.removeEffectsCuredBy(EffectCures.PROTECTED_BY_TOTEM);
            } catch(ConcurrentModificationException ex){cme=true;}
            if(i==2)check(p.hasEffect(MobEffects.MOVEMENT_SPEED)&&p.getEffect(MobEffects.MOVEMENT_SPEED).getDuration()==19,"R3 sentinel tick");
            log("clear="+i+" cme="+cme+" inserted="+p.hasEffect(ban));
            check(!cme&&!p.hasEffect(ban)&&!p.hasEffect(MobEffects.DARKNESS),"R3 safe clear "+i);
            tick();
            check(p.hasEffect(ban)&&p.hasEffect(fatigue),"R3 restored "+i);
        }
        p=player(68);p.addEffect(new MobEffectInstance(fatigue,6000,2));tick();gate(p,true);tick();
        check(p.hasEffect(fatigue)&&p.getEffect(fatigue).getDuration()==6000,"R8 external first");
        p=player(68);tick();p.addEffect(new MobEffectInstance(fatigue,6000,2));gate(p,true);tick();
        check(p.hasEffect(fatigue)&&p.getEffect(fatigue).getDuration()==6000,"R8 external last");
        p=player(68);tick();p.setPos(8.5,110,8.5);tick();
        for(int i=0;i<101;i++)p.effects();
        check(!p.hasEffect(ban)&&!p.hasEffect(fatigue),"R5 exit");
        p=player(110);dragon(p);tick();
        Bridge.reset();
        for(int i=0;i<600;i++)p.effects();
        log("glow600 scans="+Bridge.scans+" lookups="+Bridge.lookups+" removes="+Bridge.removals);
        check(Bridge.removals>=600&&Bridge.scans==0&&Bridge.lookups==0,"R1 glow");
        p=player(110);dragon(p);tick();
        slot=new SlotContext("ring",p,0,false,true);
        Bridge.reset();
        for(int i=0;i<600;i++){p.effects();ring.curioTick(slot,stack);}
        log("both600 scans="+Bridge.scans+" lookups="+Bridge.lookups+" removes="+Bridge.removals+" adds="+Bridge.adds);
        check(Bridge.removals>=1800&&Bridge.scans==0&&Bridge.lookups==0&&Bridge.adds==0,"R1 both sources");
        for(int source=0;source<4;source++){
            p=player(68);if((source&2)!=0)dragon(p);tick();p.packets=0;
            slot=new SlotContext("ring",p,0,false,true);
            Bridge.reset();
            for(int i=0;i<600;i++){p.effects();if((source&1)!=0)ring.curioTick(slot,stack);tick();}
            log("inner"+source+" scans="+Bridge.scans+" lookups="+Bridge.lookups+" adds="+Bridge.adds+" packets="+p.packets);
            check(p.packets==12&&Bridge.adds==12&&p.hasEffect(ban)&&p.hasEffect(fatigue),"R2 phase matched "+source);
        }
    }
    void extra() throws Exception {
        var p=player(68);
        dragon(p);
        var flight=by.dragonsurvivalteam.dragonsurvival.registry.attachments.FlightData.getData(p);
        var attr=p.getAttribute(BuiltInRegistries.ATTRIBUTE.getHolder(id("dragonsurvival:flight_level")).orElseThrow());
        if(attr==null)throw new AssertionError("flight level");
        attr.setBaseValue(-2);
        double old=attr.getValue();
        flight.areWingsSpread=true;
        tick();
        check(attr.getValue()==old-1&&!flight.areWingsSpread,"R9 fold once");
        gate(p,true);tick();
        check(attr.getValue()==old&&!flight.areWingsSpread,"R9 release without spreading");
        p=player(68);
        tick();
        for(int i=0;i<25;i++)p.effects();
        check(!p.removeEffectsCuredBy(EffectCures.MILK)&&p.getEffect(ban).getDuration()==75,"R4 milk no refill");
        check(!p.removeAllEffects()||p.hasEffect(ban),"R4 bulk clear");
        for(int t=25;t<99;t++)p.effects();
        check(!p.removeEffect(ban)&&p.getEffect(ban).getDuration()==1,"R4 final tick protection");
        p=player(110);
        tick();
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS,200,0));
        Bridge.reset();
        ring.curioTick(new SlotContext("ring",p,0,false,true),new ItemStack(ring));
        check(!p.hasEffect(MobEffects.DARKNESS)&&Bridge.lookups==0,"R1 existing unrelated darkness");
        p=player(68);tick();gate(p,true);gate(p,false);tick();
        check(p.hasEffect(ban)&&p.hasEffect(fatigue),"R7 grant revoke same tick");
        p=player(68);tick();
        var other=level.getChunk(1,0);
        other.addReferenceForStructure(structure,chunk.getPos().toLong());
        p.setPos(18.5,68,8.5);
        p.effects();tick();
        check(p.hasEffect(ban)&&p.getEffect(ban).getDuration()==99,"R6 reference to neighbouring start");
        p.setPos(18.5,91,8.5); tick();
        for(int i=0;i<101;i++)p.effects();
        check(!p.hasEffect(ban),"R5 top boundary");
        p.setPos(18.5,90,8.5);tick();
        check(p.hasEffect(ban),"R5 maximum block included");
        var loader=com.zonlong.beloong.structure.StructureEffectLoader.INSTANCE;
        Field field=loader.getClass().getDeclaredField("configMap");field.setAccessible(true);
        Object saved=field.get(loader);
        var apply=loader.getClass().getDeclaredMethod("apply",Map.class,
                net.minecraft.server.packs.resources.ResourceManager.class,net.minecraft.util.profiling.ProfilerFiller.class);
        apply.setAccessible(true);
        try {
            p=player(68); tick();
            String cfg="""
                {"irons_spellbooks:catacombs":[
                  {"effect":"beloong:flight_ban","duration":100,"advancement":"beloong:beloong/dead_king"},
                  {"effect":"minecraft:mining_fatigue","duration":100},
                  {"effect":"beloong:flight_ban","amplifier":3,"duration":40,"advancement":"beloong:beloong/dead_king"},
                  {"effect":"minecraft:darkness","duration":100,"advancement":"beloong:absent_gate"},
                  {"effect":"beloong:does_not_exist","duration":1}],
                 "beloong:missing_structure":[{"effect":"minecraft:poison","duration":100}]}
                """;
            apply.invoke(loader,Map.of(id("lab:valid"),com.google.gson.JsonParser.parseString(cfg)),
                    server.getResourceManager(),server.getProfiler());
            tick();
            check(p.hasEffect(MobEffects.DARKNESS)&&p.hasEffect(ban)&&p.getEffect(ban).getAmplifier()==3
                    &&p.getEffect(ban).getDuration()==40&&!p.hasEffect(MobEffects.POISON),"R10 reload and R11 invalid data isolation");
            check(!p.removeEffect(MobEffects.DARKNESS),"R1 configured darkness protected");
            gate(p,true);tick();
            for(int i=0;i<201;i++){p.effects();tick();}
            check(!p.hasEffect(ban)&&p.hasEffect(fatigue)&&p.getEffect(fatigue).getDuration()>0,"R4 no zero zombie");
            apply.invoke(loader,Map.of(),server.getResourceManager(),server.getProfiler());
            tick();
            for(int i=0;i<110;i++)p.effects();
            check(!p.hasEffect(fatigue)&&!p.hasEffect(MobEffects.DARKNESS),"R10 empty reload");
            for (int amp:new int[]{0,2}) {
                p=player(68);
                String overlap="""
                    {"irons_spellbooks:catacombs":[
                    {"effect":"beloong:flight_ban","duration":100,"amplifier":%d,"advancement":"beloong:beloong/dead_king"},
                    {"effect":"beloong:flight_ban","duration":100,"advancement":"beloong:beloong/true_dead_king"}]}
                    """.formatted(amp);
                apply.invoke(loader,Map.of(id("lab:overlap"),com.google.gson.JsonParser.parseString(overlap)),
                        server.getResourceManager(),server.getProfiler());
                tick();
                check(p.hasEffect(ban)&&p.getEffect(ban).getAmplifier()==amp,"R7 strongest "+amp);
                gate(p,true);tick();
                check(p.hasEffect(ban)&&p.getEffect(ban).getAmplifier()==0,"R7 handoff "+amp);
                var adv=Objects.requireNonNull(server.getAdvancements().get(id("beloong:beloong/true_dead_king")));
                p.getAdvancements().award(adv,"killed");
                tick();
                check(!p.hasEffect(ban),"R7 final release "+amp);
            }
        } finally {field.set(loader,saved);}
        tick();
        p=player(68);tick();
        handler.getClass().getMethod("onPlayerLogout",net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.class)
                .invoke(handler,new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p));
        if (Arrays.stream(handler.getClass().getDeclaredFields()).anyMatch(f->f.getName().equals("players"))) {
            Field states=handler.getClass().getDeclaredField("players");states.setAccessible(true);
            check(!((Map<?,?>)states.get(handler)).containsKey(p.getUUID()),"R10 logout");
        }
    }
    // Measure just the registered listener, without the other mods' event handlers.
    void scale() throws Exception {
        var loader=com.zonlong.beloong.structure.StructureEffectLoader.INSTANCE;
        var entries=loader.getConfigMap();
        var expanded=new LinkedHashMap<>(entries);
        var registry=level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        Field map=loader.getClass().getDeclaredField("configMap");
        map.setAccessible(true);
        var example=entries.values().iterator().next();
        for(var key:registry.registryKeySet().stream().sorted(Comparator.comparing(ResourceKey::location)).toList()) {
            if(expanded.size()>=entries.size()+100)break;
            expanded.putIfAbsent(key,example);
        }
        for(int x=2;x<5;x++){
            var refs=level.getChunk(x,0).getAllReferences().keySet();
            for(var s:refs)if(expanded.containsKey(registry.getResourceKey(s).orElseThrow()))
                throw new AssertionError("route contains configured reference");
        }
        var handlerMethod=handler.getClass().getMethod("onEffectRemoved",
                net.neoforged.neoforge.event.entity.living.MobEffectEvent.Remove.class);
        try {
            for(var cfg:List.of(entries,expanded)) {
                map.set(loader,cfg);
                var p=player(68);
                p.setPos(40,68,8);tick();
                var removal=new net.neoforged.neoforge.event.entity.living.MobEffectEvent.Remove(p,MobEffects.DARKNESS,null);
                for(int round=0;round<5;round++) {
                    for(int type=0;type<2;type++) {
                        var ns=new long[3600];
                        for(int i=-1200;i<ns.length;i++){
                            if(i==0)Bridge.reset();
                            if(type==1)p.setPos(40+(i&31),68,8);
                            long begin=System.nanoTime();
                            if(type==0)handlerMethod.invoke(handler,removal);
                            else tick();
                            if(i>=0)ns[i]=System.nanoTime()-begin;
                        }
                        String key="scale,"+cfg.size()+","+round+","+type;
                        Files.writeString(Path.of("../scale.csv"),key+","+Arrays.toString(ns)+"\n",
                                StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                        log(key+","+Arrays.stream(ns).sum()/ns.length+","+Bridge.scans+","+Bridge.lookups+
                                ","+Bridge.starts+","+Bridge.candidates);
                    }
                }
                check(!removal.isCanceled()&&!p.hasEffect(ban)&&!p.hasEffect(fatigue),"P2 valid route "+cfg.size());
            }
        } finally {map.set(loader,entries);}
        tick();
    }
    void edges() throws Exception {
        var p=player(68);
        tick();
        p.denied=ban;
        for(int n=0;n<105;n++){p.effects();tick();}
        log("denials="+p.denials+" ban="+p.getEffect(ban)+" fatigue="+p.getEffect(fatigue));
        check(p.denials==1&&!p.hasEffect(ban)&&p.hasEffect(fatigue),"R4 rejected renewal not retried");
        p=player(68);
        p.addEffect(new MobEffectInstance(fatigue,6000,0));
        tick();
        gate(p,true);tick();
        for(int n=0;n<101;n++){p.effects();tick();}
        check(p.hasEffect(fatigue)&&p.getEffect(fatigue).getAmplifier()==0
                &&p.getEffect(fatigue).getDuration()>5800,"R8 hidden chain survived");
        p=player(68);dragon(p);
        var attr=p.getAttribute(BuiltInRegistries.ATTRIBUTE.getHolder(id("dragonsurvival:flight_level")).orElseThrow());
        var flight=by.dragonsurvivalteam.dragonsurvival.registry.attachments.FlightData.getData(p);
        attr.setBaseValue(attr.getBaseValue()-attr.getValue()+1);
        flight.areWingsSpread=true;
        tick();
        check(attr.getValue()==0&&flight.areWingsSpread,"R9 zero level still allowed");
        p=player(68);dragon(p);
        attr=p.getAttribute(BuiltInRegistries.ATTRIBUTE.getHolder(id("dragonsurvival:flight_level")).orElseThrow());
        attr.setBaseValue(-2);
        flight=by.dragonsurvivalteam.dragonsurvival.registry.attachments.FlightData.getData(p);
        flight.areWingsSpread=true;tick();
        double expected=attr.getValue();
        var target=p;
        var ctx=(IPayloadContext)Proxy.newProxyInstance(IPayloadContext.class.getClassLoader(),
                new Class[]{IPayloadContext.class},(o,m,a)->{
                    if(m.getName().equals("player"))return target;
                    throw new UnsupportedOperationException(m.toString());
                });
        Method toggle=ToggleFlight.class.getDeclaredMethod("lambda$handleServer$1",IPayloadContext.class,ToggleFlight.class);
        toggle.setAccessible(true);
        for(int n=0;n<205;n++){p.effects();tick();}
        Object result=toggle.invoke(null,ctx,new ToggleFlight(ToggleFlight.Activation.MANUAL,ToggleFlight.Result.NONE));
        check(expected<0&&attr.getValue()==expected&&!flight.areWingsSpread&&result==ToggleFlight.Result.NONE,
                "R9 toggle blocked after two renewals");
        p=player(68);p.setPos(8,68,14);tick();
        p.setPos(8,110,14);
        check(p.removeEffect(ban),"R5 moved before post");
        p.setPos(8,68,14);tick();
        check(p.hasEffect(ban),"R5 back before post");
        p=player(68);tick();
        Object idx=field(handler,"index");
        Method watch=idx.getClass().getDeclaredMethod("watch",List.class);
        watch.setAccessible(true);
        try {
            watch.invoke(idx,List.of());
            check(p.removeEffect(ban),"R11 empty watch");
            for(int n=0;n<105;n++){p.effects();tick();}
            check(!p.hasEffect(ban)&&!p.hasEffect(fatigue),"R11 no unrequested refill");
        } finally {watch.invoke(idx,com.zonlong.beloong.Config.StructureEffects.watchedEffects.get());}
    }
    // A fresh server saves distant starts. Restart from identical copies before each cold trial.
    void cold(boolean seed) throws Exception {
        var cache=level.getChunkSource();
        var visible=ServerChunkCache.class.getDeclaredMethod("getVisibleChunkIfPresent",long.class);
        visible.setAccessible(true);
        int cold=0;
        for(int i=0;i<20;i++) {
            int x=500+i*45, origin=x+(i<10?8:24);
            if(seed) {
                var src=level.getChunk(origin,0);
                var piece=new DesertPyramidPiece(RandomSource.create(1),16*x+4,4);
                src.setStartForStructure(structure,new StructureStart(structure,src.getPos(),0,new PiecesContainer(List.of(piece))));
                src.setUnsaved(true);
                level.getChunk(x,0);
                continue;
            }
            var dst=level.getChunk(x,0);
            long key=ChunkPos.asLong(origin,0);
            dst.addReferenceForStructure(structure,key);
            var a=player(68);
            var b=player(68);
            // Flat-world decoration moves pieces within vanilla reference range down to terrain.
            int y=i<10?-56:68;
            a.setPos(16*x+8,y,8);b.setPos(16*x+8,y,8);
            roster.add(a);
            boolean absent=visible.invoke(cache,key)==null;
            if(absent)cold++;
            Bridge.reset();
            long t=System.nanoTime();
            tick();
            long elapsed=System.nanoTime()-t,reads=Bridge.starts;
            boolean hit=a.hasEffect(ban)&&b.hasEffect(ban);
            Bridge.reset();
            t=System.nanoTime();
            for (int n=0;n<20;n++) {
                a.setPos(16*x+8,(n&1)==0?110:y,8);
                tick();
            }
            log("cold,"+i+","+absent+","+elapsed+","+reads+","+(System.nanoTime()-t)+","+Bridge.starts);
            boolean reused=Bridge.starts==0&&Bridge.candidates==0;
            check(hit&&a.hasEffect(fatigue)&&b.hasEffect(fatigue)
                    &&level.structureManager().getStructureAt(a.blockPosition(),structure).isValid(),"R6 two players "+i);
            check(reads==1&&reused,"R6 shared origin "+i);
        }
        if (!seed) check(cold>=10,"R6 absent origins "+cold);
    }
    // Separate sampling run. Keep the same number of active players and wall time for each variant.
    void profile() throws Exception {
        var stack=new ItemStack(ring);
        for(int i=0;i<10;i++){
            var p=player(68);dragon(p);
            subjects.add(p);slots.add(new SlotContext("ring",p,0,false,true));
        }
        roster.clear();roster.addAll(subjects);tick();
        long until=System.nanoTime()+12_000_000_000L;
        int n=0;
        do {
            for(int i=0;i<subjects.size();i++){
                subjects.get(i).effects();
                ring.curioTick(slots.get(i),stack);
            }
            tick();n++;
        } while(System.nanoTime()<until);
        log("profile steps="+n);
        check(subjects.stream().allMatch(p->p.hasEffect(glow)&&p.hasEffect(ban)&&p.hasEffect(fatigue)),"profile effects");
    }
    static Object field(Object owner,String name) throws Exception {
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
    }
    int peak, peakOrigins;
    long slowest;
    void stress() throws Exception {
        if(frame==0) {
            handler.getClass().getMethod("onLevelUnload",net.neoforged.neoforge.event.level.LevelEvent.Unload.class)
                    .invoke(handler,new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
            server.tickRateManager().requestGameToSprint(36005);
            for(int i=0;i<10;i++)subjects.add(player(68));
        }
        roster.clear();roster.addAll(subjects);
        if(frame<540) {
            int x=10+frame%27,z=10+frame/27;
            level.getChunk(x,z);
            for (var p:subjects)p.setPos(16*x+8,68,16*z+8);
        } else if(frame==540) {
            for (var p:subjects)p.setPos(8,68,8);
        }
        boolean grant=frame>=540&&(frame-540)%200==100;
        boolean revoke=frame>=740&&(frame-540)%200==0;
        long begin=System.nanoTime();
        for(var p:subjects) {
            if(grant||revoke)gate(p,grant);
            p.effects();
        }
        tick();
        slowest=Math.max(slowest,System.nanoTime()-begin);
        if(frame>=540&&subjects.stream().anyMatch(p->p.hasEffect(ban)!=((frame-540)%200<100)))
            throw new AssertionError("stress gate "+frame);
        var dims=(Map<?,?>)field(handler,"dimensions");
        Object cache=dims.get(level.dimension());
        peak=Math.max(peak,((Map<?,?>)field(cache,"chunks")).size());
        peakOrigins=Math.max(peakOrigins,((Map<?,?>)field(cache,"origins")).size());
        if(++frame==36000) {
            done=true;
            log("stress ticks="+frame+" peak="+peak+" origins="+peakOrigins+" maxNs="+slowest);
            check(peak<=512&&peakOrigins<=2048,"P4 bounded cache");
            for(var p:subjects)handler.getClass().getMethod("onPlayerLogout",
                    net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent.class)
                    .invoke(handler,new net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p));
            check(((Map<?,?>)field(handler,"players")).isEmpty(),"P4 no players after logout");
            handler.getClass().getMethod("onLevelUnload",net.neoforged.neoforge.event.level.LevelEvent.Unload.class)
                    .invoke(handler,new net.neoforged.neoforge.event.level.LevelEvent.Unload(level));
            check(dims.isEmpty(),"P4 dimension unloaded");
            log("END stress failures="+failures);
        }
    }
    // One complete MinecraftServer.tickServer per sample. Only this listener sees the lab players.
    final List<TestPlayer> subjects=new ArrayList<>();
    final List<SlotContext> slots=new ArrayList<>();
    final long[] full=new long[3600], work=new long[3600];
    int frame, scenario;
    ItemStack ringStack;
    void frames() throws Exception {
        final int period=4800;
        if(frame==0 && scenario==0) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"gamerule doMobSpawning false");
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"forceload add 0 0 79 15");
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"save-off");
            level.getChunk(2,0);level.getChunk(3,0);level.getChunk(4,0);
            server.tickRateManager().requestGameToSprint(8*(period+1)+5);
            ringStack=new ItemStack(ring);
        }
        int n=scenario<4?1:10;
        int kind=scenario%4;
        if(frame==0) {
            subjects.clear();slots.clear();
            for(int i=0;i<n;i++) {
                TestPlayer p=player(68);
                if(kind<2)p.setPos(40,68,8);
                dragon(p);
                if((kind&1)==0)p.removeEffect(glow);
                subjects.add(p);slots.add(new SlotContext("ring",p,0,false,true));
            }
            roster.clear();
        }
        if (frame>1200) full[frame-1201]=Bridge.lastTick;
        if (frame==period) {
            int packets=0;
            for (TestPlayer p:subjects) {
                packets+=p.packets;
                if(p.hasEffect(ban)!=(kind>=2)||p.hasEffect(fatigue)!=(kind>=2)
                        ||p.hasEffect(glow)!=((kind&1)!=0))throw new AssertionError("invalid frame workload");
            }
            String label="frame,"+n+","+kind;
            Files.writeString(Path.of("../frames.csv"),label+",full,"+Arrays.toString(full)+"\n"+
                    label+",work,"+Arrays.toString(work)+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            Arrays.sort(full);Arrays.sort(work);
            log(label+","+full[1799]+","+full[3419]+","+full[3563]+","+work[1799]+","+work[3419]+","+packets);
            scenario++;frame=0;
            if (scenario==8) { done=true;log("END frames failures=[]"); }
            return;
        }
        roster.addAll(subjects);
        if(frame==1200)for(var p:subjects)p.packets=0;
        long start=System.nanoTime();
        for(int i=0;i<n;i++) {
            TestPlayer p=subjects.get(i);
            p.effects();
            if((kind&1)!=0)ring.curioTick(slots.get(i),ringStack);
        }
        tick();
        if (frame>=1200)work[frame-1200]=System.nanoTime()-start;
        frame++;
    }
    // Accelerated logical ticks, never reported as end-to-end server MSPT.
    void bench() throws Exception {
        var alloc=(com.sun.management.ThreadMXBean)java.lang.management.ManagementFactory.getThreadMXBean();
        long tid=Thread.currentThread().threadId();
        level.getChunk(2,0);
        level.getChunk(3,0);level.getChunk(4,0);
        int[] sizes={1,10};
        for (int n:sizes) {
            for (String scenario:List.of("outside","inside","move")) {
                for(int source=0;source<(scenario.equals("move")?1:4);source++){
                    List<TestPlayer> people=new ArrayList<>();
                    List<SlotContext> slots=new ArrayList<>();
                    var stack=new ItemStack(ring);
                    for (int i=0;i<n;i++) {
                        var p=player(68);
                        if(!scenario.equals("inside"))p.setPos(40,68,8);
                        if ((source&2)!=0) dragon(p);
                        people.add(p); slots.add(new SlotContext("ring",p,0,false,true));
                    }
                    roster.clear();roster.addAll(people);
                    tick();
                    long elapsed=0,bytes=0;
                    long[] ns=new long[3600];
                    for(int t=-1200;t<3600;t++){
                        if(t==0){
                            for(var p:people)p.packets=0;
                            Bridge.reset();
                            bytes=alloc.getThreadAllocatedBytes(tid);
                        }
                        long start=System.nanoTime();
                        for(int i=0;i<n;i++){
                            var p=people.get(i);
                            if(scenario.equals("move"))p.setPos(40+(t&31),68,8);
                            p.effects();
                            if((source&1)!=0)ring.curioTick(slots.get(i),stack);
                        }
                        tick();
                        long delta=System.nanoTime()-start;
                        if(t>=0){ ns[t]=delta;elapsed+=delta; }
                    }
                    bytes=alloc.getThreadAllocatedBytes(tid)-bytes;
                    int packets=people.stream().mapToInt(p->p.packets).sum();
                    for (var p:people) {
                        if(p.hasEffect(ban)!=scenario.equals("inside")||p.hasEffect(fatigue)!=scenario.equals("inside")
                                ||p.hasEffect(glow)!=((source&2)!=0))throw new AssertionError("bad workload");
                    }
                    String key="bench,"+n+","+scenario+","+source;
                    Files.writeString(Path.of("../"+mode+".csv"),key+","+Arrays.toString(ns)+"\n",StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                    Arrays.sort(ns);
                    log(key+","+elapsed/3600+","+ns[1799]+","+ns[3419]+","+ns[3563]+","+ns[3599]+","+bytes/3600+","+packets);
                }
            }
        }
    }
}
