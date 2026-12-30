package lab;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbility;
import com.mojang.authlib.GameProfile;
import com.zonlong.beloong.item.ModItems;
import com.zonlong.beloong.registry.ModDataComponents;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import java.util.*;

import static net.minecraft.world.InteractionHand.*;

/** Isolated lab only. Exercise original use methods, including the NeoForge event. */
public final class Probe {
    static final ResourceLocation EXEC = ResourceLocation.parse("beloong:execute");
    static final ResourceKey<DragonAbility> KEY = ResourceKey.create(DragonAbility.REGISTRY, EXEC);
    static ServerLevel world;
    static int sync;
    static boolean fixed;
    static double delta;
    static final List<String> failures = new ArrayList<>();

    static void log(String message) { System.out.println("ESSENCE " + message); }

    static ServerPlayer player(String mode) {
        var server = world.getServer();
        var p = new ServerPlayer(server, world, new GameProfile(UUID.randomUUID(), "LabEssence"), ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND) {
            final io.netty.channel.embedded.EmbeddedChannel local = new io.netty.channel.embedded.EmbeddedChannel();
            @Override public io.netty.channel.Channel channel() { return local; }
        }, p, CommonListenerCookie.createInitial(p.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet, PacketSendListener listener) {
                if (packet instanceof net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket data
                    && data.payload() instanceof by.dragonsurvivalteam.dragonsurvival.network.magic.SyncMagicData) sync++;
            }
        };
        p.setPos(3, 280, 3);
        if (!mode.equals("human")) {
            var type = world.registryAccess().registryOrThrow(DragonSpecies.REGISTRY)
                    .getHolderOrThrow(ResourceKey.create(DragonSpecies.REGISTRY, ResourceLocation.parse("dragonsurvival:cave_dragon")));
            var h = DragonStateProvider.getData(p);
            h.setSpecies(p, type);
            h.setDesiredGrowth(p, 120);
            h.setGrowth(p, 120, true);
            if (mode.equals("unready")) {
                MagicData.getData(p).setCurrentSpecies(p, null);
            } else {
                var magic = MagicData.getData(p);
                magic.setCurrentSpecies(p, type.getKey());
                magic.getAbilities().clear();
                if (mode.equals("known"))
                    magic.addAbility(p, world.registryAccess().registryOrThrow(DragonAbility.REGISTRY).getHolderOrThrow(KEY));
            }
        }
        if (mode.equals("creative")) p.getAbilities().instabuild = true;
        return p;
    }

    static void check(String id, boolean ok) {
        if (!ok) failures.add(id);
    }

    static void sample(String id) {
        var p = player(id);
        var h = DragonStateProvider.getData(p);
        var comp = ModDataComponents.ESSENCE_SKILL.get();
        var hand = id.startsWith("off") ? OFF_HAND : MAIN_HAND;
        Item item = id.startsWith("fire") ? ModItems.FIRE_ESSENCE.get() : id.equals("heart") ?
                BuiltInRegistries.ITEM.get(ResourceLocation.parse("dragonsurvival:weak_dragon_heart")) : ModItems.DARK_ESSENCE.get();
        int count = id.equals("stack") || id.equals("full") ? 2 : id.equals("empty") ? 3 : 1;
        var stack = new ItemStack(item, count);
        boolean sealed = !id.contains("empty") && !id.equals("heart");
        if (sealed) stack.set(comp, id.equals("missing") ? ResourceLocation.parse("example:gone") : EXEC);
        if (id.equals("full")) {
            for (int i=0; i<36; i++) p.getInventory().setItem(i, new ItemStack(Items.STONE,64));
        }
        p.setItemInHand(hand, stack);
        boolean shift = !id.endsWith("plain") && !id.equals("empty") && !id.equals("heart");
        p.setShiftKeyDown(shift);
        double old = h.getDesiredGrowth();
        boolean stopped = h.isGrowthStopped;
        var oldName = stack.getHoverName().getString();
        var dropBox = p.getBoundingBox().inflate(4);
        int drops = world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox).size();
        sync = 0;
        InteractionResult result;
        if (id.equals("block")) {
            var pos = new BlockPos(3,279,3);
            world.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            result = p.gameMode.useItemOn(p, world, stack, hand, new BlockHitResult(new Vec3(3.5,280,3.5),Direction.UP,pos,false));
        } else if (id.equals("entity")) {
            var cow = EntityType.COW.create(world);
            cow.setPos(4,280,3);
            result = p.interactOn(cow, hand);
        } else result = p.gameMode.useItem(p,world,stack,hand);

        double growth = h.getDesiredGrowth() - old;
        int uses = h.isDragon() ? h.getGrowthUses(item) : 0;
        boolean toggle = h.isGrowthStopped != stopped;
        boolean known = MagicData.getData(p).getAbility(KEY) != null;
        boolean cd = p.getCooldowns().isOnCooldown(item);
        int returned = p.getInventory().items.stream().filter(it -> it.is(item) && !it.has(comp)).mapToInt(ItemStack::getCount).sum();
        var loose = world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, dropBox);
        int extra = loose.size() - drops;
        log(id+" result="+result+" delta="+growth+" uses="+uses+" toggle="+toggle+" count="+stack.getCount()
                +" skill="+stack.get(comp)+" known="+known+" cd="+cd+" sync="+sync+" emptyInBag="+returned
                +" drops="+extra+" name="+oldName+" -> "+stack.getHoverName().getString());
        if (id.equals("heart")) {
            delta = growth;
            log("stage="+h.stageKey()+" growth="+old+" fixtures="+h.stage().value().growthItems());
            check(id, growth>0 && stack.isEmpty());
        } else if (id.equals("empty")) {
            check(id, delta>0 && Math.abs(growth-delta)<.00001 && uses==1 && stack.getCount()==2);
            p.gameMode.useItem(p,world,stack,hand);
            p.gameMode.useItem(p,world,stack,hand);
            check("limit", h.getGrowthUses(item)==2 && stack.getCount()==1);
            log("limit uses="+h.getGrowthUses(item)+" count="+stack.getCount());
        } else if (id.equals("fire-empty-plain")) {
            check(id, toggle && stack.isEmpty());
        } else if (!fixed) {
            if (id.equals("plain")) check("reproduction", growth>0 && stack.isEmpty() && !known);
        } else {
            boolean success = Set.of("learn","block","entity","stack","full","off-learn","creative","fire-learn").contains(id);
            boolean keep = !success || id.equals("creative");
            check(id, growth==0 && uses==0 && !toggle && known==(success || id.equals("known"))
                    && cd==success && (sync>0)==success && stack.getCount()==(keep?count:1)
                    && stack.has(comp)==(sealed && (keep || count>1)));
            if (id.equals("stack")) {
                check(id+" split",returned==1);
                var another = new ItemStack(item);
                another.set(comp,ResourceLocation.parse("beloong:life_heal"));
                p.setItemInHand(hand,another);
                var cow = EntityType.COW.create(world);
                cow.setPos(4,280,3);
                p.interactOn(cow, hand);
                check("same element cooldown",another.has(comp) && !p.getCooldowns().isOnCooldown(ModItems.FIRE_ESSENCE.get()));
                log("same element sealed="+another.has(comp)+" other cooldown="+p.getCooldowns().isOnCooldown(ModItems.FIRE_ESSENCE.get()));
            }
            if (id.equals("full")) check(id+" drop",extra==1 && loose.stream().anyMatch(e->e.getItem().is(item) && !e.getItem().has(comp)));
            if (id.equals("learn")) {
                for (int tick=1;tick<=10;tick++) {
                    p.getCooldowns().tick();
                    if (tick==4 || tick==8 || tick==10) {
                        if (tick==10) {
                            p.setShiftKeyDown(true);
                            p.gameMode.useItem(p,world,stack,hand);
                            check("held shift",stack.getCount()==1 && h.getGrowthUses(item)==0);
                        }
                        p.setShiftKeyDown(false);
                        p.gameMode.useItem(p,world,stack,hand);
                        log("cooldown tick="+tick+" count="+stack.getCount()+" uses="+h.getGrowthUses(item));
                        check("cooldown"+tick, tick==10 ? stack.isEmpty() : stack.getCount()==1);
                    }
                }
            }
        }
    }

    static void live(MinecraftServer s, String cmd) {
        var p=s.getPlayerList().getPlayerByName("TryCaster");
        if(p==null) {log("not connected");return;}
        var magic=MagicData.getData(p);
        var h=DragonStateProvider.getData(p);
        if(!cmd.equals("status")) {
            var type=world.registryAccess().registryOrThrow(DragonSpecies.REGISTRY)
                    .getHolderOrThrow(ResourceKey.create(DragonSpecies.REGISTRY,ResourceLocation.parse("dragonsurvival:cave_dragon")));
            h.setSpecies(p,type);
            h.setDesiredGrowth(p,120);
            h.setGrowth(p,120,true);
            h.isGrowthStopped=true;
            magic.setCurrentSpecies(p,type.getKey());
            magic.getAbilities().clear();
            p.getInventory().clearContent();
            var dark=new ItemStack(ModItems.DARK_ESSENCE.get());
            if(!cmd.equals("emptyLive")) dark.set(ModDataComponents.ESSENCE_SKILL.get(),EXEC);
            if(cmd.equals("offLive")) p.setItemInHand(OFF_HAND,dark);
            else {
                p.setItemInHand(MAIN_HAND,dark);
                p.setItemInHand(OFF_HAND,new ItemStack(ModItems.FIRE_ESSENCE.get()));
            }
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
                    new by.dragonsurvivalteam.dragonsurvival.network.syncing.SyncComplete(p.getId(),h.serializeNBT(p.registryAccess())));
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
                    new by.dragonsurvivalteam.dragonsurvival.network.magic.SyncMagicData(magic.serializeNBT(p.registryAccess())));
            p.inventoryMenu.broadcastChanges();
        }
        log(cmd+" main="+p.getMainHandItem()+" off="+p.getOffhandItem()+" sealed="+p.getMainHandItem().has(ModDataComponents.ESSENCE_SKILL.get())
                +" known="+(magic.getAbility(KEY)!=null)+" growth="+h.getDesiredGrowth()+" stopped="+h.isGrowthStopped+" shift="+p.isShiftKeyDown());
    }

    static void matrix() {
        var p=player("matrix");
        var comp=ModDataComponents.ESSENCE_SKILL.get();
        int n=0;
        for(var item:BuiltInRegistries.ITEM) if(item instanceof com.zonlong.beloong.item.effect.EssenceItem) {
            for(boolean shift:new boolean[]{false,true}) for(boolean sealed:new boolean[]{false,true}) {
                var stack=new ItemStack(item);
                if(sealed) stack.set(comp,ResourceLocation.parse("example:gone"));
                p.setShiftKeyDown(shift);
                boolean actual=com.zonlong.beloong.item.effect.EssenceItem.blocksGrowth(p,stack);
                check("matrix "+item,actual==(shift||sealed));
                n++;
            }
        }
        check("ten elements",n==40);
        check("non-essence",!com.zonlong.beloong.item.effect.EssenceItem.blocksGrowth(p,new ItemStack(Items.STONE)));
        p.setShiftKeyDown(false);
        var unsupported=new ItemStack(ModItems.ICE_ESSENCE.get());
        p.setItemInHand(MAIN_HAND,unsupported);
        var h=DragonStateProvider.getData(p);
        var initial=h.getDesiredGrowth();
        p.gameMode.useItem(p,world,unsupported,MAIN_HAND);
        check("unsupported",unsupported.getCount()==1 && h.getDesiredGrowth()==initial);
        var pos=new BlockPos(3,280,4);
        world.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(pos,Blocks.LEVER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeverBlock.FACE,net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        var sealedItem=new ItemStack(ModItems.DARK_ESSENCE.get());
        sealedItem.set(comp,EXEC);
        p.setItemInHand(MAIN_HAND,sealedItem);
        p.gameMode.useItemOn(p,world,sealedItem,MAIN_HAND,new BlockHitResult(pos.getCenter(),Direction.UP,pos,false));
        boolean powered=world.getBlockState(pos).getValue(net.minecraft.world.level.block.LeverBlock.POWERED);
        var boat=EntityType.BOAT.create(world);
        boat.setPos(4,280,3);
        var ride=p.interactOn(boat,MAIN_HAND);
        check("targets",powered && ride.consumesAction() && p.getVehicle()==boat && sealedItem.has(comp));
        log("matrix samples="+n+" unsupported="+unsupported.getCount()+" lever="+powered+" boat="+(p.getVehicle()==boat));
    }

    public static void run(Object host,String cmd) {
        var s=(MinecraftServer)host;
        if (cmd.equals("stop")) { s.halt(false); return; }
        world=s.overworld();
        world.setChunkForced(0,0,true);
        world.getChunk(0,0);
        if(cmd.equals("warm")) return;
        if(cmd.endsWith("Live") || cmd.equals("status")) {live(s,cmd);return;}
        fixed=cmd.equals("after");
        if(fixed)matrix();
        for(String id:List.of("heart","empty","plain","learn","stack","known","missing","empty-shift",
                "off-plain","off-learn","block","entity","creative","human","unready","full","fire-empty-plain",
                "fire-empty-shift","fire-plain","fire-learn")) {
            try {sample(id);} catch(Throwable ex) {failures.add(id);ex.printStackTrace();}
        }
        log("DONE "+cmd+" failures="+failures);
    }
}
