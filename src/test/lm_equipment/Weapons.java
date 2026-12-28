package lab;

import java.util.function.Consumer;
import net.miauczel.legendary_monsters.config.ModConfig;
import net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile.ThrownPhantomDaggerEntity;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

import static lab.Probe.*;
import static net.minecraft.world.entity.EquipmentSlot.*;

/** Additional G2/G3 tests. The same probe runs on installations with and without the patch. */
final class Weapons {
    static void run() throws Exception {
        interruption();
        parry();
        startDenied();
        dash();
        hit();
        disabledParry();
        blockedAim();
        inventoryRoundTrip();
    }

    private static void disabledParry() throws Exception {
        var config = ModConfig.MOB_CONFIG.canSoulGreatSwordUseParry;
        boolean saved = config.get();
        try {
            config.set(false);
            config.clearCache();
            var p = new P();
            p.wear(MAINHAND, SWORD);
            p.use();
            var mob = EntityType.IRON_GOLEM.create(level);
            mob.moveTo(8.5, 110, 10.5, 0, 0);
            float hp = p.getHealth(), mobHp = mob.getHealth();
            boolean accepted = p.hurt(p.damageSources().mobAttack(mob), 4);
            float lost = hp - p.getHealth(), counter = mobHp - mob.getHealth();
            p.step(4);
            boolean held = p.isUsingItem();
            p.releaseUsingItem();
            int cd = p.cooldown();
            check("sword disabled accepted=" + accepted + " held=" + held + " cooldown=" + cd
                            + " config=" + config.get() + " lost=" + lost + " counter=" + counter,
                    !config.get() && accepted && lost > 0 && counter == 0 && held && cd == 0);
        } finally {
            config.set(saved);
            config.clearCache();
        }
    }

    private static void blockedAim() throws Exception {
        var p = new P();
        p.wear(MAINHAND, SWORD);
        p.setShiftKeyDown(true);
        var victim = EntityType.IRON_GOLEM.create(level);
        victim.moveTo(8.5, 110, 14.5, 0, 0);
        if (!level.addFreshEntity(victim)) throw new IllegalStateException("could not place dagger target");
        var wall = p.blockPosition().south(2);
        var previous = level.getBlockState(wall);
        try {
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            p.use();
            p.step(20);
            p.releaseUsingItem();
            int count = 0, through = 0;
            for (var dagger : level.getEntitiesOfClass(ThrownPhantomDaggerEntity.class, p.getBoundingBox().inflate(3))) {
                count++;
                if (dagger.returnEntity() == victim) through++;
                dagger.discard();
            }
            check("daggers occlusion count=" + count + " throughWall=" + through, count == 6 && through == 0);
        } finally {
            victim.discard();
            level.setBlockAndUpdate(wall, previous);
        }
    }

    private static void inventoryRoundTrip() throws Exception {
        for (String id : new String[] {SWORD, SCYTHE}) {
            var p = new P();
            p.wear(MAINHAND, id);
            var initial = p.getMainHandItem().copy();
            p.setYRot(12);
            p.use();
            p.step(2);
            var data = p.getInventory().save(new ListTag());
            var q = new P();
            q.getInventory().load(data);
            q.step(2);
            boolean same = ItemStack.isSameItemSameComponents(initial, p.getMainHandItem())
                    && ItemStack.isSameItemSameComponents(initial, q.getMainHandItem());
            q.setYRot(129);
            q.use();
            q.step(1);
            boolean fresh = q.isUsingItem() && q.getYRot() == 129;
            p.step(1);
            boolean independent = id.equals(SWORD) ? !p.isUsingItem() && p.cooldown() == 19
                    : p.isUsingItem() && p.getYRot() == 12;
            check("inventory " + id + " components=" + same + " fresh=" + fresh + " independent=" + independent,
                    same && fresh && independent);
            p.stopUsingItem();
            q.stopUsingItem();
        }
    }

