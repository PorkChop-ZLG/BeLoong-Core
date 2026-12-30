package lab;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import com.zonlong.beloong.item.ModItems;
import com.zonlong.beloong.registry.ModDataComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

public class Client {
    static void log(String message) {System.out.println("ESSCLIENT "+message);}
    static Object stat(String key) throws Exception {return Hook.class.getField(key).get(null);}
    public static void run(Object host,String cmd) throws Exception {
        var mc=(Minecraft)host;
        if(cmd.equals("stop")) {
            if(mc.level!=null){mc.level.disconnect();mc.disconnect(new net.minecraft.client.gui.screens.TitleScreen());}
            mc.stop();return;
        }
        var p=mc.player;
        log(cmd+" screen="+mc.screen+" player="+(p!=null));
        if(cmd.equals("names") && mc.level!=null) {
            var stack=new ItemStack(ModItems.DARK_ESSENCE.get());
            var key=ModDataComponents.ESSENCE_SKILL.get();
            for(String name:new String[]{"beloong:execute","beloong:life_heal","example:gone"}) {
                stack.set(key, ResourceLocation.parse(name));
                log("name "+name+"="+stack.getHoverName().getString()+" foil="+stack.hasFoil());
            }
            stack=ItemStack.parseOptional(mc.level.registryAccess(),(net.minecraft.nbt.CompoundTag)stack.save(mc.level.registryAccess()));
            log("reload="+stack.getHoverName().getString());
            stack.remove(key);
            log("empty="+stack.getHoverName().getString()+" foil="+stack.hasFoil());
            stack.set(key, ResourceLocation.parse("beloong:execute"));
            stack.set(DataComponents.CUSTOM_NAME,Component.literal("MyName"));
            log("anvil="+stack.getHoverName().getString());
            return;
        }
        if(p==null)return;
        if(cmd.equals("ready") && mc.screen!=null && mc.screen.getClass().getSimpleName().equals("OpeningNarration")) {
            var release=mc.screen.getClass().getDeclaredMethod("release");
            release.setAccessible(true);
            release.invoke(null);
        }
        if(mc.screen!=null) mc.setScreen(null);
        var h=DragonStateProvider.getData(p);
        if(cmd.equals("progress"))h.setDesiredGrowth(p,130);
        if(cmd.equals("shift") || cmd.equals("plain")) {
            boolean shift=cmd.equals("shift");
            p.setShiftKeyDown(shift);
            p.connection.send(new ServerboundPlayerCommandPacket(p,shift?
                    ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY:ServerboundPlayerCommandPacket.Action.RELEASE_SHIFT_KEY));
            mc.hitResult=BlockHitResult.miss(p.position(),Direction.DOWN,BlockPos.ZERO);
            var use=Minecraft.class.getDeclaredMethod("startUseItem");
            use.setAccessible(true);
            use.invoke(mc);
        }
        if(cmd.equals("crouch")) {
            mc.options.keyShift.setDown(true);
            p.setShiftKeyDown(true);
        }
        if(cmd.equals("release"))mc.options.keyShift.setDown(false);
        log("state "+p.getMainHandItem().getHoverName().getString()+" / "+p.getOffhandItem().getHoverName().getString()
                +" dragon="+h.isDragon()+" actual="+h.getGrowth()+" desired="+h.getDesiredGrowth()+" shift="+p.isShiftKeyDown()
                +" learned="+(MagicData.getData(p).getAbility(Probe.KEY)!=null)
                +" draws="+stat("draws")+" progress="+stat("progress")+" target="+stat("target"));
        Hook.class.getField("draws").setInt(null,0);
    }
}
