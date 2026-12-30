package com.zonlong.beloong.compat.ironsspellbooks;

import com.zonlong.beloong.BeLoongCore;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.event.CurioAttributeModifierEvent;
import top.theillusivec4.curios.api.event.CurioCanEquipEvent;
import top.theillusivec4.curios.api.event.CurioChangeEvent;

/** Iron 的皇冠可作头饰。头盔优先，功能头饰只取第一顶。 */
public final class GoldCrownHandler {
    private static final String HEAD = "head";
    private final Set<ServerPlayer> changed = new HashSet<>();

    private static boolean isCrown(ItemStack stack) {
        return stack.is(ItemRegistry.DEV_CROWN.get());
    }

    private static List<SlotResult> crowns(LivingEntity wearer) {
        return CuriosApi.getCuriosInventory(wearer)
                .map(inventory -> inventory.findCurios(HEAD).stream()
                        .filter(slot -> isCrown(slot.stack())).toList())
                .orElseGet(List::of);
    }

    @SubscribeEvent
    public void canEquip(CurioCanEquipEvent event) {
        SlotContext slot = event.getSlotContext();
        if (slot.cosmetic() || !isCrown(event.getStack())) return;
        if (!functionalHead(slot) || isCrown(event.getEntity().getItemBySlot(EquipmentSlot.HEAD))
                || crowns(event.getEntity()).stream().anyMatch(other -> other.slotContext().index() != slot.index())) {
            event.setEquipResult(TriState.FALSE);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void attributes(CurioAttributeModifierEvent event) {
        SlotContext slot = event.getSlotContext();
        if (!isCrown(event.getItemStack())) return;
        // 铁魔法也会为同名 head 槽计算升级宝珠。统一从物品的头盔属性读取，避免重复。
        event.clearModifiers();
        if (functionalHead(slot)) {
            forEachModifier(event.getItemStack(), slot.index(), event::addModifier);
        }
    }

    static boolean functionalHead(SlotContext slot) {
        return HEAD.equals(slot.identifier()) && !slot.cosmetic();
    }

    private static void forEachModifier(ItemStack stack, int index,
            BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
        stack.getAttributeModifiers().forEach(EquipmentSlot.HEAD,
                (attribute, modifier) -> consumer.accept(attribute, asHeadwear(index, modifier)));
    }

    static AttributeModifier asHeadwear(int index, AttributeModifier source) {
        ResourceLocation id = source.id();
        return new AttributeModifier(ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID,
                "gold_crown/" + index + "/" + id.getNamespace() + "/" + id.getPath()),
                source.amount(), source.operation());
    }

    @SubscribeEvent
    public void helmetChanged(LivingEquipmentChangeEvent event) {
        if (event.getSlot() == EquipmentSlot.HEAD && event.getEntity() instanceof ServerPlayer player
                && (isCrown(event.getFrom()) || isCrown(event.getTo()))) {
            changed.add(player);
        }
    }

    @SubscribeEvent
    public void curioChanged(CurioChangeEvent event) {
        if (HEAD.equals(event.getIdentifier()) && event.getEntity() instanceof ServerPlayer player
                && (isCrown(event.getFrom()) || isCrown(event.getTo()))) {
            changed.add(player);
        }
    }

    // CurioChangeEvent 先于 Curios 的属性增删。等同刻换装全部结束再处理头盔优先和强制装入的重复皇冠。
    @SubscribeEvent
    public void afterEquipmentChanges(ServerTickEvent.Post event) {
        if (changed.isEmpty()) return;
        for (ServerPlayer player : changed) {
            if (player.isRemoved()) continue;
            List<SlotResult> equipped = crowns(player);
            int active = activeSlot(isCrown(player.getItemBySlot(EquipmentSlot.HEAD)), equipped);
            for (SlotResult slot : equipped) {
                int index = slot.slotContext().index();
                forEachModifier(slot.stack(), index, (key, modifier) -> {
                    AttributeInstance attribute = player.getAttribute(key);
                    if (attribute == null) return;
                    if (index == active) attribute.addOrUpdateTransientModifier(modifier);
                    else attribute.removeModifier(modifier.id());
                });
            }
        }
        changed.clear();
    }

    static int activeSlot(boolean helmet, List<SlotResult> equipped) {
        return helmet || equipped.isEmpty() ? -1 : equipped.getFirst().slotContext().index();
    }
}
