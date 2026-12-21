package com.zonlong.beloong.compat.darkdoppelganger;

import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;

/** Only called at known Dark Doppelganger text sites. Never flatten a player's display component. */
public final class DoppelgangerTranslations {
    private DoppelgangerTranslations() {}

    private record Line(String key, String english) {
        MutableComponent render(Object... args) {
            return Component.translatableWithFallback("beloong.darkdoppelganger." + key, english, args);
        }

        // Match the whole upstream single-argument template, not a substring of a player name.
        String argument(String text) {
            int split = english.indexOf("%s");
            String before = english.substring(0, split);
            String after = english.substring(split + 2);
            int end = text.length() - after.length();
            return end > split && text.startsWith(before) && text.endsWith(after)
                    ? text.substring(split, end) : null;
        }
    }

    private static final Line BAR_BASE = new Line("bar.base", "Dark Doppelganger");
    private static final Line BAR_BROKEN = new Line("bar.broken", "Dark Doppelganger - Reflection Broken");
    private static final Line BAR_SHADOWFALL = new Line("bar.shadowfall", "Dark Doppelganger - Shadowfall");
    private static final Line PHASE_BROKEN = new Line("phase.broken", "REFLECTION BROKEN");
    private static final Line PHASE_BROKEN_SUB = new Line("phase.broken_sub", "The mirror shatters... and multiplies");
    private static final Line PHASE_SHADOWFALL = new Line("phase.shadowfall", "SHADOWFALL");
    private static final Line PHASE_SHADOWFALL_SUB = new Line("phase.shadowfall_sub", "Final Form - prepare yourself");
    private static final Line ENTITY_MINION = new Line("entity.minion", "Doppelganger Minion");
    private static final Line ENTITY_DARK_MINION = new Line("entity.dark_minion", "Dark Doppelganger Minion");
    private static final Line ENTITY_REFLECTION = new Line("entity.reflection", "Reflection");
    private static final Line ENTITY_ECHO = new Line("entity.echo", "Shadow Echo");
    private static final Line COMBAT_SLAIN = new Line("combat.slain", "The Dark Doppelganger has been slain!");
    private static final Line COMBAT_VOID = new Line("combat.void", "The Dark Doppelganger claws its way back from the void.");
    private static final Line COMBAT_PURSUIT = new Line("combat.pursuit", "Your reflection refuses to be left behind.");
    private static final Line COMBAT_EXPOSED = new Line("combat.exposed", "The Doppelganger is spent - strike now!");
    private static final Line COMBAT_THEFT = new Line("combat.theft", "Your reflection steals one of your blessings.");
    private static final Line COMBAT_SHADOWSTEP = new Line("combat.shadowstep", "Your reflection is slipping behind you...");
    private static final Line COMBAT_ECHO = new Line("combat.echo", "Your shadow remembers where you ran...");
    private static final Line SCROLL_COUNTDOWN = new Line("scroll.countdown", "Dark Doppelganger will spawn in 5 seconds!");
    private static final Line SCROLL_USE = new Line("scroll.use", "Right-click to summon the Dark Doppelganger after a 5-second countdown!");
    private static final Line SCROLL_PREPARE = new Line("scroll.prepare", "Prepare warrior.");
    private static final Line COMMAND_NONE = new Line("command.none", "No players nearby to copy.");
    private static final Line COMMAND_INVALID = new Line("command.invalid", "Target player is no longer valid.");
    private static final Line COMMAND_SPACE = new Line("command.space", "No safe place was found for the Dark Doppelganger.");
    private static final Line COMMAND_COPY = new Line("command.copy", "Dark Doppelganger will spawn in 5 seconds, copying %s!");
    private static final Line ENTITY_OWNED = new Line("entity.owned", "%s's Minion");
    private static final Line COMBAT_KILLER = new Line("combat.killer", "%s has shattered their reflection. The Dark Doppelganger is slain!");
    private static final Line COMBAT_WEAPON = new Line("combat.weapon", "The Doppelganger has learned your %s. It resists them for a while.");
    private static final Line COMBAT_ADAPT = new Line("combat.adapt", "The Doppelganger has learned your %s. Change tactics.");
    private static final Line DAMAGE_ARROWS = new Line("damage.arrows", "arrows");
    private static final Line DAMAGE_MELEE = new Line("damage.melee", "melee strikes");

