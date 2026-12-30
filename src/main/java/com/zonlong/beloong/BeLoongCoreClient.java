package com.zonlong.beloong;

import com.mojang.logging.LogUtils;
import com.zonlong.beloong.client.trophy.TrophyGeometry;
import com.zonlong.beloong.block.DisasterPortalBlock;
import com.zonlong.beloong.client.DihuangLoongRenderer;
import com.zonlong.beloong.client.DisasterPortalRenderer;
import com.zonlong.beloong.client.DisasterPortalTransitionScreen;
import com.zonlong.beloong.client.HellGateRenderer;
import com.zonlong.beloong.client.LoongPalaceSkyTickHandler;
import com.zonlong.beloong.client.MoRenderer;
import com.zonlong.beloong.client.WhiteDragonRenderer;
import com.zonlong.beloong.client.NpcClientSyncHandler;
import com.zonlong.beloong.client.NpcInteraction;
import com.zonlong.beloong.client.TornadoRenderer;
import com.zonlong.beloong.client.TornadoSoundHandler;
import com.zonlong.beloong.client.model.TornadoModel;
import com.zonlong.beloong.client.particle.LoongPalacePortalParticle;
import com.zonlong.beloong.client.sky.LoongPalaceSkyEffects;
import com.zonlong.beloong.compat.healthbars.ExecuteMarkCache;
import com.zonlong.beloong.registry.ModBlocks;
import com.zonlong.beloong.registry.ModEntities;
import com.zonlong.beloong.registry.ModParticles;
import io.redspace.ironsspellbooks.registries.ItemRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.slf4j.Logger;

/**
 * 化龙核心模组的客户端初始化类。
 * <p>
 * 仅在客户端（物理客户端或单人游戏的内置服务端客户端）加载，
 * 专用服务器不会加载此类 —— 由 {@code dist = Dist.CLIENT} 保证。
 * <p>
 * <b>客户端特有注册：</b>
 * <ul>
 *   <li>配置文件 GUI（NeoForge 模组菜单集成）</li>
 *   <li>{@link DisasterPortalRenderer} — 天灾传送门方块的 BlockEntity 渲染器绑定</li>
 *   <li>{@link TornadoRenderer} — 龙卷风实体渲染器（几何由 {@link TornadoModel} 提供）</li>
 *   <li>{@link LoongPalaceSkyEffects} — 龙宫维度天空特效</li>
 * </ul>
 *
 * @see BeLoongCore 主模组类
 * @see DisasterPortalRenderer 传送门自定义渲染器
 */
@Mod(value = BeLoongCore.MODID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = BeLoongCore.MODID, value = Dist.CLIENT)
public class BeLoongCoreClient {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 配置 GUI 扩展点注册。允许在 NeoForge 模组菜单中直接编辑配置。 */
    public BeLoongCoreClient(IEventBus modEventBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        NeoForge.EVENT_BUS.register(new LoongPalaceSkyTickHandler());
        com.zonlong.beloong.client.tutorial.TutorialOverlay.install();
        NeoForge.EVENT_BUS.register(new com.zonlong.beloong.client.tutorial.ArenaTargetRenderer());
        NeoForge.EVENT_BUS.register(new NpcClientSyncHandler());
        com.zonlong.beloong.npcstory.StoryTimePayload.bind(com.zonlong.beloong.client.StoryTimeClient::receive);
        modEventBus.addListener(NpcInteraction::register);
        modEventBus.addListener(TrophyGeometry::register);
        NeoForge.EVENT_BUS.register(new NpcInteraction());
        // 龙卷风实体的持续风声：客户端循环实例，绑在风柱实体上（起停见 TornadoSoundHandler）。
        NeoForge.EVENT_BUS.register(new TornadoSoundHandler());
    }

