package com.zonlong.beloong.command;

import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.zonlong.beloong.BeLoongCore;
import com.zonlong.beloong.entity.NpcEntity;
import com.zonlong.beloong.npcstory.NpcStoryLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** 解析玩家在当前维度拥有的 NPC 分身。动作统一由 {@link NpcCommand} 注册。 */
final class MynpcCommand {

    private MynpcCommand() {}

    /**
     * {@code type} 参数的补全：只列**有剧情声明**（{@code npc_story}）的实体类型。
     * <p>
     * 理由：只有这些类型才可能拥有私有分身 ⇒ 补全列表就是"这条命令能用的全部取值"，
     * 比列全部实体类型更有用，也顺带告诉了作者"还有哪些 NPC 接了剧情"。
     */
    private static final SuggestionProvider<CommandSourceStack> TYPE_SUGGESTIONS =
            (ctx, builder) -> SharedSuggestionProvider.suggestResource(
                    NpcStoryLoader.INSTANCE.all().keySet().stream()
                            .map(BuiltInRegistries.ENTITY_TYPE::getKey)
                            .filter(Objects::nonNull)
                            .toList(),
                    builder);

    static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> targetArgument() {
        return Commands.argument("type", ResourceLocationArgument.id()).suggests(TYPE_SUGGESTIONS);
    }

    static List<NpcEntity> resolveTargets(CommandContext<CommandSourceStack> ctx) {
        NpcEntity npc = resolveTarget(ctx.getSource(), ResourceLocationArgument.getId(ctx, "type"));
        return npc == null ? List.of() : List.of(npc);
    }

    /**
     * 解析"执行者自己那只该类型 NPC"。
     * <p>
     * 规则：{@code type == X ∧ BeloongOwner == 执行者 UUID}，只查执行者**当前维度**
     * （命令都是由玩家在 NPC 旁边触发的；跨维度找不到就明确报错，不做跨维度传送）。
     * <p>
     * 命中多只（异常：重复分身，正常会被对账器收敛掉）⇒ 取 {@code bornAt} 最大者并留一条 WARN ——
     * 与对账器"重复分身保留最近出生的"是**同一个取舍**，免得命令动的那只和留下来的那只不是同一只。
     *
     * @return 目标；解析不出时**已经报错**并返回 {@code null}（调用方直接 return 0）
     */
    @Nullable
    private static NpcEntity resolveTarget(CommandSourceStack source, ResourceLocation typeId) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            // 命令方块/控制台没有"该玩家" ⇒ 明确报错，不猜目标。
            source.sendFailure(Component.translatable("beloong.command.mynpc.not_a_player"));
            return null;
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(typeId).orElse(null);
        if (type == null) {
            source.sendFailure(Component.translatable("beloong.command.mynpc.unknown_type",
                    typeId.toString(), availableTypes()));
            return null;
        }

        List<NpcEntity> mine = new ArrayList<>();
        for (Entity entity : player.serverLevel().getAllEntities()) {
            if (entity.getType() == type && entity instanceof NpcEntity npc
                    && player.getUUID().equals(npc.owner())) {
                mine.add(npc);
            }
        }
        if (mine.isEmpty()) {
            // 这里**必须**报错：退化成"最近的那只"正是本族要消灭的行为。
            source.sendFailure(Component.translatable("beloong.command.mynpc.no_owned_npc",
                    typeId.toString(), player.serverLevel().dimension().location().toString()));
            return null;
        }
        if (mine.size() > 1) {
            BeLoongCore.LOGGER.warn(
                    "[BeLoong] player '{}' owns {} '{}' npcs — picking the newest for this command",
                    player.getGameProfile().getName(), mine.size(), typeId);
            // ⚠️ 必须与对账器**逐字同一取舍**（NpcStoryHandler 的重复分身处理）：
            // bornAt 优先，并列（旧实体的 0、或同 tick 生成）时取**离玩家最近**的那个 ——
            // 否则命令动的那只可能正是对账器马上要删掉的那只，而类注释还宣称"同一个取舍"。
            mine.sort(Comparator
                    .comparingLong(NpcEntity::bornAt).reversed()
                    .thenComparingDouble(player::distanceToSqr));
        }
        return mine.get(0);
    }

    /** 已接剧情的实体类型清单（错误提示用）。 */
    private static String availableTypes() {
        List<String> names = new ArrayList<>();
        NpcStoryLoader.INSTANCE.all().keySet().stream()
                .map(BuiltInRegistries.ENTITY_TYPE::getKey)
                .filter(Objects::nonNull)
                .map(ResourceLocation::toString)
                .sorted()
                .forEach(names::add);
        return names.isEmpty() ? "(none)" : String.join(", ", names);
    }
}
