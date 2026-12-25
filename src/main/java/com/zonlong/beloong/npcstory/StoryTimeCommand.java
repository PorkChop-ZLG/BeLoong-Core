package com.zonlong.beloong.npcstory;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;

import static com.zonlong.beloong.npcstory.StoryTimePayload.*;

final class StoryTimeCommand {
    private StoryTimeCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        var player = Commands.argument("player", EntityArgument.player())
                .executes(c -> show(c,null))
                .then(Commands.literal("reset").executes(c -> show(c,NONE)));
        for (boolean smooth : new boolean[]{false,true}) {
            var time = Commands.argument("time",StringArgumentType.word())
                    .suggests((c,b) -> SharedSuggestionProvider.suggest(new String[]{"real","dawn","sunrise","morning",
                            "noon","afternoon","sunset","dusk","night","midnight"},b));
            var moon = Commands.argument("moon",StringArgumentType.word())
                    .suggests((c,b) -> SharedSuggestionProvider.suggest(new String[]{"real","full","0","1","2","3","4","5","6","7"},b))
                    .executes(c -> set(c,smooth,true));
            if (smooth) time.then(Commands.argument("ticks", IntegerArgumentType.integer(1))
                    .executes(c -> set(c,true,false)).then(moon));
            else time.executes(c -> set(c,false,false)).then(moon);
            player.then(Commands.literal(smooth ? "transition" : "set").then(time));
        }
        return Commands.literal("storytime").then(player);
    }

    private static int set(CommandContext<CommandSourceStack> c, boolean smooth, boolean moon) throws CommandSyntaxException {
        Target preview;
        try {
            preview = new Target(StoryTimeData.parseTime(StringArgumentType.getString(c,"time")),
                    moon ? StoryTimeData.parseMoon(StringArgumentType.getString(c,"moon")) : INHERIT,
                    smooth ? IntegerArgumentType.getInteger(c,"ticks") : 0);
        } catch (IllegalArgumentException ex) {
            c.getSource().sendFailure(Component.translatable("beloong.storytime.invalid"));
            return 0;
        }
        return show(c,preview);
    }

    private static int show(CommandContext<CommandSourceStack> c, Target preview) throws CommandSyntaxException {
        var p = EntityArgument.getPlayer(c,"player");
        var msg = StoryTime.inspect(p,preview);
        boolean debug = !msg.preview().equals(NONE);
        var target = debug ? msg.preview().over(msg.base()) : msg.base();
        var source = (debug ? "preview > " : "") + msg.source().split("#",2)[0];
        String time = target.value() == REAL ? "real" : Integer.toString(target.value());
        String display = target.rate() == 0 ? time : Math.floorMod(target.anchor(),StoryTimeClock.DAY)
                + " → " + time + " (×" + target.rate() + ")";
        c.getSource().sendSuccess(() -> Component.translatable("beloong.storytime.status",
                p.getDisplayName(),msg.dimension().toString(),Math.floorMod(p.level().getDayTime(),24000),
                source,display,target.moon() == REAL ? "real" : target.moon(),
                target.ticks(),msg.session().isEmpty() ? "-" : msg.session()),false);
        return 1;
    }
}