    @SubscribeEvent
    static void crownTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().is(ItemRegistry.DEV_CROWN.get())) {
            event.getToolTip().add(Component.translatable("tooltip.beloong.gold_crown.unique")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * 登录时清空斩杀标记缓存。
     * <p>
     * 实体网络 id 只在一次连接内唯一，掉线重连后会被回收；不清的话，一个陈旧条目可能落到另一只
     * 新实体身上，在血条上显出一条<b>凭空出现的斩杀线</b>。见 {@code ExecuteMarkCache#clear()}。
     */
    @SubscribeEvent
    static void onClientLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        ExecuteMarkCache.clear();
    }

    /** 注册龙宫传送门的粒子渲染工厂（贴图沿用原版 generic_*，只换配色）。 */
    @SubscribeEvent
    static void registerParticleProviders(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(ModParticles.LOONG_PALACE_PORTAL.get(),
                LoongPalacePortalParticle.Factory::new);
    }

    /**
     * 注册渲染器：天灾传送门的 BlockEntity 渲染器（BER）+ 龙卷风实体渲染器。
     * <p>
     * 将自定义的 {@link DisasterPortalRenderer} 绑定到
     * {@link ModBlocks#DISASTER_PORTAL_BLOCK_ENTITY}，
     * 实现天灾传送门方块的隧道视觉效果。
     * <p>
     * 该渲染器是原版 {@code TheEndPortalRenderer} 的重新实现，
     * 使用标准实体渲染管线（{@code RenderType.entitySolid}）绘制自定义贴图，
     * 因此兼容原版与 Iris 等第三方光影管线。
     * 由于原版渲染器内部将 BlockEntity 硬转型为 {@code TheEndPortalBlockEntity}，
     * 无法直接复用，因此需要自定义实现。
     * <p>
     * 龙卷风那一行把 {@link ModEntities#TORNADO} 绑到 {@link TornadoRenderer}；
     * 它依赖 {@link #registerLayerDefinitions} 先注册好模型层，见该方法的说明。
     */
    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(
                ModBlocks.DISASTER_PORTAL_BLOCK_ENTITY.get(),
                DisasterPortalRenderer::new);
        // 地狱之门：整扇门（5×8）只在基准格渲染一次，见 HellGateRenderer。
        event.registerBlockEntityRenderer(
                ModBlocks.HELL_GATE_BLOCK_ENTITY.get(),
                HellGateRenderer::new);
        event.registerEntityRenderer(ModEntities.TORNADO.get(), TornadoRenderer::new);
        // 地黄龙 NPC：GeckoLib 渲染器（模型/动画/贴图三件套随 jar 分发，设计文档 2026-09-21）
        event.registerEntityRenderer(ModEntities.DIHUANG_LOONG.get(), DihuangLoongRenderer::new);
        // 末 NPC：同为 GeckoLib 渲染器（YSM 移植模型，见 docs/末模型分析.md）
        event.registerEntityRenderer(ModEntities.MO.get(), MoRenderer::new);
        event.registerEntityRenderer(ModEntities.WHITE_DRAGON.get(), WhiteDragonRenderer::new);
    }

    /**
     * 注册实体模型层。
     * <p>
     * 必须在 {@link #registerRenderers} 之前或同时完成，否则
     * {@code context.bakeLayer(TornadoModel.LAYER)} 会抛
     * {@code IllegalArgumentException: Model layer ... not registered}。
     */
    @SubscribeEvent
    static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TornadoModel.LAYER, TornadoModel::createBodyLayer);
    }

    @SubscribeEvent
    static void registerDimensionEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(
                ResourceLocation.fromNamespaceAndPath(BeLoongCore.MODID, "loong_palace"),
                new LoongPalaceSkyEffects());
    }


    /**
     * 注册天灾维度的「加载地形中」过渡界面。
     * <p>
     * 原版只对下界/末地提供专用背景（{@code ClientPacketListener#determineLevelLoadingReason}），
     * 其余维度走通用模糊底图。这里用 NeoForge 的注册点把 {@code beloong:disaster} 的<b>进入与离开</b>
     * 都换成 {@link DisasterPortalTransitionScreen}（天灾门贴图 + 轻压暗），与视角扭曲过渡配套。
     * <p>
     * 事件为 mod 总线、仅客户端（{@code IModBusEvent}），与本类其余注册方式一致。
     * <p>
     * <b>两个已知语义</b>（NeoForge {@code DimensionTransitionScreenManager#getScreen}）：
     * <ul>
     *   <li>取用优先级为 {@code conditional > 进入(to) > 离开(from) > 默认}，因此本模组的"回程背景"
     *       会被第三方对<b>主世界</b>的 {@code registerIncomingEffect} 静默顶掉（进入优先于离开）；</li>
     *   <li>两个注册方法的返回值是 {@code putIfAbsent} 的结果，冲突时返回 {@code false} 且不抛异常，
     *       因此这里显式检查并告警，避免"背景没生效"无从排查。</li>
     * </ul>
     * 另注：死亡重生走 {@code ClientPacketListener} 的 {@code getScreen(null, null)} 分支，
     * 按设计使用原版通用背景，不会套用本界面。
     */
    @SubscribeEvent
    static void registerDimensionTransitionScreens(RegisterDimensionTransitionScreenEvent event) {
        if (!event.registerIncomingEffect(DisasterPortalBlock.DISASTER_LEVEL, DisasterPortalTransitionScreen::new)) {
            LOGGER.warn("[BeLoongCore] failed to register the incoming transition screen for {}:"
                            + " the dimension is already taken by another mod (or registered twice)",
                    DisasterPortalBlock.DISASTER_LEVEL.location());
        }
        if (!event.registerOutgoingEffect(DisasterPortalBlock.DISASTER_LEVEL, DisasterPortalTransitionScreen::new)) {
            LOGGER.warn("[BeLoongCore] failed to register the outgoing transition screen for {}:"
                            + " the dimension is already taken by another mod",
                    DisasterPortalBlock.DISASTER_LEVEL.location());
        }
    }


}
