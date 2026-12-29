package lab;

import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DSDataComponents;
import by.dragonsurvivalteam.dragonsurvival.registry.data_components.DragonSoulData;
import com.google.gson.Gson;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.*;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.GameType;
import software.bernie.geckolib.GeckoLibConstants;

import static net.minecraft.world.item.ItemStack.EMPTY;

/** Loaded from outside the release JAR, once per round on the server thread. */
public final class Probe implements ContainerListener {
    private static final Gson JSON = new Gson();
    private final List<String> trace = new ArrayList<>();
    private final ServerPlayer player;
    private final ItemStack sample;
    private final String group;
    private final boolean fixed;
    private final int round, ticks;
    private int initialState;
    private int wireBytes;
    private AbstractContainerMenu menu;

    private Probe(MinecraftServer server, String[] args) throws Exception {
        group = args[1];
        fixed = group.equals("B") || group.equals("dual") || group.equals("dedicated");
        round = Integer.parseInt(args[2]);
        ticks = Integer.parseInt(args[3]);
        check(server.isSameThread(), "not server thread");
        player = new ServerPlayer(server, server.overworld(), new GameProfile(UUID.randomUUID(), "SoulLab"),
                ClientInformation.createDefault());
        new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
                CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet, PacketSendListener listener) {
                if (packet instanceof ClientboundContainerSetSlotPacket s) {
                    trace.add("slot " + s.getContainerId() + "/" + s.getSlot() + "/" + delta(s.getStateId()) + "/" + value(s.getItem()));
                } else if (packet instanceof ClientboundContainerSetContentPacket c) {
                    trace.add("full " + c.getContainerId() + "/" + delta(c.getStateId()) + "/" + value(c.getCarriedItem())
                            + "/" + c.getItems().stream().map(Probe.this::value).toList());
                }
            }
        };
        var input = args.length > 4 && args[4].equals("slim") ? "../slim.nbt" : "../soul.nbt";
        sample = ItemStack.parse(server.registryAccess(), Objects.requireNonNull(NbtIo.read(Path.of(input)))).orElseThrow();
        var decoded = wire(ItemStack.OPTIONAL_STREAM_CODEC, sample);
        check(soul(sample) != null && soul(sample) == soul(sample.copy()) && soul(decoded) != soul(sample)
                && strict(sample, decoded), "sample was not independently decoded");
        menu = player.inventoryMenu;
        player.initInventoryMenu();
        menu.addSlotListener(this);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private void row(String name, Object... entries) {
        var fields = new LinkedHashMap<String, Object>();
        fields.put("group", group);
        fields.put("round", round);
        fields.put("case", name);
        for (int i = 0; i < entries.length; i += 2) fields.put((String)entries[i], entries[i + 1]);
        System.out.println("SOUL_JSON " + JSON.toJson(fields));
    }

    private static boolean strict(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && a.getCount() == b.getCount() && a.getComponents().equals(b.getComponents());
    }

    private String value(ItemStack stack) {
        if (stack.isEmpty()) return "empty";
        return stack.getCount() + "x" + stack.getItem() + "#" + stack.save(player.registryAccess()).hashCode();
    }

    @Override public void slotChanged(AbstractContainerMenu m, int i, ItemStack item) {
        trace.add("listener " + m.containerId + "/" + i + "/" + value(item));
    }
    @Override public void dataChanged(AbstractContainerMenu m, int i, int data) {}

    private static DragonSoulData soul(ItemStack item) {
        return item.get(DSDataComponents.DRAGON_SOUL.get());
    }

    private <T> T wire(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        try {
            codec.encode(buf, value);
            wireBytes = buf.readableBytes();
            return codec.decode(buf);
        } finally {
            buf.release();
        }
    }

    private ItemStack independent() { return wire(ItemStack.OPTIONAL_STREAM_CODEC, sample); }

    private void click(int slot, int button, ClickType type, ItemStack cursor, int offset, Object... changes) {
        var slots = new Int2ObjectOpenHashMap<ItemStack>();
        for (int i = 0; i < changes.length; i += 2) slots.put((int) changes[i], (ItemStack) changes[i + 1]);
        var packet = new ServerboundContainerClickPacket(menu.containerId, menu.getStateId() + offset,
                slot, button, type, cursor, slots);
        player.connection.handleContainerClick(wire(ServerboundContainerClickPacket.STREAM_CODEC, packet));
    }

    private void creative() {
        var packet = new ServerboundSetCreativeModeSlotPacket(36, sample.copy());
        player.connection.handleSetCreativeModeSlot(wire(ServerboundSetCreativeModeSlotPacket.STREAM_CODEC, packet));
    }

    private void open() {
        var id = player.openMenu(new SimpleMenuProvider((i, inv, p) -> ChestMenu.threeRows(i, inv), Component.literal("Lab")));
        menu = player.containerMenu;
        check(id.isPresent() && menu instanceof ChestMenu, "chest did not open");
        menu.addSlotListener(this);
    }

    private void close() {
        player.connection.handleContainerClose(new ServerboundContainerClosePacket(menu.containerId));
        menu = player.containerMenu;
        check(menu == player.inventoryMenu, "chest did not close");
    }

    private ItemStack snapshot(String field, int index) {
        try {
            Field f = AbstractContainerMenu.class.getDeclaredField(field);
            f.setAccessible(true);
            Object value = f.get(menu);
            return (ItemStack) (index < 0 ? value : ((List<?>)value).get(index));
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(ex);
        }
    }

    private void verify(int index, boolean listener, boolean remote) {
        ItemStack stack = index < 0 ? menu.getCarried() : menu.getSlot(index).getItem();
        check(strict(stack, sample), "wrong server item " + index);
        if (index >= 0) verifyOne(stack, snapshot("lastSlots", index), listener);
        verifyOne(stack, snapshot(index < 0 ? "remoteCarried" : "remoteSlots", index), remote);
    }

    private void verifyOne(ItemStack stack, ItemStack other, boolean shared) {
        check(stack != other && strict(stack, other), "wrong snapshot");
        check((soul(stack) == soul(other)) == (fixed || shared), "wrong sharing " + shared);
    }

    // Compare increments within the action. Negative controls intentionally diverge in earlier actions.
    private int delta(int state) {
        return (state - initialState) & 32767;
    }

    private void reset() {
        initialState = menu.getStateId();
        Hook.reset();
        trace.clear();
    }

    private void stable(String name, int last, int remote, int carried) {
        int[] actionWrites = Hook.writes.clone();
        int[] actionEq = Hook.comparisons.clone();
        reset();
        player.tick();
        int[] first = Hook.comparisons.clone();
        int[] firstWrites = Hook.writes.clone();
        int state = menu.getStateId();
        reset();
        long start = System.nanoTime();
        for (int i = 0; i < ticks; i++) player.tick();
        long elapsed = System.nanoTime() - start;
        row(name, "actionEq", actionEq, "actionWrites", actionWrites, "first", first, "firstWrites", firstWrites,
                "ticks", ticks, "visits", Hook.visits, "equals", Hook.comparisons, "strict", Hook.strict,
                "copies", Hook.copies, "writes", Hook.writes, "trace", trace, "ns", elapsed);
        check(menu == player.containerMenu && state == menu.getStateId() && trace.isEmpty(), name + " sync");
        int[] expected = {0, last, remote, carried};
        for (int i = 1; i <= 3; i++) {
            check(Hook.visits[i] >= ticks, name + " missing path " + i);
            check(Hook.writes[i] == 0, name + " redundant write");
            if (fixed || expected[i] >= 0) {
                check(Hook.comparisons[i] == (fixed ? 0 : ticks * expected[i]), name + " equals " + i);
            }
        }
        check(Hook.comparisons[0] == 0 && Hook.copies == 0 && Hook.strict == 0, name + " extra work");
        reset();
    }

    private void fill(int n) {
        for (int i = 0; i < 9; i++) player.getInventory().setItem(i, i < n ? sample.copy() : EMPTY);
        menu.setCarried(EMPTY);
        menu.broadcastChanges();
        menu.sendAllDataToRemote();
        reset();
        for (int i = 0; i < n; i++) player.getInventory().setItem(i, independent());
    }

    private void counts() throws Exception {
        player.getInventory().setItem(0, sample.copy());
        menu.setCarried(sample.copy());
        menu.broadcastChanges();
        menu.setCarried(EMPTY);
        menu.broadcastChanges();
        for (String event : List.of("listener ", "slot 0/36/", "slot -1/-1/", "full ")) {
            check(trace.stream().anyMatch(e -> e.startsWith(event)), "blind counter " + event);
        }
        row("control", "wireBytes", wireBytes, "trace", trace);
        reset();
        stable("P0", 0, 0, 0);
        verify(36, true, true);
        click(36, 0, ClickType.PICKUP, sample, 0, 36, EMPTY);
        check(!fixed || Hook.writes[3] == 1, "carried repair");
        stable("P7", 0, 0, 1);
        verify(-1, true, false);
        click(36, 0, ClickType.PICKUP, EMPTY, 0, 36, sample);
        check(!fixed || Hook.writes[2] == 1, "remote repair");
        close();
        stable("P1", 0, 1, 0);
        verify(36, true, false);
        open();
        close();
        stable("P2", 0, 0, 0);
        player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        reset();
        creative();
        check(!fixed || Hook.writes[1] == 1 && Hook.writes[2] == 1, "creative repair");
        stable("P3", 1, 1, 0);
        verify(36, false, false);
        menu.broadcastFullState();
        stable("P4", 1, 0, 0);
        verify(36, false, true);
        fill(1);
        menu.sendAllDataToRemote();
        check(soul(snapshot("lastSlots", 36)) != soul(menu.getSlot(36).getItem()), "expected listener divergence");
        menu.broadcastChanges();
        check(!fixed || Hook.writes[1] == 1 && Hook.writes[2] == 0, "listener only");
        stable("P4-alone", 1, 0, 0);
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        open();
        click(54, 0, ClickType.PICKUP, sample, 0, 54, EMPTY);
        click(0, 0, ClickType.PICKUP, EMPTY, 0, 0, sample);
        stable("P5", 0, 1, 0);
        verify(0, true, false);
        var chest = ((ChestMenu)menu).getContainer();
        close();
        stable("P6", 0, 0, 0);
        check(strict(chest.getItem(0), sample) && menu.getSlot(36).getItem().isEmpty(), "closed chest");
        fill(1);
        menu.broadcastChanges();
        click(36, 1, ClickType.SWAP, EMPTY, 0, 36, EMPTY, 37, sample);
        stable("P8-swap", 0, 1, 0);
        verify(37, true, false);
        open();
        click(55, 0, ClickType.QUICK_MOVE, EMPTY, 0, 55, EMPTY, 0, sample);
        stable("P8-shift", 0, 1, 0);
        verify(0, true, false);
        close();
        fill(1);
        var inv = player.getInventory();
        inv.load(inv.save(new ListTag()));
        stable("P8-reload", 1, 1, 0);
        for (int n : new int[]{1, 2, 4}) {
            fill(n);
            stable("P9-" + n, n, n, 0);
            for (int i = 0; i < n; i++) verify(36 + i, false, false);
        }
        fill(0);
        open();
        for (int i = 0; i < 27; i++) menu.getSlot(i).set(new ItemStack(Items.STONE, 64));
        stable("P10-full", 0, 0, 0);
        close();
        var empty = new ItemStack(sample.getItem());
        inv.setItem(0, empty);
        stable("P10-empty", 0, 0, 0);
        var legacy = new CompoundTag();
        legacy.put("dragon", soul(sample).dragonData().copy());
        legacy.put("soul", soul(sample).abilityData().copy());
        empty.set(DataComponents.CUSTOM_DATA, CustomData.of(legacy));
        stable("P10-legacy", 0, 0, 0);
        correctness(legacy);
    }

    private void change(String name, ItemStack changed) {
        fill(1);
        menu.setCarried(independent());
        menu.broadcastChanges();
        menu.setRemoteCarried(independent());
        menu.broadcastChanges();
        reset();
        var saved = sample.save(player.registryAccess()).copy();
        player.getInventory().setItem(0, changed);
        menu.setCarried(changed.copy());
        menu.broadcastChanges();
        check(strict(menu.getSlot(36).getItem(), changed) && strict(menu.getCarried(), changed), name);
        check(strict(snapshot("lastSlots", 36), changed) && strict(snapshot("remoteSlots", 36), changed), name);
        boolean animation = name.equals("C2-id");
        check(trace.size() == (animation ? 2 : 3), name + " " + trace);
        if (animation) check(!strict(snapshot("remoteCarried", -1), changed), "cursor incorrectly merged");
        else check(strict(snapshot("remoteCarried", -1), changed), name + " cursor");
        check(saved.equals(sample.save(player.registryAccess())), name + " source mutated");
        row(name, "trace", trace);
        reset();
        menu.broadcastChanges();
        check(trace.isEmpty() && Arrays.stream(Hook.writes).sum() == 0, name + " repeat");
    }

    private static void edit(DragonSoulData data, boolean skin) {
        if (skin) {
            var presets = data.dragonData().getCompound("skin_data");
            for (String species : new TreeSet<>(presets.getAllKeys())) {
                var preset = presets.getCompound(species);
                for (String stage : new TreeSet<>(preset.getAllKeys())) {
                    var eyes = preset.getCompound(stage).getCompound("EYES");
                    if (eyes.contains("hue")) {
                        eyes.putFloat("hue", eyes.getFloat("hue") + .05f);
                        return;
                    }
                }
            }
        } else {
            var skills = data.abilityData().getCompound("abilities");
            for (String name : new TreeSet<>(skills.getAllKeys())) {
                var skill = skills.getCompound(name);
                if (skill.contains("level")) {
                    skill.putInt("level", skill.getInt("level") + 1);
                    return;
                }
            }
        }
        throw new AssertionError("missing sample data");
    }

    private void correctness(CompoundTag legacy) throws Exception {
        var skin = independent();
        edit(soul(skin), true);
        change("C1-skin", skin);
        var skill = independent();
        edit(soul(skill), false);
        change("C1-skill", skill);
        var scaled = independent();
        var data = soul(scaled);
        scaled.set(DSDataComponents.DRAGON_SOUL.get(), new DragonSoulData(data.dragonData(), data.abilityData(), data.scale() + .1));
        change("C1-scale", scaled);
        var name = independent();
        name.set(DataComponents.CUSTOM_NAME, Component.literal("Lab"));
        change("C1-name", name);
        var model = independent();
        model.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(99));
        change("C1-model", model);
        var extra = independent();
        extra.set(DataComponents.CUSTOM_DATA, CustomData.of(legacy.copy()));
        change("C1-extra", extra);
        var removed = independent();
        removed.remove(DSDataComponents.DRAGON_SOUL.get());
        change("C1-remove", removed);
        change("C1-empty", EMPTY);
        change("C1-other", new ItemStack(Items.STONE));
        change("C1-count", sample.copyWithCount(2));
        var animation = independent();
        animation.set(GeckoLibConstants.STACK_ANIMATABLE_ID_COMPONENT.get(), 234L);
        change("C2-id", animation);
        skill.set(GeckoLibConstants.STACK_ANIMATABLE_ID_COMPONENT.get(), 234L);
        reset();
        player.getInventory().setItem(0, skill);
        menu.broadcastChanges();
        check(trace.size() == 2 && strict(snapshot("remoteSlots", 36), skill), "same animation, different skill");
        row("C2-skill", "trace", trace);
        aliasAndSuppression();
        unstable();
        for (boolean shared : new boolean[]{true, false}) {
            for (boolean isSkin : new boolean[]{true, false}) mutation(shared, isSkin);
        }
        nativeUse(legacy);
    }

    private void aliasAndSuppression() {
        fill(0);
        ItemStack[] held = {null};
        ContainerListener listener = new ContainerListener() {
            public void dataChanged(AbstractContainerMenu m, int i, int v) {}
            public void slotChanged(AbstractContainerMenu m, int i, ItemStack stack) {
                if (i == 36) held[0] = stack;
            }
        };
        menu.addSlotListener(listener);
        var prior = independent();
        player.getInventory().setItem(0, prior);
        menu.broadcastChanges();
        check(held[0] == snapshot("lastSlots", 36) && held[0] == snapshot("remoteSlots", 36), "alias setup");
        var live = independent();
        player.getInventory().setItem(0, live);
        menu.setRemoteSlotNoCopy(36, live.copy());
        var remote = snapshot("remoteSlots", 36);
        reset();
        menu.broadcastChanges();
        check(snapshot("remoteSlots", 36) == remote && soul(held[0]) == soul(prior)
                && (held[0] != snapshot("lastSlots", 36)) == fixed && trace.isEmpty(), "listener alias");
        menu.removeSlotListener(listener);
        row("C3", "trace", trace);
        fill(1);
        menu.setCarried(independent());
        menu.setRemoteCarried(independent());
        menu.suppressRemoteUpdates();
        menu.broadcastChanges();
        check(Arrays.stream(Hook.writes).sum() == 0 && trace.isEmpty(), "suppressed repair");
        menu.resumeRemoteUpdates();
        menu.broadcastChanges();
        verify(36, false, false);
        verify(-1, true, false);
        menu.setCarried(EMPTY);
        menu.broadcastChanges();
        reset();
        // Wrong predicted item with a valid state id, followed by a stale state id.
        click(36, 0, ClickType.PICKUP, EMPTY, 0, 36, new ItemStack(Items.DIRT));
        check(menu.getSlot(36).getItem().isEmpty() && strict(menu.getCarried(), sample)
                && trace.stream().anyMatch(s -> s.startsWith("slot -1/")), "bad prediction");
        click(36, 0, ClickType.PICKUP, EMPTY, 1, 36, sample);
        check(trace.stream().anyMatch(s -> s.startsWith("full ")) && strict(menu.getSlot(36).getItem(), sample), "state id");
        row("C4", "trace", trace);
    }

    private void unstable() throws Exception {
        fill(1);
        Slot original = menu.getSlot(36);
        // Ensure that even the value returned by the virtual slot is detached from both snapshots.
        var detached = independent();
        menu.slots.set(36, new Slot(player.getInventory(), 0, 0, 0) {
            @Override public ItemStack getItem() { return detached.copy(); }
        });
        reset();
        menu.broadcastChanges();
        check(Hook.copies == 0 && Hook.strict == 0 && trace.isEmpty(), "dynamic slot copied");
        menu.slots.set(36, original);
        fill(0);
        var replacement = new ItemStack(Items.DIRT);
        ContainerListener nested = new ContainerListener() {
            boolean active;
            public void dataChanged(AbstractContainerMenu m, int i, int v) {}
            public void slotChanged(AbstractContainerMenu m, int i, ItemStack stack) {
                if (i != 36 || active) return;
                active = true;
                player.getInventory().setItem(0, replacement);
                m.broadcastChanges();
                m.suppressRemoteUpdates();
            }
        };
        menu.addSlotListener(nested);
        player.getInventory().setItem(0, independent());
        menu.broadcastChanges();
        menu.removeSlotListener(nested);
        menu.resumeRemoteUpdates();
        menu.broadcastChanges();
        check(snapshot("lastSlots", 36).is(Items.DIRT) && snapshot("remoteSlots", 36).is(Items.DIRT), "stale write");
        row("C5", "trace", trace);
        if (fixed) {
            var guard = AbstractContainerMenu.class.getDeclaredMethod("beloong$canShareSoul", ItemStack.class);
            guard.setAccessible(true);
            check((boolean)guard.invoke(menu, sample), "main thread guard");
            // Exercise the real null-server branch after NeoForge clears its reference.
            // Never change the global server field during the test.
            Hook.afterStop = () -> {
                check(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() == null,
                        "expected cleared server");
                try {
                    check(!(boolean)guard.invoke(menu, sample), "null server guard");
                    System.out.println("SOUL_NO_SERVER_PASS");
                } catch (ReflectiveOperationException ex) {
                    throw new AssertionError(ex);
                }
            };
            var task = new java.util.concurrent.FutureTask<>(() -> (boolean)guard.invoke(menu, sample));
            new Thread(task, "SoulTest").start();
            check(!task.get(), "off-thread guard");
            var repair = AbstractContainerMenu.class.getDeclaredMethod("beloong$shareSlotSoul",
                    net.minecraft.core.NonNullList.class, int.class, ItemStack.class);
            repair.setAccessible(true);
            var list = net.minecraft.core.NonNullList.of(EMPTY, independent());
            reset();
            repair.invoke(menu, list, -1, sample);
            repair.invoke(menu, list, 1, sample);
            check(Hook.copies == 0 && Hook.strict == 0, "index guard");
        }
    }

    private void mutation(boolean shared, boolean skin) {
        fill(0);
        var live = independent();
        player.getInventory().setItem(0, live);
        menu.setCarried(live.copy());
        menu.broadcastChanges();
        if (!shared) {
            live = independent();
            player.getInventory().setItem(0, live);
            menu.setCarried(live.copy());
            menu.broadcastChanges();
        }
        var before = live.save(player.registryAccess()).copy();
        reset();
        edit(soul(live), skin);
        check(!before.equals(live.save(player.registryAccess())), "mutation ineffective");
        menu.broadcastChanges();
        row("N2-" + (skin ? "skin" : "skill") + (shared ? "-shared" : "-distinct"), "notifications", trace);
        check(trace.size() == (shared || fixed ? 0 : 3), "unexpected alias behavior");
        reset();
        var fresh = independent();
        live.set(DSDataComponents.DRAGON_SOUL.get(), soul(fresh));
        menu.setCarried(fresh.copy());
        menu.broadcastChanges();
        check(trace.size() == 3, "component replacement missed");
        row("N3-" + (skin ? "skin" : "skill") + (shared ? "-shared" : "-distinct"), "trace", trace);
    }

    private void nativeUse(CompoundTag legacy) {
        fill(1);
        menu.broadcastChanges();
        var stack = menu.getSlot(36).getItem();
        var block = (BlockItem) stack.getItem();
        var statue = new by.dragonsurvivalteam.dragonsurvival.server.tileentity.DragonSoulBlockEntity(
                net.minecraft.core.BlockPos.ZERO, block.getBlock().defaultBlockState());
        statue.applyComponentsFromItemStack(stack);
        var back = new ItemStack(block);
        statue.saveToItem(back, player.registryAccess());
        check(soul(stack).equals(soul(back)), "statue component round trip");
        reset();
        stack.finishUsingItem(player.level(), player);
        menu.broadcastChanges();
        check(soul(stack) == null, "withdraw failed");
        player.getInventory().setItem(0, independent());
        stack = menu.getSlot(36).getItem();
        menu.broadcastChanges();
        var old = soul(stack);
        var before = stack.save(player.registryAccess()).copy();
        stack.finishUsingItem(player.level(), player);
        menu.broadcastChanges();
        check(soul(stack) != null && old != soul(stack) && old.equals(soul(sample))
                && before.equals(sample.save(player.registryAccess())), "exchange failed");
        var empty = new ItemStack(block);
        player.getInventory().setItem(0, empty);
        menu.broadcastChanges();
        empty.finishUsingItem(player.level(), player);
        menu.broadcastChanges();
        check(soul(empty) != null, "store failed");
        var oldItem = new ItemStack(block);
        oldItem.set(DataComponents.CUSTOM_DATA, CustomData.of(legacy.copy()));
        player.getInventory().setItem(0, oldItem);
        menu.broadcastChanges();
        oldItem.finishUsingItem(player.level(), player);
        menu.broadcastChanges();
        check(soul(oldItem) == null && !oldItem.get(DataComponents.CUSTOM_DATA).copyTag().contains("dragon"), "legacy");
        var mixed = independent();
        mixed.set(DataComponents.CUSTOM_DATA, CustomData.of(legacy.copy()));
        player.getInventory().setItem(0, mixed);
        menu.broadcastChanges();
        mixed.finishUsingItem(player.level(), player);
        menu.broadcastChanges();
        check(soul(mixed) != null && !mixed.get(DataComponents.CUSTOM_DATA).copyTag().contains("soul"), "mixed legacy");
        row("N1", "trace", trace);
        var blank = new ItemStack(block);
        blank.set(DSDataComponents.DRAGON_SOUL.get(), DragonSoulData.EMPTY);
        player.getInventory().setItem(0, blank);
        menu.broadcastChanges();
        player.getInventory().setItem(0, wire(ItemStack.OPTIONAL_STREAM_CODEC, blank));
        reset();
        menu.broadcastChanges();
        check(Hook.copies == 0 && Hook.strict == 0 && trace.isEmpty(), "empty soul");
        row("N1-blank", "trace", trace);
    }

    private void timed(String name, int loops) {
        menu.broadcastChanges();
        for (int i = 0; i < loops; i++) menu.broadcastChanges();
        long[] times = new long[9];
        for (int batch = 0; batch < times.length; batch++) {
            long start = System.nanoTime();
            for (int i = 0; i < loops; i++) menu.broadcastChanges();
            times[batch] = (System.nanoTime() - start) / loops;
        }
        row(name, "loops", loops, "ns", times);
    }

    private void bench() {
        fill(1);
        menu.broadcastFullState();
        open();
        close();
        timed("warmup", 3000);
        timed("shared", 18000);
        click(36, 0, ClickType.PICKUP, sample, 0, 36, EMPTY);
        timed("cursor", fixed ? 12000 : 160);
        click(36, 0, ClickType.PICKUP, EMPTY, 0, 36, sample);
        close();
        timed("remote", fixed ? 12000 : 160);
        for (int n : new int[]{1, 2, 4}) {
            fill(n);
            timed("both-" + n, fixed ? 12000 : 100 / n);
        }
        long[] first = new long[41];
        for (int i = 0; i < first.length; i++) {
            fill(1);
            long start = System.nanoTime();
            menu.broadcastChanges();
            first[i] = System.nanoTime() - start;
        }
        row("first", "ns", first);
        Slot original = menu.getSlot(36);
        var detached = independent();
        menu.slots.set(36, new Slot(player.getInventory(), 0, 0, 0) {
            @Override public ItemStack getItem() { return detached.copy(); }
        });
        timed("dynamic", 80);
        menu.slots.set(36, original);
        fill(0);
        open();
        for (int i = 0; i < 27; i++) menu.getSlot(i).set(new ItemStack(Items.STONE, 64));
        timed("full", 12000);
        close();
        fill(0);
        timed("empty", 12000);
    }

    public static void run(Object server, String request) throws Exception {
        String[] args = request.split(" ");
        Probe probe = new Probe((MinecraftServer) server, args);
        switch (args[0]) {
            case "count" -> probe.counts();
            case "contract" -> new DualProbe(probe.player, probe.sample).contract(args[1]);
            case "registry" -> new DualProbe(probe.player, probe.sample).registry(args[1]);
            case "usebench" -> new DualProbe(probe.player, probe.sample).measure(args[1], probe.round);
            case "bench" -> probe.bench();
            case "profile", "window" -> {
                probe.fill(4);
                var mc = (MinecraftServer) server;
                Hook.workload = new Runnable() {
                    int elapsed;
                    public void run() {
                        probe.player.tick();
                        elapsed++;
                        if (args[0].equals("window")) {
                            if (elapsed > 100 && elapsed <= 3700 && elapsed % 100 == 0) {
                                probe.row("window", "end", elapsed, "ns", mc.getTickTimesNanos().clone());
                            }
                        } else if (elapsed == 320) probe.row("world-ticks", "ns", mc.getTickTimesNanos().clone());
                    }
                };
            }
            default -> throw new IllegalArgumentException(request);
        }
        probe.row("complete");
    }
}
