package lab;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.miauczel.legendary_monsters.damagetype.ModDamageTypes;
import net.miauczel.legendary_monsters.effect.ModEffects;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;

/** One synchronous pass in a disposable world. Emits measurements for both the stock and patched servers. */
public final class Combat {
    private static final String VANILLA = "minecraft:shield", ICE = "frostbitten_shield",
            LEV = "shulker_shield", SPIKE = "spiky_shield", SWORD = "soul_great_sword";
    private static final List<String> SHIELDS = List.of(VANILLA, ICE, LEV, SPIKE);
    private static final int N = 2000;
    private static int serial;
    private final ServerLevel level;
    private final Consumer<String> log;
    private P attacker, defender;
    private IronGolem inside, outside;
    private String mode;
    private int splash, wrong, critEvents, thorns, reflectedBack;
    private float reflected;
    private boolean critical;
    private LivingIncomingDamageEvent incoming;
    private LivingShieldBlockEvent block;
    private final StringBuilder trace = new StringBuilder();

    private Combat(ServerLevel level, Consumer<String> log) { this.level = level; this.log = log; }

    private void check(String label, boolean ok) {
        if (!ok && Probe.candidate) log.accept("FAIL " + label + " for " + mode);
    }

    private static boolean withinRate(int count, int n, double expected) {
        return Math.abs(count - n * expected) <= 4 * Math.sqrt(n * expected * (1 - expected));
    }

    private static ItemStack item(String name) {
        if (name.isEmpty()) return ItemStack.EMPTY;
        var id = ResourceLocation.parse(name.contains(":") ? name : "legendary_monsters:" + name);
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
        if (stack.isEmpty()) throw new IllegalStateException("Missing item " + id);
        return stack;
    }

    // Record the real random values without forcing a success or changing the distribution.
    private static final class Rolls extends LegacyRandomSource {
        int count, last;
        int levitationRolls;
        float levitationValue;
        Rolls() { super(734); }
        @Override public int nextInt(int bound) {
            int value = super.nextInt(bound);
            if (bound == 100) { count++; last = value; }
            return value;
        }
        @Override public float nextFloat() {
            float value = super.nextFloat();
            if (StackWalker.getInstance().walk(frames -> frames.skip(1).findFirst()
                    .map(frame -> frame.getClassName().endsWith(".ShulkerShieldHurtEvent")).orElse(false))) {
                levitationRolls++;
                levitationValue = value;
            }
            return value;
        }
    }

    private static final class P extends FakePlayer {
        final Rolls rolls = new Rolls();
        P(ServerLevel level) throws Exception {
            super(level, new GameProfile(new UUID(53175, ++serial), "LmCombat" + serial));
            var f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(this, 0);
            getAbilities().invulnerable = false;
            setNoGravity(true);
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            setHealth(getMaxHealth());
            moveTo(8.5, 140, 8.5, 0, 0);
        }
        @Override public boolean isInvulnerableTo(DamageSource damage) { return false; }
        @Override public boolean canHarmPlayer(Player other) { return true; }
        @Override public RandomSource getRandom() { return rolls == null ? super.getRandom() : rolls; }
        void charge() { attackStrengthTicker = 100; }
        void step() { tickCount++; doTick(); }
        void hold(String main, String off, InteractionHand hand, int ticks) {
            setItemInHand(InteractionHand.MAIN_HAND, item(main));
            setItemInHand(InteractionHand.OFF_HAND, item(off));
            step();
            step();
            getItemInHand(hand).use(level(), this, hand);
            if (!isUsingItem()) startUsingItem(hand);
            for (int i = 0; i < ticks; i++) step();
            setYRot(0);
            setYHeadRot(0);
            setXRot(0);
            rolls.setSeed(827);
        }
    }

