package com.zonlong.beloong.npcstory;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static com.zonlong.beloong.npcstory.NpcScripts.*;

/** 管理命令不会代玩家发放奖励或重播剧情。 */
public final class StoryCommands {
    private StoryCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var story = Commands.argument("story",ResourceLocationArgument.id())
                .suggests((ctx,b) -> SharedSuggestionProvider.suggest(lines.keySet(),b))
                .executes(ctx -> inspect(ctx.getSource(),EntityArgument.getPlayer(ctx,"player"),
                        ResourceLocationArgument.getId(ctx,"story").toString()))
                .then(Commands.literal("retry").executes(ctx -> retry(ctx.getSource(),
                        EntityArgument.getPlayer(ctx,"player"),ResourceLocationArgument.getId(ctx,"story").toString())))
                .then(Commands.literal("set").then(Commands.argument("stage",StringArgumentType.word())
                        .suggests((ctx,b) -> {
                            var line = lines.get(ResourceLocationArgument.getId(ctx,"story").toString());
                            if (line != null) for (Stage s : line.stages) b.suggest(s.id);
                            return b.buildFuture();
                        })
                        .executes(ctx -> set(ctx.getSource(),EntityArgument.getPlayer(ctx,"player"),
                                ResourceLocationArgument.getId(ctx,"story").toString(),
                                StringArgumentType.getString(ctx,"stage")))));
        dispatcher.register(Commands.literal("beloong").requires(s -> s.hasPermission(2))
                .then(Commands.literal("story")
                        .then(Commands.argument("player", EntityArgument.player()).then(story))));
    }

    private static int inspect(CommandSourceStack source, ServerPlayer p, String name) {
        var line = lines.get(name);
        if (line == null) return error(source,"Unknown story: " + name);
        var state = StoryProgress.book(p,name);
        String stage = state.isEmpty() ? "not_started" : state.getString("stage");
        var npc = StoryProgress.actor(p,line.actor);
        String message = p.getScoreboardName() + " | " + name + " | " + stage
                + (state.getBoolean("blocked") ? " [blocked]" : "")
                + (state.getBoolean("ready") ? "" : " [inactive]")
                + (npc == null ? "" : " | " + npc.blockPosition().toShortString()
                + (npc.routeName() == null ? "" : " | " + npc.routeName() + " #" + npc.routeIndex()
                + (npc.routeFinished() ? " arrived" : "")))
                + (state.isEmpty() && line.prologue ? " | legacy: " + StoryProgress.preview(p,line) : "");
        source.sendSuccess(() -> Component.literal(message),false);
        return 1;
    }

    private static int retry(CommandSourceStack source, ServerPlayer p, String name) {
        var line = lines.get(name);
        var s = line == null ? null : line.at(StoryProgress.current(p,name));
        if (s == null || s.route == null || !StoryProgress.active(p,name,s.id))
            return error(source,"No active route");
        var npc = StoryProgress.actor(p,line.actor);
        if (npc == null) return error(source,"Guide is not loaded");
        if (id(s.route).equals(npc.routeName()) && !npc.routeFinished()) npc.retryWaypoint();
        else npc.setRoute(id(s.route));
        var state = StoryProgress.book(p,name);
        state.putUUID("guide",npc.getUUID());
        state.remove("arrived");
        state.remove("waypoint");
        return inspect(source,p,name);
    }

    private static int set(CommandSourceStack source, ServerPlayer p, String name, String stage) {
        var line = lines.get(name);
        if (line == null || line.at(stage) == null) return error(source,"Unknown stage: " + stage);
        if (line.prologue && (!StoryProgress.earned(p,line.start) || !StoryProgress.earned(p,"beloong:npc/1_0")
                || StoryProgress.DONE.equals(StoryProgress.current(p,name)) || StoryProgress.actor(p,line.actor) == null))
            return error(source,"Requires an active, unfinished prologue and a loaded guide");
        ScriptTalk.close(p);
        StoryProgress.move(p,name,line,stage,true);
        return inspect(source,p,name);
    }

    private static int error(CommandSourceStack source, String text) {
        source.sendFailure(Component.literal(text));
        return 0;
    }
}
