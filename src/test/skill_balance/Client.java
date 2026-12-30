package lab;
import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonAbilityScreen;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

public class Client {
    static int ticks;
    public static void run(Object host,String cmd) throws Exception {
        var mc=(Minecraft)host;
        System.out.println("SKILL screen="+mc.screen+" player="+mc.player);
        if(cmd.equals("stop")) { mc.stop();return; }
        if (cmd.equals("watch")) {
            var proxy=by.dragonsurvivalteam.dragonsurvival.DragonSurvival.PROXY;
            var sounds=proxy.getClass().getDeclaredField("soundInstances");
            sounds.setAccessible(true);
            for (var player : mc.level.players()) {
                var dragon=by.dragonsurvivalteam.dragonsurvival.client.render.ClientDragonRenderer.getDragon(player);
                Object animation=null;
                if(dragon!=null) {
                    var current=dragon.getClass().getDeclaredField("currentAbilityAnimation");
                    current.setAccessible(true);
                    animation=current.get(dragon);
                }
                System.out.println("SKILL watch "+player.getScoreboardName()+" dragon="+(dragon!=null)
                    +" animation="+(animation!=null)+" sounds="+((java.util.Map<?,?>)sounds.get(proxy)).keySet()
                    +" casting="+MagicData.getData(player).isCasting());
            }
            return;
        }
        if (cmd.startsWith("aim")) {
            mc.setScreen(null);
            for (var entity : mc.level.entitiesForRendering()) {
                if (entity instanceof net.minecraft.world.entity.animal.Cow) {
                    mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,entity.getEyePosition());
                }
            }
        }
        if (cmd.equals("marks")) {
            for(var entity:mc.level.entitiesForRendering()) {
                if(entity instanceof net.minecraft.world.entity.animal.Cow)
                    System.out.println("SKILL observed id="+entity.getId()+" mark="+
                        com.zonlong.beloong.compat.healthbars.ExecuteMarkCache.get(entity.getId()));
            }
            return;
        }
        if (cmd.equals("cast")) {
            mc.setScreen(null);
            var magic=MagicData.getData(mc.player);
            boolean started=magic.attemptCast(mc.player,0);
            System.out.println("SKILL client begin "+started);
            if(started) net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new by.dragonsurvivalteam.dragonsurvival.network.magic.SyncBeginCast(mc.player.getId(),0));
            return;
        }
        if (cmd.equals("release")) {
            MagicData.getData(mc.player).stopCasting(mc.player);
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new by.dragonsurvivalteam.dragonsurvival.network.magic.SyncStopCast(mc.player.getId(),java.util.Optional.empty()));
            return;
        }
        if(cmd.equals("respawn")) {mc.player.respawn(); return;}
        if(cmd.equals("leave")) {
            mc.level.disconnect();
            mc.disconnect(new net.minecraft.client.gui.screens.TitleScreen());
            return;
        }
        if(cmd.equals("join")) {
            String hostName="127.0.0.1:26844";
            net.minecraft.client.gui.screens.ConnectScreen.startConnecting(
                new net.minecraft.client.gui.screens.TitleScreen(),mc,
                net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(hostName),
                new net.minecraft.client.multiplayer.ServerData("SkillLab",hostName,net.minecraft.client.multiplayer.ServerData.Type.OTHER),
                true,null);
            return;
        }
        if(cmd.equals("close")) { mc.setScreen(null);return; }
        if(cmd.startsWith("open")) mc.setScreen(new DragonAbilityScreen());
        Hook.action=()->{
            if(++ticks!=10)return;
            Hook.action=null;
            if(mc.player!=null)
                MagicData.getData(mc.player).getAbilities().forEach((k,v)->{
                    if(k.location().getNamespace().equals("beloong"))
                        System.out.println("SKILL panel "+v.id()+" level="+v.level()+" cd="+v.cooldown());
                });
            Screenshot.grab(mc.gameDirectory,cmd+".png",mc.getMainRenderTarget(),
                c->System.out.println("SKILL captured "+cmd));
        };
    }
}
