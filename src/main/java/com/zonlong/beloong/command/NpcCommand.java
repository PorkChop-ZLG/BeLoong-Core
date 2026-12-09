package com.zonlong.beloong.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.zonlong.beloong.cg.CgAnimation;
import com.zonlong.beloong.cg.CgRegistry;
import com.zonlong.beloong.entity.NpcDebugView;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.entity.NpcState;
import com.zonlong.beloong.route.NpcRoute;
import com.zonlong.beloong.route.NpcRouteLoader;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** NPC 命令。两个入口各自解析目标，动作、参数、补全和提示共用同一份定义。 */
public final class NpcCommand {

    private NpcCommand() {}

    private static final SuggestionProvider<CommandSourceStack> STATE_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(NpcState.NAMES, builder);

    private static final SuggestionProvider<CommandSourceStack> ROUTE_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(NpcRouteLoader.INSTANCE.nameStrings(), builder);

    private static final SuggestionProvider<CommandSourceStack> CG_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggest(CgRegistry.names(), builder);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context) {
        dispatcher.register(Commands.literal("beloong")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("npc")
                        .then(actions(Commands.argument("targets", EntityArgument.entities()),
                                NpcCommand::resolveSelectedNpcs, context)))
                .then(Commands.literal("mynpc")
                        .then(actions(MynpcCommand.targetArgument(), MynpcCommand::resolveTargets, context)))
                .then(Commands.literal("npcdebug").executes(ctx -> toggleDebug(ctx.getSource()))));
    }

    private static <T> RequiredArgumentBuilder<CommandSourceStack, T> actions(
            RequiredArgumentBuilder<CommandSourceStack, T> targets, TargetResolver resolver, CommandBuildContext context) {
        targets.then(Commands.literal("state")
                .then(Commands.argument("state", StringArgumentType.word())
                        .suggests(STATE_SUGGESTIONS)
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                setState(npcs, StringArgumentType.getString(ctx, "state"), source)))));
        targets.then(Commands.literal("move")
                .then(Commands.argument("pos", Vec3Argument.vec3())
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                move(npcs, Vec3Argument.getVec3(ctx, "pos"), source)))));
        targets.then(Commands.literal("stop").executes(ctx -> execute(ctx, resolver, NpcCommand::stopMoving)));
        targets.then(Commands.literal("attack")
                .then(Commands.argument("victim", EntityArgument.entity())
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                attack(npcs, EntityArgument.getEntity(ctx, "victim"), source))))
                .then(Commands.literal("stop").executes(ctx -> execute(ctx, resolver, NpcCommand::stopAttacking))));
        targets.then(Commands.literal("play")
                .then(Commands.argument("animation", StringArgumentType.word())
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                play(npcs, StringArgumentType.getString(ctx, "animation"), source))))
                .then(Commands.literal("stop").executes(ctx -> execute(ctx, resolver, NpcCommand::stopEmote))));
        targets.then(Commands.literal("cg")
                .then(Commands.argument("name", StringArgumentType.word())
                        .suggests(CG_SUGGESTIONS)
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                playCg(npcs, StringArgumentType.getString(ctx, "name"), source)))));
        targets.then(Commands.literal("route")
                .executes(ctx -> execute(ctx, resolver, NpcCommand::queryRoute))
                .then(Commands.argument("route", ResourceLocationArgument.id())
                        .suggests(ROUTE_SUGGESTIONS)
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                setRoute(npcs, ResourceLocationArgument.getId(ctx, "route"), source)))));
        targets.then(Commands.literal("reset").executes(ctx -> execute(ctx, resolver, NpcCommand::reset)));
        targets.then(Commands.literal("tp")
                .then(Commands.argument("pos", Vec3Argument.vec3())
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                teleport(npcs, Vec3Argument.getVec3(ctx, "pos"), null, null, source)))
                        .then(Commands.argument("yaw", FloatArgumentType.floatArg(-180, 180))
                                .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                        teleport(npcs, Vec3Argument.getVec3(ctx, "pos"),
                                                FloatArgumentType.getFloat(ctx, "yaw"), null, source)))
                                .then(Commands.argument("pitch", FloatArgumentType.floatArg(-90, 90))
                                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                                teleport(npcs, Vec3Argument.getVec3(ctx, "pos"),
                                                        FloatArgumentType.getFloat(ctx, "yaw"),
                                                        FloatArgumentType.getFloat(ctx, "pitch"), source)))))));
        targets.then(Commands.literal("effect")
                .then(Commands.argument("effect", ResourceArgument.resource(context, Registries.MOB_EFFECT))
                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                effect(npcs, ResourceArgument.getMobEffect(ctx, "effect"), null, 0, true, source)))
                        .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 1000000))
                                .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                        effect(npcs, ResourceArgument.getMobEffect(ctx, "effect"),
                                                IntegerArgumentType.getInteger(ctx, "seconds"), 0, true, source)))
                                .then(Commands.argument("amplifier", IntegerArgumentType.integer(0, 255))
                                        .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                                effect(npcs, ResourceArgument.getMobEffect(ctx, "effect"),
                                                        IntegerArgumentType.getInteger(ctx, "seconds"),
                                                        IntegerArgumentType.getInteger(ctx, "amplifier"), true, source)))
                                        .then(Commands.argument("hideParticles", BoolArgumentType.bool())
                                                .executes(ctx -> execute(ctx, resolver, (npcs, source) ->
                                                        effect(npcs, ResourceArgument.getMobEffect(ctx, "effect"),
                                                                IntegerArgumentType.getInteger(ctx, "seconds"),
                                                                IntegerArgumentType.getInteger(ctx, "amplifier"),
                                                                !BoolArgumentType.getBool(ctx, "hideParticles"), source))))))));
        return targets;
    }

    private static List<NpcEntity> resolveSelectedNpcs(CommandContext<CommandSourceStack> ctx)
            throws CommandSyntaxException {
        List<NpcEntity> npcs = EntityArgument.getEntities(ctx, "targets").stream()
                .filter(NpcEntity.class::isInstance)
                .map(NpcEntity.class::cast)
                .toList();
        if (npcs.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable("beloong.command.npc.no_targets"));
        }
        return npcs;
    }

    private static int execute(CommandContext<CommandSourceStack> ctx, TargetResolver resolver, NpcAction action)
            throws CommandSyntaxException {
        List<NpcEntity> npcs = resolver.resolve(ctx);
        return npcs.isEmpty() ? 0 : action.run(npcs, ctx.getSource());
    }

    @FunctionalInterface
    private interface TargetResolver {
        List<NpcEntity> resolve(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
    }

    @FunctionalInterface
    private interface NpcAction {
        int run(List<NpcEntity> npcs, CommandSourceStack source) throws CommandSyntaxException;
    }

    /**
     * 切换状态。状态名可补全。
     * <p>
     * ⚠️ <b>状态名拼错必须报错，不能静默回落。</b>
     * 读存档时对不上的名字要回落 {@link NpcState#IDLE}（否则坏档），
     * 但<b>指令这边是相反的</b>：玩家把 {@code fly} 敲成 {@code fliing} 时若静默变成"待机"，
     * 他会以为命令成功了。两套入口见 {@link NpcState#byNameStrict} / {@link NpcState#byNameLenient}。
     */
    private static int setState(List<NpcEntity> npcs, String rawState, CommandSourceStack source) {
        Optional<NpcState> parsed = NpcState.byNameStrict(rawState);
        if (parsed.isEmpty()) {
            source.sendFailure(Component.translatable(
                    "beloong.command.npc.state.unknown", rawState, String.join(", ", NpcState.NAMES)));
            return 0;
        }
        NpcState state = parsed.get();
        for (NpcEntity npc : npcs) {
            npc.setState(state);
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.npc.state",
                npcs.size(),
                Component.translatable("beloong.npc.state." + state.getSerializedName())), true);
        return npcs.size();
    }

    /**
     * 移动到目标点。
     * <p>
     * <b>命令层不判断"该怎么走"</b> —— 地面走还是空中飞由该 NPC 的**当前状态**决定
     * （见 {@code NpcEntity#moveTo}）。移动时由实体侧清除当前表情。
     */
    private static int move(List<NpcEntity> npcs, Vec3 pos, CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            npc.moveTo(pos);
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.npc.move", npcs.size(), pos.toString()), true);
        return npcs.size();
    }

    /**
     * 停止移动 —— <b>并且清掉路线</b>（用户裁定 D6：{@code stop} 是"终止"，不是"暂停"）。
     * <p>
     * 不改状态、不停攻击（{@code move} 的反面）。⚠️ 清路线在这里、而**不在**
     * {@code NpcEntity#stopMoving()} 里 —— 因为 {@code attack()} 会调
     * {@code clearMotionCommands()}，而"攻击不该毁掉路线"是刻意的（D7）。
     */
    private static int stopMoving(List<NpcEntity> npcs, CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            npc.stopMoving();
            npc.clearRoute();
        }
        source.sendSuccess(() -> Component.translatable("beloong.command.npc.stop", npcs.size()), true);
        return npcs.size();
    }

    /**
     * 指派路线（手工/验收用）—— 与 {@code /beloong route <名>} 的区别只是"目标由参数给定"。
     * <p>
     * 校验顺序刻意是"<b>先查路线是否存在</b>，再写"：路线名拼错时**拒绝**并列出可用名单，
     * 而不是静默写一个永远不会生效的名字（同 {@link #playCg} 的口径：逐条报错、不静默）。
     */
    private static int setRoute(List<NpcEntity> npcs, ResourceLocation id,
                                CommandSourceStack source) {
        // 参数已经是 ResourceLocation（由指令层解析）⇒ 这里只需查它是否真的存在。
        NpcRoute route = NpcRouteLoader.INSTANCE.get(id);
        if (route == null) {
            source.sendFailure(Component.translatable("beloong.command.route.unknown",
                    id.toString(), String.join(", ", NpcRouteLoader.INSTANCE.nameStrings())));
            return 0;
        }
        for (NpcEntity npc : npcs) {
            npc.setRoute(id);
            RouteCommand.warnDimensionMismatch(npc, id, route);
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.route.set", npcs.size(), id.toString()), true);
        return npcs.size();
    }

    /**
     * 回报每只 NPC 当前的路线（验收与排查都靠它）。
     * <p>
     * 用 {@code sendSuccess} 逐条发（而不是拼成一句）：一只 NPC 一行，读起来与
     * {@code routeIndex} 一一对应；没有路线时用另一条键，明确说"无"而不是留空。
     */
    private static int queryRoute(List<NpcEntity> npcs, CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            ResourceLocation id = npc.routeName();
            if (id == null) {
                source.sendSuccess(() -> Component.translatable(
                        "beloong.command.route.query_none", npc.getDisplayName()), false);
                continue;
            }
            NpcRoute route = npc.route();
            if (route == null) {
                // 有名字但数据没加载（文件被删/改名/RunTime 改短过）⇒ 明说，不要打成"第 3/0 个路点"。
                source.sendSuccess(() -> Component.translatable(
                        "beloong.command.route.query_unloaded", npc.getDisplayName(), id.toString()), false);
                continue;
            }
            if (npc.routeFinished()) {
                // 下标越界即"已完成" ⇒ 别回报 3/2 这种越界值（Minor 6：运行期 /reload 把路线改短时会出现）。
                source.sendSuccess(() -> Component.translatable(
                        "beloong.command.route.query_done", npc.getDisplayName(), id.toString()), false);
                continue;
            }
            source.sendSuccess(() -> Component.translatable(
                    "beloong.command.route.query", npc.getDisplayName(), id.toString(),
                    npc.routeIndex(), route.size()), false);
        }
        return npcs.size();
    }

    /** 下令攻击某个目标。 */
    private static int attack(List<NpcEntity> npcs, Entity victim, CommandSourceStack source) {
        if (!(victim instanceof LivingEntity living)) {
            source.sendFailure(Component.translatable("beloong.command.npc.not_living"));
            return 0;
        }
        for (NpcEntity npc : npcs) {
            npc.attack(living);
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.npc.attack", npcs.size(), living.getDisplayName()), true);
        return npcs.size();
    }

    /**
     * 停止攻击 —— 只清攻击，不改状态、不停移动（{@code attack} 的反面）。
     * <p>
     * 于是"地面攻击后停下就回站桩待机、空中攻击后停下就回悬停"同样是自然结果。
     */
    private static int stopAttacking(List<NpcEntity> npcs, CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            npc.stopAttacking();
        }
        source.sendSuccess(() -> Component.translatable("beloong.command.npc.attack_stop", npcs.size()), true);
        return npcs.size();
    }

    /**
     * 播放一个表情。
     * <p>
     * <b>不校验名字，也不声称该动画存在</b>：动画名是客户端的资产数据，服务端无从知道
     * （见类注释里 {@code play} 那条警告）。客户端会在真正播放前预检。
     * <p>
     * ⚠️ <b>表情不是正交的</b>（2026-09-29 用户裁定）：它只是一层动画覆盖、不取消任何指令，
     * 但<b>会被</b> {@code state} / {@code move} / {@code attack} / {@code reset} 清掉。
     * 能改变它的入口：{@code play} 换名、{@code play stop}、{@code state}、{@code move}、
     * {@code attack}、{@code reset}，以及<b>一次挥砍</b>（服务端那次 `swing` 也会清）。
     */
    private static int play(List<NpcEntity> npcs, String animation, CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            npc.setEmote(animation);
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.npc.play", npcs.size(), animation), true);
        return npcs.size();
    }

    /**
     * 停止表情（{@code play} 的反面）。
     * <p>
     * <b>幂等</b>：本来就没有表情时也报成功 —— 与 {@link #stopAttacking} / {@link #stopMoving}
     * 的口径一致，三条 {@code stop} 都不做"有没有东西可停"的判断。
     */
    private static int stopEmote(List<NpcEntity> npcs, CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            npc.clearEmote();
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.npc.play_stop", npcs.size()), true);
        return npcs.size();
    }

    /**
     * 以目标 NPC 为锚点播放一条过场动画（CG），严格仅允许单个 NPC。
     * <p>
     * 校验顺序（均不静默）：① 必须由玩家执行（非玩家抛原版内建异常）→ ② 只能命中 1 只 NPC →
     * ③ CG 名称存在于 {@link CgRegistry} → ④ 交由 {@link CgAnimation#play} 预检并下发。
     * 中途手动中断仍由 FDLib 自带的 {@code /fdlib fix cutscene} 处理。
     */
    private static int playCg(List<NpcEntity> npcs, String name, CommandSourceStack source)
            throws CommandSyntaxException {
        ServerPlayer viewer = source.getPlayerOrException();
        if (npcs.size() > 1) {
            source.sendFailure(Component.translatable("beloong.command.cg.multiple_targets", npcs.size()));
            return 0;
        }
        Optional<CgAnimation> found = CgRegistry.byName(name);
        if (found.isEmpty()) {
            source.sendFailure(Component.translatable(
                    "beloong.command.cg.unknown", name, String.join(", ", CgRegistry.names())));
            return 0;
        }
        CgAnimation cg = found.get();
        NpcEntity npc = npcs.getFirst();
        if (cg.play(viewer, npc) == 0) {
            source.sendFailure(Component.translatable("beloong.command.cg.failed", cg.name()));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.cg.play", cg.name(), npc.getDisplayName()), true);
        return 1;
    }

    /** 恢复到默认状态：状态→待机、无移动、无攻击、**无表情**（等于刚被召唤出来的样子）。 */
    private static int reset(List<NpcEntity> npcs, CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            npc.resetToDefault();
        }
        source.sendSuccess(() -> Component.translatable(
                "beloong.command.npc.reset", npcs.size()), true);
        return npcs.size();
    }

    /** 在各目标当前维度瞬移，清掉正在执行的移动指令和寻路。 */
    private static int teleport(List<NpcEntity> npcs, Vec3 pos, @Nullable Float yaw, @Nullable Float pitch,
                                CommandSourceStack source) {
        for (NpcEntity npc : npcs) {
            float y = yaw != null ? yaw : npc.getYRot();
            float p = pitch != null ? pitch : npc.getXRot();
            npc.stopMoving();
            npc.getNavigation().stop();
            npc.moveTo(pos.x, pos.y, pos.z, y, p);
            npc.setYHeadRot(y);
            source.sendSuccess(() -> Component.translatable("beloong.command.mynpc.tp",
                    npc.getDisplayName(), pos.x, pos.y, pos.z), true);
        }
        return npcs.size();
    }

    private static int effect(List<NpcEntity> npcs, Holder<MobEffect> effect, @Nullable Integer seconds,
                              int amplifier, boolean showParticles, CommandSourceStack source) {
        MobEffect mobEffect = effect.value();
        int duration = mobEffect.isInstantenous() ? (seconds == null ? 1 : seconds)
                : (seconds == null ? 600 : seconds * 20);
        int applied = 0;
        for (NpcEntity npc : npcs) {
            if (!npc.addEffect(new MobEffectInstance(effect, duration, amplifier, false, showParticles),
                    source.getEntity())) {
                source.sendFailure(Component.translatable("beloong.command.mynpc.effect_failed",
                        npc.getDisplayName(), mobEffect.getDisplayName()));
                continue;
            }
            applied++;
            source.sendSuccess(() -> Component.translatable("beloong.command.mynpc.effect",
                    npc.getDisplayName(), mobEffect.getDisplayName(), duration / 20), true);
        }
        return applied;
    }

    /** 调试视角只影响执行玩家的可见性。 */
    private static int toggleDebug(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.translatable("beloong.command.npc.debug.player_only"));
            return 0;
        }
        boolean now = NpcDebugView.toggle(player);
        source.sendSuccess(() -> Component.translatable(
                now ? "beloong.command.npc.debug.on" : "beloong.command.npc.debug.off"), false);
        return 1;
    }
}
