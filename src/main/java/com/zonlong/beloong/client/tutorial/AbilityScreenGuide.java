package com.zonlong.beloong.client.tutorial;

import by.dragonsurvivalteam.dragonsurvival.client.gui.screens.DragonAbilityScreen;
import by.dragonsurvivalteam.dragonsurvival.client.gui.widgets.buttons.AbilityButton;
import by.dragonsurvivalteam.dragonsurvival.client.gui.widgets.buttons.TabButton;
import by.dragonsurvivalteam.dragonsurvival.client.gui.widgets.buttons.generic.ClickHoverButton;
import by.dragonsurvivalteam.dragonsurvival.registry.attachments.MagicData;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.ability.DragonAbilityInstance;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;

/** Observe native DS controls each frame, leaving scrolling, resizing and all input to DS. */
final class AbilityScreenGuide {
    private AbilityScreenGuide() {}

    private static final class Widgets {
        static final Field TAB = field(TabButton.class, "tabButtonType");
        static final Field SKILL = field(AbilityButton.class, "ability");
        static final Field SLOT = field(AbilityButton.class, "slot");
        static final Field DRAGGING = field(AbilityButton.class, "isDragging");

        private static Field field(Class<?> type, String name) {
            try {
                var field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    static String prompt(Player player, String ability, boolean sword) {
        var skill = MagicData.getData(player).getSelectedAbility();
        boolean selected = skill != null && skill.key().location().toString().equals(ability);
        boolean cooling = selected && sword && skill.cooldown() > 0;
        boolean lowMana = selected && sword && !cooling && !skill.hasEnoughMana(player);
        return action(sword, selected, cooling, lowMana);
    }

    static String action(boolean sword, boolean selected, boolean cooling, boolean lowMana) {
        if (!selected) return sword ? "sword_select" : "breath_select";
        if (!sword) return "breath_cast";
        if (cooling) return "sword_cooldown";
        return lowMana ? "sword_mana" : "sword_cast";
    }

    static GuideFrame locate(Screen screen, String ability, int slot) throws IllegalAccessException {
        boolean panel = screen instanceof DragonAbilityScreen;
        GuideBox column = null, source = null, destination = null, expand = null;
        boolean dragging = false;
        for (var child : screen.children()) {
            if (!(child instanceof AbstractWidget w) || !w.visible || !w.active) continue;
            GuideBox box = GuideBox.at(w.getX(), w.getY(), w.getWidth(), w.getHeight());
            if (box.empty() || !w.isMouseOver(box.cx(), box.cy())) continue;
            if (!panel) {
                if (w instanceof TabButton && Widgets.TAB.get(w) == TabButton.TabButtonType.ABILITY_TAB) {
                    var frame = new GuideFrame("sword_tab").focus(box);
                    frame.arrow = true;
                    return frame;
                }
                continue;
            }
            if (w.getClass() == ClickHoverButton.class) expand = box;
            if (!(w instanceof AbilityButton)) continue;
            int index = Widgets.SLOT.getInt(w);
            if (index == slot) {
                destination = box;
                continue;
            }
            var skill = (DragonAbilityInstance) Widgets.SKILL.get(w);
            if (skill == null || skill.isPassive()) continue;
            // During a column transition DS sets non-interactable widget sizes to zero.
            boolean library = index == MagicData.NO_SLOT;
            if (library) column = column == null ? box : column.union(box);
            if (!skill.key().location().toString().equals(ability)) continue;
            boolean held = Widgets.DRAGGING.getBoolean(w);
            if (held || source == null || (library && !dragging)) {
                source = box;
                dragging = held;
            }
        }
        if (!panel) return new GuideFrame("sword_return");
        if (destination == null && expand != null) return new GuideFrame("sword_expand").focus(expand);
        if (source == null) return new GuideFrame("sword_scroll").focus(column);
        var frame = new GuideFrame("sword_drag").focus(source).focus(destination);
        frame.dragging = dragging;
        return frame;
    }
}