    // The server's BossEvent must keep its English identity, including after loading a save.
    private static final Map<String, Line> BARS = index(BAR_BASE, BAR_BROKEN, BAR_SHADOWFALL);
    private static final Map<String, Line> FIXED = index(
            PHASE_BROKEN,
            PHASE_BROKEN_SUB,
            PHASE_SHADOWFALL,
            PHASE_SHADOWFALL_SUB,
            ENTITY_MINION,
            ENTITY_DARK_MINION,
            ENTITY_REFLECTION,
            ENTITY_ECHO,
            COMBAT_SLAIN,
            COMBAT_VOID,
            COMBAT_PURSUIT,
            COMBAT_EXPOSED,
            COMBAT_THEFT,
            COMBAT_SHADOWSTEP,
            COMBAT_ECHO,
            SCROLL_COUNTDOWN,
            COMMAND_NONE,
            COMMAND_INVALID,
            COMMAND_SPACE);

    private static Map<String, Line> index(Line... lines) {
        var result = new java.util.HashMap<String, Line>();
        for (Line line : lines) result.put(line.english(), line);
        return Map.copyOf(result);
    }

    private static String literal(Component original) {
        return original.getSiblings().isEmpty() && original.getContents() instanceof PlainTextContents text
                ? text.text() : "";
    }

    public static Component bar(Component original) {
        Line line = BARS.get(literal(original));
        return line == null ? original : line.render().setStyle(original.getStyle());
    }

    public static Component defaultName(Component original) {
        return BAR_BASE.english().equals(literal(original))
                ? Component.translatableWithFallback("entity.darkdoppelganger.dark_doppelganger", BAR_BASE.english())
                : original;
    }

    public static MutableComponent fixed(MutableComponent original) {
        Line line = FIXED.get(literal(original));
        return line == null ? original : line.render().setStyle(original.getStyle());
    }

    public static MutableComponent scroll(MutableComponent original) {
        String text = literal(original);
        if (text.equals("§d" + SCROLL_USE.english())) return SCROLL_USE.render().withStyle(ChatFormatting.LIGHT_PURPLE);
        if (text.equals("§7" + SCROLL_PREPARE.english())) return SCROLL_PREPARE.render().withStyle(ChatFormatting.GRAY);
        return fixed(original);
    }

    public static MutableComponent command(MutableComponent original) {
        String name = COMMAND_COPY.argument(literal(original));
        return name == null ? fixed(original) : COMMAND_COPY.render(name);
    }

    public static MutableComponent owned(MutableComponent original) {
        String name = ENTITY_OWNED.argument(literal(original));
        return name == null ? original : ENTITY_OWNED.render(name);
    }

    public static MutableComponent adaptation(MutableComponent original) {
        String text = literal(original);
        for (Line line : new Line[]{COMBAT_WEAPON, COMBAT_ADAPT}) {
            String damage = line.argument(text);
            if (damage == null) continue;
            if (damage.equals(DAMAGE_ARROWS.english())) return line.render(DAMAGE_ARROWS.render());
            if (damage.equals(DAMAGE_MELEE.english())) return line.render(DAMAGE_MELEE.render());
            return line.render(damage);
        }
        return original;
    }

    public static Component death(Component message) {
        if (COMBAT_SLAIN.english().equals(literal(message))) return COMBAT_SLAIN.render().setStyle(message.getStyle());
        var parts = message.getSiblings();
        if (parts.size() == 2 && message.getContents() instanceof PlainTextContents root && root.text().isEmpty()
                && literal(parts.get(1)).equals(COMBAT_KILLER.english().substring(2))) {
            return COMBAT_KILLER.render(parts.getFirst()).setStyle(message.getStyle());
        }
        return message;
    }
}
