package lab;

import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateHandler;
import by.dragonsurvivalteam.dragonsurvival.common.capability.DragonStateProvider;
import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DSDataComponents;
import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DragonSoulData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.body.DragonBody;
import by.dragonsurvivalteam.dragonsurvival.util.ResourceHelper;
import com.google.gson.Gson;
import io.netty.buffer.Unpooled;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** Isolated, post-launch contract checks. No calls to the candidate's implementation helpers. */
final class DualProbe {
    private static final String SKIN = "skin_data", PREF = "render_custom_skin";
    private final ServerPlayer player;
    private final DragonStateHandler handler;
    private final ItemStack sample;
    private final CompoundTag full;
    private final String key;

    DualProbe(ServerPlayer player, ItemStack sample) {
        this.player = player;
        this.sample = sample;
        handler = DragonStateProvider.getData(player);
        full = soul(sample).dragonData().copy();
        key = full.getString("dragon_species");
    }

    private static DragonSoulData soul(ItemStack stack) {
        return stack.get(DSDataComponents.DRAGON_SOUL.get());
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private ItemStack source(CompoundTag data) {
        var result = sample.copy();
        result.set(DSDataComponents.DRAGON_SOUL.get(), new DragonSoulData(data.copy(),
                soul(sample).abilityData().copy(), soul(sample).scale()));
        return result;
    }

    private void use(ItemStack stack) {
        player.getInventory().setItem(0, stack);
        stack.finishUsingItem(player.level(), player);
    }

    private CompoundTag skins() {
        return handler.getSkinData().serializeNBT(player.registryAccess());
    }

    private void save(ItemStack stack, String name) throws Exception {
        NbtIo.write((CompoundTag) stack.save(player.registryAccess()), Path.of("../" + name + ".nbt"));
    }

    private static void mark(CompoundTag preset, float hue) {
        for (String name : preset.getAllKeys()) {
            var eyes = preset.getCompound(name).getCompound("EYES");
            if (eyes.contains("hue")) {
                eyes.putFloat("hue", hue);
                eyes.putBoolean("glowing", true);
            }
        }
    }

    void contract(String group) throws Exception {
        var access = player.registryAccess();
        var original = sample.save(access).copy();
        var recipient = full.copy();
        var table = recipient.getCompound(SKIN);
        table.putBoolean(PREF, false);
        for (String id : table.getAllKeys()) mark(table.getCompound(id), .8125f);
        handler.deserializeNBT(access, recipient);
        var before = skins();
        require(before.contains(key) && before.size() > 2, "missing baseline");
        handler.revertToHumanForm(player, true);
        var incoming = source(full);
        use(incoming);
        var after = skins();
        var expected = before.copy();
        expected.put(key, full.getCompound(SKIN).getCompound(key).copy());
        boolean otherPreserved = after.equals(expected);
        require(handler.isDragon() && soul(incoming) == null, "not withdrawn");
        var out = new ItemStack(sample.getItem());
        use(out);
        require(!handler.isDragon() && soul(out) != null, "not stored");
        var transferred = soul(out).dragonData().getCompound(SKIN);
        save(out, "stored");
        boolean compact = transferred.size() == 1 && transferred.getCompound(key).equals(expected.getCompound(key));
        System.out.println("DUAL_CONTRACT " + new Gson().toJson(Map.of("group",group, "initial",before.size(),
                "storedKeys",transferred.size(),"compact",compact,"otherPreserved",otherPreserved,
                "preference",after.getBoolean(PREF),"target",after.getCompound(key).equals(expected.getCompound(key)))));
        if (!group.equals("dual")) {
            require(!compact && !otherPreserved && after.getBoolean(PREF), "baseline did not reproduce");
            return;
        }
        require(compact && otherPreserved, "A1 failed");
        save(out,"slim");
        use(out);
        var exchange = source(recipient);
        for (int i=0; i<20; i++) {
            var previous = skins();
            var donor = soul(exchange).dragonData().getCompound(SKIN).getCompound(key).copy();
            use(exchange);
            var outgoing = soul(exchange).dragonData().getCompound(SKIN);
            require(outgoing.size() == 1 && outgoing.getCompound(key).equals(previous.getCompound(key)), "exchange outgoing");
            previous.put(key,donor);
            require(previous.equals(skins()), "exchange incoming");
        }
        require(skins().equals(expected), "round trip");
        var missing = full.copy();
        missing.remove(SKIN);
        use(source(missing));
        require(skins().equals(expected), "missing skin overwritten");
        require(sample.save(access).equals(original), "input mutated");
        System.out.println("DUAL_SWAP_PASS 20");
    }

    private CompoundTag form(String requested) {
        var access = player.registryAccess();
        var species = ResourceHelper.keys(access, DragonSpecies.REGISTRY).stream()
                .filter(k -> k.location().toString().equals(requested)).findFirst().orElseThrow();
        var dragon = access.holderOrThrow(species);
        var data = full.copy();
        data.putString("dragon_species", requested);
        var bodies = dragon.value().bodies();
        var body = ResourceHelper.all(access, DragonBody.REGISTRY).stream()
                .filter(b -> bodies.size() == 0 ? b.value().isDefault() : bodies.contains(b))
                .map(b -> b.getKey().location().toString()).sorted().findFirst().orElseThrow();
        data.putString("dragon_body", body);
        data.putString("dragon_stage", dragon.value().getStartingStage(access).getKey().location().toString());
        data.putDouble("growth", dragon.value().getStartingGrowth(access));
        return data;
    }

    void registry(String group) throws Exception {
        var access = player.registryAccess();
        boolean dual = group.equals("dual");
        var table = full.getCompound(SKIN);
        var species = new TreeSet<>(table.getAllKeys());
        species.remove(PREF);
        for (String id : species) {
            handler.deserializeNBT(access, form(id));
            var before = skins();
            var output = handler.serializeNBT(access, true).getCompound(SKIN);
            require(output.size() == (dual ? 1 : before.size()), "count " + id);
            require(output.getCompound(id).equals(before.getCompound(id)), "preset " + id);
            var normal = handler.serializeNBT(access);
            require(normal.getCompound(SKIN).equals(before), "ordinary save " + id);
            handler.deserializeNBT(access, normal);
            require(skins().equals(before), "ordinary load " + id);
        }
        System.out.println("DUAL_SPECIES " + species);
        String star = species.stream().filter(id -> id.equals("star_dragon:star_dragon")).findFirst().orElseThrow();
        handler.revertToHumanForm(player, true);
        use(source(full));
        var expected = skins();
        var incoming = form(star);
        mark(incoming.getCompound(SKIN).getCompound(star), .3125f);
        var other = source(incoming);
        other.set(DSDataComponents.DRAGON_SOUL.get(), new DragonSoulData(incoming, new CompoundTag(), 1));
        var starPreset = incoming.getCompound(SKIN).getCompound(star).copy();
        use(other);
        require(handler.speciesKey().location().toString().equals(star), "not star");
        require(soul(other).dragonData().getString("dragon_species").equals(key), "outgoing species");
        if (dual) {
            mark(incoming.getCompound(SKIN).getCompound(star), .875f);
            expected.put(star, starPreset);
            require(skins().equals(expected), "star lazy alias");
        }
        use(other);
        require(handler.speciesKey().location().toString().equals(key), "not original");
        if (dual) {
            require(skins().equals(expected), "lost star");
            require(soul(other).dragonData().getCompound(SKIN).getCompound(star).equals(starPreset), "star return");
        }
        save(other, "star");
        for (boolean mixed : new boolean[]{false,true}) {
            var legacy = mixed ? source(full) : new ItemStack(sample.getItem());
            var tag = new CompoundTag();
            var marked = full.copy();
            mark(marked.getCompound(SKIN).getCompound(key), .6875f);
            tag.put(DragonSoulData.DRAGON, marked);
            tag.put(DragonSoulData.ABILITIES, soul(sample).abilityData().copy());
            tag.putString("marker","legacy");
            legacy.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            use(legacy);
            var remaining = legacy.get(DataComponents.CUSTOM_DATA).copyTag();
            require(remaining.size()==1 && remaining.getString("marker").equals("legacy"), "legacy cleanup");
            require(skins().getCompound(key).equals(marked.getCompound(SKIN).getCompound(key)), "legacy priority");
        }
        var empty = new ItemStack(sample.getItem());
        empty.set(DSDataComponents.DRAGON_SOUL.get(), DragonSoulData.EMPTY);
        use(empty);
        require(!handler.isDragon() && soul(empty).dragonData().contains("dragon_species"), "EMPTY");
        System.out.println("DUAL_REGISTRY_PASS " + group + " " + species.size());
    }

    private void packetSizes(ItemStack stack, String group) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        try {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,stack);
            int bytes = buf.readableBytes();
            require(ItemStack.matches(stack, ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)), "wire round trip");
            for (int n : new int[]{1, 2, 4, 27}) {
                buf.clear();
                var contents = NonNullList.withSize(63,ItemStack.EMPTY);
                for (int i = 0; i < n; i++) contents.set(i, stack.copy());
                var packet = new ClientboundContainerSetContentPacket(1, 7, contents, ItemStack.EMPTY);
                ClientboundContainerSetContentPacket.STREAM_CODEC.encode(buf, packet);
                System.out.println("DUAL_BYTES " + group + " " + n + " " + bytes + " " + buf.readableBytes());
            }
        } finally {
            buf.release();
        }
    }

    private static volatile Object sink;

    void measure(String group, int round) {
        var access = player.registryAccess();
        // Keep rewards from thousands of artificial uses out of DS's canPoseFit collision queries.
        if (round >= 50) {
            require(java.nio.file.Files.exists(Path.of("../empty-lab"))
                    && player.server.isDedicatedServer() && player.server.getPlayerCount() == 0,
                    "requires a disposable lab server");
            player.setPos(0.5, 1024, 0.5);
        }
        use(source(full));
        handler.deserializeNBT(access, full.copy());
        var stack = new ItemStack(sample.getItem());
        use(stack);
        packetSizes(stack, group);
        var metrics = ManagementFactory.getPlatformMXBean(com.sun.management.ThreadMXBean.class);
        long thread = Thread.currentThread().threadId();
        var alternate = form("star_dragon:star_dragon");
        if (group.equals("dual")) {
            var selected = new CompoundTag();
            selected.put("star_dragon:star_dragon", alternate.getCompound(SKIN).getCompound("star_dragon:star_dragon"));
            alternate.put(SKIN, selected);
        }
        var star = sample.copy();
        star.set(DSDataComponents.DRAGON_SOUL.get(), new DragonSoulData(alternate, new CompoundTag(), 1));
        for (String action : round >= 60 ? List.of("store", "withdraw", "swap")
                : List.of("encode", "restore", "store", "withdraw", "swap", "wire",
                "swapFull", "withdrawFull", "swapStar")) {
            int loops = 24;
            for (int batch = -3; batch < 9; batch++) {
                long ns = 0, bytes = 0;
                for (int i = 0; i < loops; i++) {
                    // Independent starting state. Setup, source copies and cooldown are outside the measured call.
                    if (action.startsWith("withdraw")) {
                        if (handler.isDragon()) handler.revertToHumanForm(player, true);
                    } else if (!action.equals("wire")) {
                        if (!handler.isDragon()) use(source(full));
                        handler.deserializeNBT(access, full.copy());
                    }
                    var item = switch (action) {
                        case "store" -> new ItemStack(sample.getItem());
                        case "swapFull", "withdrawFull" -> sample.copy();
                        case "swapStar" -> star.copy();
                        default -> stack.copy();
                    };
                    player.getInventory().setItem(0,item);
                    var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
                    if (round >= 50) {
                        var box = player.getBoundingBox().inflate(8);
                        player.level().getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
                        require(player.level().getEntities(player, box).isEmpty(), "contaminated collision query");
                    }
                    long begin = metrics.getThreadAllocatedBytes(thread);
                    long start = System.nanoTime();
                    switch (action) {
                        case "encode" -> sink = handler.serializeNBT(access,true);
                        case "restore" -> handler.deserializeNBT(access,soul(item).dragonData(),true);
                        case "wire" -> {
                            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,item);
                            sink = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
                        }
                        default -> sink = item.finishUsingItem(player.level(),player);
                    }
                    ns += System.nanoTime()-start;
                    bytes += metrics.getThreadAllocatedBytes(thread)-begin;
                    buf.release();
                }
                if (batch >= 0) System.out.println("DUAL_BATCH " + group + " " + round + " " + action
                        + " " + batch + " " + loops + " " + ns + " " + bytes);
            }
        }
    }
}
