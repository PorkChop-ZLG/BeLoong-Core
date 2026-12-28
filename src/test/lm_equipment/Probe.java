package lab;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.miauczel.legendary_monsters.effect.ModEffects;
import net.miauczel.legendary_monsters.entity.ModEntities;
import net.miauczel.legendary_monsters.entity.ai.BigCannonAttackGoal;
import net.minecraft.world.phys.EntityHitResult;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile.ThrownPhantomDaggerEntity;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.minecraft.world.item.enchantment.Enchantments;
import static net.minecraft.world.entity.EquipmentSlot.*;

/** Launched once on the main thread of a disposable release server. */
public final class Probe {
    static ServerLevel level;
    static int index;
    static boolean candidate;
    static final String SWORD = "soul_great_sword", SCYTHE = "withered_scythe";

    static void log(String line) { System.out.println("LM_TEST " + line); }
    static void check(String line, boolean ok) {
        log((ok ? "PASS " : candidate ? "FAIL " : "BASE ")+line);
    }

    static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(
                id.contains(":") ? id : "legendary_monsters:"+id)));
    }

    static final class P extends FakePlayer {
        P() throws Exception {
            super(Probe.level, new GameProfile(new UUID(170, ++index), "Equip" + index));
            var time = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            time.setAccessible(true);
            time.setInt(this, 0);
            getAbilities().invulnerable = false;
            setNoGravity(true);
            moveTo(8.5, 110, 8.5, 0, 0);
            getRandom().setSeed(index);
        }
        @Override public boolean isInvulnerableTo(DamageSource source) { return false; }
        void step(int ticks) {
            for (int i = 0; i < ticks; i++) {
                tickCount++;
                doTick();
            }
        }
        void wear(EquipmentSlot slot, String id) {
            setItemSlot(slot, stack(id));
            step(2);
            setHealth(getMaxHealth());
        }
        void use() { getMainHandItem().use(Probe.level, this, InteractionHand.MAIN_HAND); }
        float strike(DamageSource source, float amount) {
            setHealth(getMaxHealth());
            invulnerableTime = 0;
            hurt(source, amount);
            return getMaxHealth()-getHealth();
        }
        int cooldown() {
            var tracker = getCooldowns();
            int n = 0;
            while (tracker.isOnCooldown(getMainHandItem().getItem()) && n < 150) {
                tracker.tick();
                n++;
            }
            return n;
        }
        float shield() throws Exception {
            return ((Number) Class.forName("by.frostfiredragonice.frostfire_dragon.common.shield.FrostfireShieldManager")
                    .getMethod("getTotalShield", Player.class).invoke(null, this)).floatValue();
        }
    }

    static void boots() throws Exception {
        var registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var keys = registry.listElements().toList();
        int count=0, mismatches=0;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("legendary_monsters")) continue;
            count++;
            var stack = new ItemStack(item);
            var all = stack.getAllEnchantments(registry);
            for (var h : keys) {
                if (stack.getEnchantmentLevel(h) != all.getLevel(h) || item.getEnchantmentLevel(stack,h) != 0)
                    mismatches++;
            }
        }
        check("matrix items="+count+" enchantments="+keys.size()+" mismatch="+mismatches,
                count==178 && keys.size()==97 && mismatches==0);
        var boots = stack("atmospheric_boots");
        var feather = registry.getOrThrow(Enchantments.FEATHER_FALLING);
        boots.enchant(feather, 2);
        int[] calls = {0};
        java.util.function.Consumer<GetEnchantmentLevelEvent> extra = event -> {
            if (event.getStack() == boots && event.isTargetting(feather)) {
                calls[0]++;
                event.getEnchantments().set(feather, event.getEnchantments().getLevel(feather) + 1);
            }
        };
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, GetEnchantmentLevelEvent.class, extra);
        try {
            int level = boots.getEnchantmentLevel(feather);
            check("feather external=" + level + " calls=" + calls[0], level == 3 && calls[0] == 1);
        } finally {
            bus.unregister(extra);
        }
        var saved = boots.save(level.registryAccess());
        var restored = ItemStack.parseOptional(level.registryAccess(), (net.minecraft.nbt.CompoundTag) saved);
        check("feather restored=" + restored.getEnchantmentLevel(feather), restored.getEnchantmentLevel(feather) == 2);
        var p = new P();
        p.wear(FEET, "atmospheric_boots");
        p.step(5);
        float max=p.getMaxHealth(), shield=p.shield(), lost=p.strike(p.damageSources().generic(),10);
        double speed=p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        var flowId=ResourceLocation.parse("frostfire_dragon:frostfire_flow_speed");
        var speedAttribute=p.getAttribute(Attributes.MOVEMENT_SPEED);
        check("plain max="+max+" shield="+shield+" lost="+lost+" speed="+speed+" flow="+speedAttribute.getModifiers(),
                (max==62 || max==20) && shield==0 && lost==10 && Math.abs(speed-.1)<1e-6
                && speedAttribute.getModifier(flowId)==null);
        var flow=level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(ResourceLocation.parse("frostfire_dragon:frostfire_flow")).orElseThrow();
        p.getItemBySlot(FEET).enchant(flow,1);
        p.step(5);
        check("flow I speed="+speedAttribute.getValue()+" modifier="+speedAttribute.getModifiers(),
                Math.abs(speedAttribute.getValue()-.12)<1e-6 && speedAttribute.getModifier(flowId)!=null);
        p.wear(FEET, "minecraft:air");
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1064.96);
        p.wear(FEET, "atmospheric_boots");
        p.step(5);
        check("high max="+p.getMaxHealth()+" shield="+p.shield(), p.shield()==0);
        p.wear(FEET, "minecraft:air");
        check("removed shield="+p.shield(), p.shield()==0);
        var holder = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(ResourceLocation.parse("frostfire_dragon:frostfire_resonance")).orElseThrow();
        for (String id : List.of("fiery_boots","atmospheric_boots")) {
            var q = new P();
            var s = stack(id);
            s.enchant(holder,1);
            s.enchant(registry.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.PROTECTION),2);
            q.setItemSlot(FEET,s);
            q.step(5);
            boolean equal = keys.stream().allMatch(k -> s.getEnchantmentLevel(k)==s.getTagEnchantments().getLevel(k));
            check(id+" trueEnchant="+equal+" shield="+q.shield()+" level="+s.getEnchantmentLevel(holder),
                    equal && Math.abs(q.shield()-q.getMaxHealth()*.15)<.001);
        }
    }

    static void armor() throws Exception {
        for (String id : List.of("minecraft:air","chorus_mask","shulker_helmet","withered_ribcage","mossy_chestplate","annihilator_boots")) {
            var p=new P();
            if(stack(id).getItem() instanceof ArmorItem armor) p.wear(armor.getEquipmentSlot(),id);
            var effects=List.of(ModEffects.CHORUSINFECTION,MobEffects.LEVITATION,MobEffects.WITHER,
                    MobEffects.POISON,MobEffects.WEAKNESS,MobEffects.MOVEMENT_SLOWDOWN);
            for(var e : effects) p.addEffect(new MobEffectInstance(e,160));
            p.step(3);
            StringBuilder flags=new StringBuilder();
            for(var e : effects) flags.append(p.hasEffect(e)?1:0);
            String expected=switch(id) {
                case "chorus_mask" -> "011111";
                case "shulker_helmet" -> "101111";
                case "withered_ribcage" -> "110111";
                case "mossy_chestplate" -> "111011";
                case "annihilator_boots" -> "111100";
                default -> "111111";
            };
            check(id+" effects="+flags, expected.contentEquals(flags));
        }
        var p=new P();
        var infection=ModEffects.CHORUSINFECTION;
        p.wear(MAINHAND,"chorus_mask");
        boolean before=p.addEffect(new MobEffectInstance(infection,160));
        p.wear(HEAD,"chorus_mask");
        boolean clear=!p.hasEffect(infection);
        boolean blocked=!p.addEffect(new MobEffectInstance(infection,200));
        p.forceAddEffect(new MobEffectInstance(infection,200),null);
        boolean force=!p.hasEffect(infection);
        p.wear(HEAD,"minecraft:air");
        boolean after=p.addEffect(new MobEffectInstance(infection,250));
        check("mask hand/clear/deny/force/remove="+List.of(before,clear,blocked,force,after),
                before && clear && blocked && force && after);
        var chest=new P();
        chest.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        chest.setHealth(1000);
        chest.wear(CHEST,"annihilator_chestplate");
        chest.setHealth(chest.getMaxHealth()*.5f+1);
        chest.step(1);
        boolean above=chest.hasEffect(ModEffects.UNBREAKABLE);
        chest.setHealth(chest.getMaxHealth()*.5f);
        chest.step(1);
        int start=chest.hasEffect(ModEffects.UNBREAKABLE)?chest.getEffect(ModEffects.UNBREAKABLE).getDuration():-1;
        chest.step(1);
        int end=chest.hasEffect(ModEffects.UNBREAKABLE)?chest.getEffect(ModEffects.UNBREAKABLE).getDuration():-1;
        check("chest above="+above+" half="+start+"/"+end,!above && start==80 && end==79);
        chest.removeEffect(ModEffects.UNBREAKABLE);
        chest.setHealth(chest.getMaxHealth() * .4f);
        chest.step(1);
        boolean during = chest.hasEffect(ModEffects.UNBREAKABLE);
        chest.step(405);
        chest.setHealth(chest.getMaxHealth() * .4f);
        chest.step(1);
        boolean afterCooldown = chest.hasEffect(ModEffects.UNBREAKABLE);
        check("chest below half during=" + during + " after=" + afterCooldown, !during && afterCooldown);
    }

    static void controls() throws Exception {
        for(String id : ("knights_sword anchor_handle fiery_jaw golden_halbert the_great_frost sharp_battle_axe "
                +"somber_key enderitium_sword chorus_blade dinosaur_bone_club mossy_hammer void_sword "
                +"withered_scythe resurrected_javelin wand_of_clouds shattered_greatsword axe_of_lightning "
                +"monstrous_anchor soul_great_sword the_tesseract enderitium_axe sand_cannon chorus_cannon atom_splitter").split(" ")) {
            var s=stack(id);
            if(s.isEmpty()) throw new IllegalStateException(id);
            StringBuilder line=new StringBuilder("attributes "+id);
            s.forEachModifier(MAINHAND,(key, mod)->line.append(" ").append(key.getRegisteredName())
                    .append("/").append(mod.id()).append("/").append(mod.operation()).append("/").append(mod.amount()));
            log(line.toString());
        }
        for (String weapon:List.of("minecraft:iron_axe","axe_of_lightning")) {
            var p=new P();
            p.wear(MAINHAND,weapon);
            p.wear(HEAD,"blastproof_helmet");
            p.wear(FEET,"atmospheric_boots");
            var damage=p.damageSources();
            java.util.function.Consumer<net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent> listen =
                event -> { if(event.getEntity()==p) log("reduction "+weapon+" "+event.getSource().getMsgId()+" "+event.getAmount()); };
            var bus=net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
            bus.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                    net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent.class,listen);
            try {
                p.strike(damage.fall(),10);
                p.strike(damage.explosion(null,null),10);
                var attacker = EntityType.IRON_GOLEM.create(level);
                p.strike(damage.explosion(attacker,attacker),10);
            } finally { bus.unregister(listen); }
        }
    }

    static void lightning() throws Exception {
        for(int i=0;i<3;i++) {
            var p=new P();
            p.wear(i==2?OFFHAND:MAINHAND,i==0?"minecraft:iron_axe":"axe_of_lightning");
            var damage=p.damageSources();
            var values=List.of(p.strike(damage.lightningBolt(),8),p.strike(damage.generic(),8),
                    p.strike(damage.generic(),8),p.strike(damage.lightningBolt(),8),p.strike(damage.lightningBolt(),8));
            float bolt=i==1?0:8;
            check("lightning "+i+"="+values,values.equals(List.of(bolt,8f,8f,bolt,bolt)));
        }
        var p = new P();
        var damage = p.damageSources();
        p.wear(MAINHAND, "axe_of_lightning");
        float fire = p.strike(damage.onFire(), 8);
        float magic = p.strike(damage.magic(), 8);
        float bolt = p.strike(damage.lightningBolt(), 8);
        p.wear(MAINHAND, "minecraft:air");
        float unarmed = p.strike(damage.lightningBolt(), 8);
        check("axe fire/magic/bolt/unarmed=" + List.of(fire, magic, bolt, unarmed),
                fire == 8 && magic == 8 && bolt == 0 && unarmed == 8);
    }

    static void sword() throws Exception {
        var a=new P();
        var b=new P();
        a.wear(MAINHAND,SWORD);
        b.wear(MAINHAND,SWORD);
        a.setShiftKeyDown(true);
        a.use();
        a.step(2);
        b.use();
        b.step(1);
        check("sword first="+b.isUsingItem(),b.isUsingItem());
        b.step(1);
        boolean second=b.isUsingItem();
        b.step(1);
        int cd=b.cooldown();
        check("sword second="+second+" third="+b.isUsingItem()+" cooldown="+cd,second && !b.isUsingItem() && cd==19);
        a.releaseUsingItem();
        a.setShiftKeyDown(false);
        a.use();
        b.use();
        var mob=EntityType.IRON_GOLEM.create(level);
        mob.moveTo(8.5,110,10.5,0,0);
        boolean parried=!a.hurt(a.damageSources().mobAttack(mob),2);
        b.releaseUsingItem();
        a.releaseUsingItem();
        int success=a.cooldown(), miss=b.cooldown();
        check("parry="+parried+" cooldown="+success+"/"+miss,parried && success==70 && miss==20);
        for(int t : List.of(19,20,21)) daggers(t);
    }

    static void daggers(int ticks) throws Exception {
        var a=new P();
        var b=new P();
        b.moveTo(13.5,110,8.5,180,0);
        var x=EntityType.IRON_GOLEM.create(level);
        var y=EntityType.IRON_GOLEM.create(level);
        x.moveTo(8.5,110,12.5,0,0);
        y.moveTo(13.5,110,4.5,0,0);
        level.addFreshEntity(x);
        level.addFreshEntity(y);
        for (P p:List.of(a,b)) {
            p.wear(MAINHAND,SWORD);
            p.setShiftKeyDown(true);
            p.use();
        }
        for(int i=0;i<ticks;i++){
            a.setYHeadRot(0);
            a.step(1);
            b.setYHeadRot(180);
            b.step(1);
        }
        a.releaseUsingItem();
        b.releaseUsingItem();
        int total=0,correct=0;
        for (var d:level.getEntitiesOfClass(ThrownPhantomDaggerEntity.class,a.getBoundingBox().inflate(16))) {
            total++;
            if (d.returnEntity()==(d.getX()<11?x:y)) correct++;
            d.discard();
        }
        x.discard();
        y.discard();
        int ca=a.cooldown(),cb=b.cooldown();
        check("daggers ticks="+ticks+" total="+total+" correct="+correct+" cooldown="+ca+"/"+cb,
                total==(ticks<20?0:12) && total==correct && ca==cb && ca==(ticks<20?0:120));
    }

    static void scythe() throws Exception {
        var a=new P();
        var b=new P();
        b.moveTo(14,110,9,0,0);
        a.wear(MAINHAND,SCYTHE);
        b.wear(MAINHAND,SCYTHE);
        a.setYRot(12); a.setXRot(4);
        b.setYRot(129); b.setXRot(38);
        a.use(); a.step(1);
        b.use(); b.step(1);
        a.step(1);
        check("scythe A="+a.getYRot()+","+a.getXRot()+" B="+b.getYRot()+","+b.getXRot(),
                a.getYRot()==12 && a.getXRot()==4 && b.getYRot()==129 && b.getXRot()==38);
        b.releaseUsingItem();
        a.setYRot(70);
        a.step(1);
        int early=b.cooldown();
        boolean locked=a.getYRot()==12;
        a.step(17);
        int complete=a.cooldown();
        check("scythe locked="+locked+" cooldown="+complete+"/"+early, locked && early==120 && complete==74);
    }

    static void previousFixes() throws Exception {
        for (var type : List.of(ModEntities.SOUL_JAVELIN.get(), ModEntities.SOUL_TRIDENT.get())) {
            var projectile = type.create(level);
            var target = EntityType.IRON_GOLEM.create(level);
            projectile.moveTo(8.5, 170, 8.5, 0, 0);
            target.moveTo(8.5, 170, 8.5, 0, 0);
            var hit = projectile.getClass().getDeclaredMethod("onHitEntity", EntityHitResult.class);
            hit.setAccessible(true);
            float hp = target.getHealth();
            hit.invoke(projectile, new EntityHitResult(target));
            var source = target.getLastDamageSource();
            check("ownerless " + type + " loss=" + (hp - target.getHealth()) + " source=" + source,
                    hp > target.getHealth() && source != null && source.getEntity() == null);
        }
        var sentinel = (PathfinderMob) BuiltInRegistries.ENTITY_TYPE.get(
                ResourceLocation.parse("legendary_monsters:dune_sentinel")).create(level);
        sentinel.moveTo(8.5, 170, 8.5, 0, 0);
        var target = EntityType.IRON_GOLEM.create(level);
        target.moveTo(8.5, 170.5, 8.5, 0, 0);
        level.addFreshEntity(target);
        try {
            var attack = BigCannonAttackGoal.class.getDeclaredMethod("performAttack", LivingEntity.class);
            attack.setAccessible(true);
            attack.invoke(new BigCannonAttackGoal(sentinel, 1, false), target);
            var motion = target.getDeltaMovement();
            check("sentinel lost target same XZ motion=" + motion, sentinel.getTarget() == null
                    && Double.isFinite(motion.lengthSqr()) && motion.y != 0);
        } finally {
            target.discard();
        }
    }

    public static void run(Object server, String request) throws Exception {
        level=((MinecraftServer)server).overworld();
        var cases=Arrays.asList(request.split(" "));
        candidate=cases.contains("B");
        level.getChunk(0,0);
        if(cases.contains("X")) controls();
        if(cases.contains("G1")) boots();
        if(cases.contains("G7") || cases.contains("T1")) armor();
        if(cases.contains("G5")) lightning();
        if(cases.contains("G2")) sword();
        if(cases.contains("G3")) scythe();
        if(cases.contains("G2") || cases.contains("G3")) Weapons.run();
        if(cases.contains("G4") || cases.contains("G6") || cases.contains("T2"))
            Combat.run(level, Probe::log);
        if (cases.contains("X") && !cases.contains("R")) previousFixes();
        log("DONE");
    }
}