    private static void interruption() throws Exception {
        var p = new P();
        p.wear(MAINHAND, SWORD);
        p.wear(OFFHAND, SWORD);
        p.use();
        p.step(2);
        p.setItemSlot(MAINHAND, p.getMainHandItem().copy());
        p.step(1);
        int cd = p.cooldown();
        check("sword equivalent replacement cd=" + cd, !p.isUsingItem() && cd == 19);

        p.use();
        p.step(2);
        p.setItemSlot(MAINHAND, stack("minecraft:stick"));
        p.step(1);
        boolean stopped = !p.isUsingItem();
        p.getOffhandItem().use(level, p, InteractionHand.OFF_HAND);
        p.step(1);
        boolean offhand = p.isUsingItem() && p.getUsedItemHand() == InteractionHand.OFF_HAND;
        check("sword switch stop=" + stopped + " fresh offhand=" + offhand, stopped && offhand);
        p.releaseUsingItem();

        p = new P();
        p.wear(MAINHAND, SWORD);
        p.use();
        p.step(2);
        var owner = p;
        Consumer<LivingEntityUseItemEvent.Stop> deny = e -> {
            if (e.getEntity() == owner) e.setCanceled(true);
        };
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST, LivingEntityUseItemEvent.Stop.class, deny);
        try {
            p.releaseUsingItem();
        } finally {
            bus.unregister(deny);
        }
        boolean clean = !p.isUsingItem() && p.cooldown() == 0;
        p.use();
        p.step(1);
        check("sword cancelled release clear=" + clean + " restart=" + p.isUsingItem(),
                clean && p.isUsingItem());
        p.releaseUsingItem();
    }

    private static void parry() throws Exception {
        for (boolean bypass : new boolean[] {false, true}) {
            var p = new P();
            p.wear(MAINHAND, SWORD);
            p.use();
            p.setHealth(p.getMaxHealth() / 2);
            var mob = EntityType.IRON_GOLEM.create(level);
            mob.moveTo(8.5, 110, 10.5, 0, 0);
            float hp = p.getHealth(), mobHp = mob.getHealth();
            boolean accepted = p.hurt(bypass ? p.damageSources().indirectMagic(mob, mob)
                    : p.damageSources().mobAttack(mob), 4);
            float change = p.getHealth() - hp, reflected = mobHp - mob.getHealth();
            p.releaseUsingItem();
            int cd = p.cooldown();
            check("parry bypass=" + bypass + " accepted=" + accepted + " hpChange=" + change
                            + " reflected=" + reflected + " cd=" + cd,
                    bypass ? accepted && change < 0 && reflected == 0 && cd == 20
                            : !accepted && change > 0 && reflected > 0 && cd == 70);
        }
    }

    private static void startDenied() throws Exception {
        var p = new P();
        var q = new P();
        p.wear(MAINHAND, SCYTHE);
        q.wear(MAINHAND, SCYTHE);
        p.setYRot(15);
        p.use();
        p.setYRot(75);
        p.use(); // Already using this item. Neither this nor q's failed start may change p's trajectory.
        p.step(1);
        boolean unchanged = p.getYRot() == 15;
        Consumer<LivingEntityUseItemEvent.Start> deny = e -> {
            if (e.getEntity() == q) e.setCanceled(true);
        };
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST, LivingEntityUseItemEvent.Start.class, deny);
        try {
            q.setYRot(125);
            q.use();
        } finally {
            bus.unregister(deny);
        }
        p.step(1);
        check("scythe repeated=" + unchanged + " denied=" + !q.isUsingItem() + " yaw=" + p.getYRot(),
                unchanged && !q.isUsingItem() && p.getYRot() == 15);
        p.releaseUsingItem();
    }

    // Call the actual item callback at the ground/air transition, before movement integration and drag.
    private static Vec3 advance(P p, int tick, boolean grounded) {
        p.setDeltaMovement(Vec3.ZERO);
        p.setOnGround(grounded);
        p.getUseItem().onUseTick(level, p, p.getUseItem().getUseDuration(p) - tick);
        return p.getDeltaMovement();
    }

    private static void dash() throws Exception {
        var a = new P();
        var b = new P();
        a.wear(MAINHAND, SCYTHE);
        b.wear(MAINHAND, SCYTHE);
        a.setYRot(0);
        a.setXRot(0);
        a.use();
        var grounded = advance(a, 1, true);
        var airborne = advance(a, 2, false);
        for (int t = 3; t <= 18; t++) advance(a, t, t == 18);
        b.setYRot(90);
        b.use();
        var other = advance(b, 1, false);
        var edge = advance(a, 19, false);
        var end = advance(a, 20, false);
        int cd = a.cooldown();
        check("scythe ground=" + grounded + " air=" + airborne + " other=" + other
                        + " edge=" + edge + " end=" + end + " cd=" + cd,
                Math.abs(grounded.z - .4/6) < 1e-5 && airborne.lengthSqr() == 0 && other.lengthSqr() == 0
                        && Math.abs(edge.z - 4 * .4/6) < 1e-5 && end.lengthSqr() == 0 && cd == 75);
        a.stopUsingItem();
        b.releaseUsingItem();
    }

    private static void hit() throws Exception {
        var p = new P();
        p.wear(MAINHAND, SCYTHE);
        var victim = EntityType.IRON_GOLEM.create(level);
        victim.moveTo(p.getX(), p.getY(), p.getZ() + 1.4, 0, 0);
        if (!level.addFreshEntity(victim)) throw new IllegalStateException("could not place scythe target");
        try {
            float before = victim.getHealth();
            p.use();
            advance(p, 1, true);
            var effect = victim.getEffect(MobEffects.WITHER);
            var motion = victim.getDeltaMovement();
            check("scythe victim loss=" + (before - victim.getHealth()) + " wither=" + effect
                            + " motion=" + motion,
                    before > victim.getHealth() && effect != null && effect.getAmplifier() == 1
                            && effect.getDuration() == 100 && Double.isFinite(motion.lengthSqr())
                            && motion.z > 0 && motion.y > 0);
            p.releaseUsingItem();
        } finally {
            victim.discard();
        }
    }
}