    public static void run(ServerLevel level, Consumer<String> log) throws Exception {
        var c = new Combat(level, log);
        Consumer<CriticalHitEvent> crit = c::crit;
        Consumer<LivingIncomingDamageEvent> hit = c::hit;
        Consumer<LivingShieldBlockEvent> shield = c::shield;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, CriticalHitEvent.class, crit);
        bus.addListener(EventPriority.HIGHEST, true, LivingIncomingDamageEvent.class, hit);
        bus.addListener(EventPriority.LOWEST, true, LivingShieldBlockEvent.class, shield);
        try {
            c.attacks();
            c.shields();
            log.accept("combat DONE");
        } finally {
            bus.unregister(crit);
            bus.unregister(hit);
            bus.unregister(shield);
            if (c.inside != null) c.inside.discard();
            if (c.outside != null) c.outside.discard();
        }
    }

    private void reset() {
        block = null;
        incoming = null;
        trace.setLength(0);
        critical = false;
        critEvents = splash = thorns = 0;
        reflected = 0;
    }

    private void crit(CriticalHitEvent event) {
        if (event.getEntity() != attacker) return;
        if (mode.equals("forced")) event.setCriticalHit(true);
        if (mode.equals("denied")) event.setCriticalHit(false);
        critical = event.isCriticalHit();
        critEvents++;
        trace.append(critical ? "crit>" : "normal>");
    }

    private void hit(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (event.getEntity() == defender && incoming == null) {
            incoming = event;
            trace.append("incoming>");
        }
        if (source.is(ModDamageTypes.ANNIHILATION)) {
            if (event.getEntity() == inside) {
                splash++;
                if (source.getEntity() != attacker || event.getOriginalAmount() !=
                        (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE) / 2) wrong++;
                trace.append(incoming != null && incoming.isCanceled() ? "splashAfterCancel>" : "splash>");
            } else if (event.getEntity() == outside || event.getEntity() == defender || event.getEntity() == attacker) {
                wrong++;
            }
        }
        if (source.is(DamageTypes.THORNS) && source.getEntity() == defender) {
            thorns++;
            reflected = event.getOriginalAmount();
        }
        if (mode != null && mode.equals("dual") && source.is(DamageTypes.THORNS)
                && source.getEntity() == attacker && incoming != event) reflectedBack++;
    }

    private void shield(LivingShieldBlockEvent event) {
        if (event.getEntity() != defender) return;
        block = event;
        trace.append("blockCheck>");
        switch (mode) {
            case "partial" -> event.setBlockedDamage(0.5F);
            case "cancel" -> event.setCanceled(true);
            case "unblocked" -> event.setBlocked(false);
            case "zero" -> event.setBlockedDamage(0);
            default -> { }
        }
    }

    private IronGolem observer(double x) {
        IronGolem golem = EntityType.IRON_GOLEM.create(level);
        golem.setNoAi(true);
        golem.setNoGravity(true);
        golem.moveTo(x, 140, 10.5, 0, 0);
        if (!level.addFreshEntity(golem)) throw new IllegalStateException("witness spawn");
        return golem;
    }

    private static void restore(LivingEntity entity) {
        entity.invulnerableTime = 0;
        entity.setHealth(entity.getMaxHealth());
        entity.setDeltaMovement(Vec3.ZERO);
        entity.removeAllEffects();
    }

    private void attacks() throws Exception {
        inside = observer(11.5);
        outside = observer(13.5);
        for (String kind : List.of("standing", "fall", "sprintFall", "forced", "denied", "bare", "direct", "arrow",
                "ordinary", "blocked", "parried")) {
            mode = kind;
            attacker = new P(level);
            defender = new P(level);
            if (!kind.equals("bare")) attacker.setItemSlot(EquipmentSlot.LEGS, item("annihilator_leggings"));
            attacker.step();
            attacker.step();
            boolean parry = kind.equals("parried"), blocked = kind.equals("blocked");
            if (parry || blocked) defender.hold(parry ? SWORD : ICE, "", InteractionHand.MAIN_HAND, parry ? 1 : 6);
            attacker.moveTo(8.5, 140, 10.5, 180, 0);
            Arrow arrow = new Arrow(EntityType.ARROW, level);
            arrow.setOwner(attacker);
            arrow.moveTo(attacker.position());
            attacker.rolls.setSeed(734);
            int n = parry || blocked || kind.equals("ordinary") ? N : 240;
            int events = 0, crits = 0, hits = 0, cancels = 0, blocks = 0, aoe = 0, noncrit = 0, freezes = 0;
            int invalid = 0, draws = 0, rollMismatch = 0, main = 0;
            var seen = new BitSet(100);
            String success = "-", failure = "-";
            wrong = 0;
            for (int i = 0; i < n; i++) {
                restore(inside);
                restore(outside);
                restore(attacker);
                restore(defender);
                attacker.charge();
                boolean ground = kind.equals("standing") || kind.equals("forced");
                attacker.setOnGround(ground);
                attacker.fallDistance = ground ? 0 : 2;
                attacker.setSprinting(kind.equals("sprintFall"));
                reset();
                int before = attacker.rolls.count;
                switch (kind) {
                    case "direct" -> defender.hurt(attacker.damageSources().playerAttack(attacker), 1);
                    case "arrow" -> defender.hurt(attacker.damageSources().arrow(arrow, attacker), 1);
                    default -> attacker.attack(defender);
                }
                int used = attacker.rolls.count - before;
                draws += used;
                if (used == 1) {
                    seen.set(attacker.rolls.last);
                    if ((attacker.rolls.last < 25) != (splash == 1)) rollMismatch++;
                }
                events += critEvents;
                if (critical) crits++;
                if (incoming != null) {
                    main++;
                    if (incoming.isCanceled()) cancels++;
                    if (incoming.getContainer().getBlockedDamage() > 0) blocks++;
                }
                if (defender.getHealth() < defender.getMaxHealth()) hits++;
                if (attacker.hasEffect(ModEffects.FREEZE)) freezes++;
                if (splash > 1 || attacker.fallDistance != (ground ? 0 : 2)) invalid++;
                if (critical) aoe += splash; else noncrit += splash;
                if (splash > 0 && success.equals("-")) success = trace + "return";
                if (splash == 0 && failure.equals("-")) failure = trace + "return";
            }
            log.accept("G4 mode=" + kind + " n=" + n + " events=" + events + " crit=" + crits
                    + " main=" + main + " lost=" + hits + " blocked=" + blocks + " canceled=" + cancels
                    + " frozen=" + freezes + " critSplash=" + aoe + " noncritSplash=" + noncrit
                    + " invalid=" + invalid + " wrongSourceAmountOrTarget=" + wrong + " rolls=" + draws
                    + " distinct=" + seen.cardinality() + " mismatch=" + rollMismatch
                    + " success=" + success + " failure=" + failure);
            boolean primary = !kind.equals("direct") && !kind.equals("arrow");
            boolean expectCrit = primary && !Set.of("standing", "sprintFall", "denied").contains(kind);
            boolean eligible = expectCrit && !kind.equals("bare");
            check("G4 primary", events == (primary ? n : 0) && crits == (expectCrit ? n : 0)
                    && main == n && invalid == 0 && wrong == 0 && noncrit == 0);
            check("G4 result", hits == (parry || blocked ? 0 : n) && cancels == (parry ? n : 0)
                    && blocks == (blocked ? n : 0) && freezes == blocks);
            check("G4 roll", draws == (eligible ? n : 0) && rollMismatch == 0
                    && (eligible ? aoe > 0 && aoe < n : aoe == 0));
            if (n == N) {
                check("G4 distribution", withinRate(aoe, n, 0.25) && seen.cardinality() == 100);
                check("G4 sequence", success.equals(parry ? "crit>incoming>splashAfterCancel>return"
                        : "crit>incoming>splash>blockCheck>return"));
            }
            defender.releaseUsingItem();
        }
        attacker = null;
        inside.discard();
        outside.discard();
        inside = outside = null;
    }

    private void shields() throws Exception {
        for (var id : SHIELDS) {
            for (var side : List.of("front", "rear", "early", "released", "cancel", "zero", "unblocked",
                    "partial", "pierce", "arrow", "noSource", "magic", "zeroInput", "last")) {
                checkShield(id, "", side, false, side.equals("last") ? 1 : 32);
            }
            for (var other : SHIELDS) {
                if (id.equals(other)) continue;
                for (boolean off : List.of(false, true)) checkShield(id, other, "mixed", off, 12);
            }
            if (id.equals(LEV) || id.equals(SPIKE)) checkShield(id, "", "rate", false, N);
        }
        dualSpikes();
    }

    // Directly damage the raised shield to model a nested thorns source with both defenders facing each other.
    private void dualSpikes() throws Exception {
        mode = "dual";
        attacker = new P(level);
        defender = new P(level);
        defender.hold(SPIKE, "", InteractionHand.MAIN_HAND, 6);
        attacker.hold(SPIKE, "", InteractionHand.MAIN_HAND, 6);
        attacker.moveTo(8.5, 140, 10.5, 180, 0);
        attacker.setYHeadRot(180);
        attacker.rolls.setSeed(704);
        int first = 0, independent = 0;
        reflectedBack = 0;
        for (int i = 0; i < 128; i++) {
            restore(attacker);
            restore(defender);
            reset();
            DamageSource source = i < 64 ? attacker.damageSources().playerAttack(attacker)
                    : attacker.damageSources().thorns(attacker);
            defender.hurt(source, 1);
            if (i < 64) first += thorns;
            else independent += thorns;
        }
        log.accept("G6 dual direct=" + first + "/64 independentThorns=" + independent
                + "/64 reflectedBack=" + reflectedBack + " nestedRolls=" + attacker.rolls.count);
        check("G6 dual", first > 0 && reflectedBack == 0 && attacker.rolls.count == 0);
        attacker.stopUsingItem();
        defender.stopUsingItem();
        attacker = null;
    }

    private void checkShield(String actual, String other, String kind, boolean off, int n) throws Exception {
        mode = kind;
        defender = new P(level);
        var hand = off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        defender.hold(off ? other : actual, off ? actual : other, hand, kind.equals("early") ? 4 : 5);
        if (kind.equals("released")) defender.releaseUsingItem();
        var stack = defender.getItemInHand(hand);
        if (kind.equals("last") && stack.isDamageableItem()) stack.setDamageValue(stack.getMaxDamage() - 1);
        int startDamage = stack.getDamageValue();
        boolean ready = defender.isBlocking();
        IronGolem mob = EntityType.IRON_GOLEM.create(level);
        mob.moveTo(8.5, 140, kind.equals("rear") ? 6.5 : 10.5, 0, 0);
        var arrow = new Arrow(EntityType.ARROW, level) {
            @Override public byte getPierceLevel() { return (byte) (kind.equals("pierce") ? 1 : 0); }
        };
        arrow.setOwner(mob);
        arrow.moveTo(mob.position());
        var sources = defender.damageSources();
        int freeze = 0, levitate = 0, bleed = 0, reflect = 0, invalid = 0, blocked = 0, checked = 0;
        float hp = 0, reflectedHp = 0, sum = 0;
        var seen = new BitSet(100);
        int before = defender.rolls.count;
        int floats = defender.rolls.levitationRolls;
        for (int i = 0; i < n; i++) {
            restore(mob);
            restore(defender);
            reset();
            var source = switch (kind) {
                case "arrow", "pierce" -> sources.arrow(arrow, mob);
                case "noSource" -> sources.generic();
                case "magic" -> sources.indirectMagic(mob, mob);
                default -> sources.mobAttack(mob);
            };
            int previous = defender.rolls.count;
            int previousFloat = defender.rolls.levitationRolls;
            defender.hurt(source, kind.equals("last") ? 5 : kind.equals("zeroInput") ? 0 : 1);
            if (block != null) checked++;
            if (incoming != null) {
                float amount = incoming.getContainer().getBlockedDamage();
                if (amount > 0) blocked++;
                sum += amount;
            }
            hp += defender.getMaxHealth() - defender.getHealth();
            reflectedHp += mob.getMaxHealth() - mob.getHealth();
            var ice = mob.getEffect(ModEffects.FREEZE);
            if (ice != null) {
                freeze++;
                if (ice.getAmplifier() != 0 || ice.getDuration() != 60) invalid++;
            }
            var lev = mob.getEffect(MobEffects.LEVITATION);
            if (lev != null) {
                levitate++;
                if (lev.getAmplifier() != 1 || lev.getDuration() != 40) invalid++;
            }
            if (mob.hasEffect(ModEffects.BLEEDING)) bleed++;
            if (thorns > 0) {
                reflect++;
                if (thorns > 1 || reflected != 5 + (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE) / 4) invalid++;
            }
            if (defender.rolls.count == previous + 1 && SPIKE.equals(actual)) {
                seen.set(defender.rolls.last);
                if ((defender.rolls.last < 50) != (thorns == 1)) invalid++;
            }
            if (defender.rolls.levitationRolls == previousFloat + 1
                    && (defender.rolls.levitationValue < 0.6) != (lev != null)) invalid++;
        }
        log.accept("G6 actual=" + actual + " other=" + (other.isEmpty() ? "air" : other)
                + " mode=" + kind + " off=" + off + " n=" + n + " ready=" + ready
                + " checked=" + checked + " blocked=" + blocked + " amount=" + sum
                + " lost=" + hp + " frozen=" + freeze + " levitated=" + levitate
                + " bleed=" + bleed + " reflected=" + reflect + " reflectedHp=" + reflectedHp
                + " invalid=" + invalid + " rolls=" + (defender.rolls.count - before)
                + " levitationRolls=" + (defender.rolls.levitationRolls - floats)
                + " distinct=" + seen.cardinality() + " damage=" + startDamage + "->" + stack.getDamageValue()
                + " empty=" + stack.isEmpty());
        boolean enabled = switch (kind) {
            case "front", "partial", "arrow", "last", "mixed", "rate" -> true;
            case "magic" -> blocked == n;
            default -> false;
        };
        int frost = enabled && ICE.equals(actual) ? n : 0;
        int floatsExpected = enabled && LEV.equals(actual) ? n : 0;
        int rollsExpected = enabled && SPIKE.equals(actual) && !kind.equals("arrow") ? n : 0;
        String label = "G6 " + actual + "/" + other + "/" + hand;
        check(label + " block", ready == !(kind.equals("early") || kind.equals("released"))
                && checked == (kind.equals("zeroInput") ? 0 : n)
                && (kind.equals("cancel") || blocked == (enabled ? n : 0))
                && (!kind.equals("partial") || sum == 0.5F * n)
                && (!kind.equals("last") || stack.isEmpty()));
        check(label + " effects", invalid == 0 && bleed == 0 && freeze == frost
                && defender.rolls.count - before == rollsExpected && reflect <= rollsExpected
                && defender.rolls.levitationRolls - floats == floatsExpected && levitate <= floatsExpected);
        if (n == N) check(label + " distribution", SPIKE.equals(actual)
                ? withinRate(reflect, n, 0.50) && seen.cardinality() == 100
                : withinRate(levitate, n, 0.60));
        defender.stopUsingItem();
    }
}
