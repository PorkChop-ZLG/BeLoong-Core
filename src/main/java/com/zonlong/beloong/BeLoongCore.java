package com.zonlong.beloong;

import com.zonlong.beloong.npcstory.NpcStoryHandler;
import com.zonlong.beloong.npcstory.NpcScripts;
import com.zonlong.beloong.npcstory.ScriptTalk;
import com.zonlong.beloong.tutorial.TutorialPayload;
import com.zonlong.beloong.npcstory.ArenaMarkerPayload;
import com.zonlong.beloong.npcstory.WaystoneObjective;
import com.zonlong.beloong.npcstory.InteractionPayload;
import com.zonlong.beloong.npcstory.StoryTime;
import com.zonlong.beloong.npcstory.StoryTimePayload;
import com.zonlong.beloong.dialogue.LastDialogueNpc;
import com.mojang.logging.LogUtils;
import com.zonlong.beloong.ability.LifeHealInterruptHandler;
import com.zonlong.beloong.command.RouteCommand;
import com.zonlong.beloong.block.HellGateKeyWatcher;
import com.zonlong.beloong.block.LoongPalacePortalActivation;
import com.zonlong.beloong.cg.CgCompletionHandler;
import com.zonlong.beloong.cg.CgFinishedPayload;
import com.zonlong.beloong.cg.CgStartedPayload;
import com.zonlong.beloong.entity.NpcDebugView;
import com.zonlong.beloong.npcstory.LoadedNpcIndex;
import com.zonlong.beloong.npcstory.NpcClientReadyPayload;
import com.zonlong.beloong.npcstory.NpcPrologueHandler;
import com.zonlong.beloong.npcstory.NpcOpeningPreparePayload;
import com.zonlong.beloong.npcstory.NpcOpeningSignalPayload;
import com.zonlong.beloong.npcstory.NpcOpeningReleasePayload;
import com.zonlong.beloong.command.CleanDeadCommand;
import com.zonlong.beloong.command.EssenceCommand;
import com.zonlong.beloong.command.NpcCommand;
import com.zonlong.beloong.compat.betterendisland.DragonSummonHandler;
import com.zonlong.beloong.compat.bomd.LichLootFloatHandler;
import com.zonlong.beloong.trophy.BossTrophies;
import com.zonlong.beloong.compat.dragonsurvival.ClawSwordAdvancementHandler;
import com.zonlong.beloong.compat.ftbchunks.LoongPalaceProtectionHandler;
import com.zonlong.beloong.compat.healthbars.ExecuteMarkSyncPayload;
import com.zonlong.beloong.compat.ironsspellbooks.DeadKingAdvancementHandler;
import com.zonlong.beloong.compat.ironsspellbooks.GoldCrownHandler;
import com.zonlong.beloong.compat.ironsspellbooks.LoongPalaceSpellBanHandler;
import com.zonlong.beloong.compat.lockdown.LockdownTemplateMigration;
import com.zonlong.beloong.compat.viscriptshop.ShopUnlockManager;
import com.zonlong.beloong.compat.viscriptshop.ShopWorldReload;

import com.zonlong.beloong.dialogue.NpcDialogueHandler;
import com.zonlong.beloong.dialogue.NpcDialogueLoader;
import com.zonlong.beloong.dialogue.NpcDialogueOpenPayload;
import com.zonlong.beloong.dialogue.NpcDialogueReplyPayload;
import com.zonlong.beloong.emote.NpcEmoteDurationPayload;
import com.zonlong.beloong.emote.NpcEmoteExpiryHandler;
import com.zonlong.beloong.fluid.BeloongWaterContactHandler;
import com.zonlong.beloong.fluid.BeloongWaterRegionLoader;
import com.zonlong.beloong.item.ModCreativeModeTabs;
import com.zonlong.beloong.item.ModItems;
import com.zonlong.beloong.network.TreasureSyncPayload;
import com.zonlong.beloong.network.TreasureRangePayload;
import com.zonlong.beloong.treasure.TreasureRangeLoader;
import com.zonlong.beloong.perf.EffectEntityJoinGate;
import com.zonlong.beloong.registry.ModAttributes;
import com.zonlong.beloong.registry.ModAttachments;
import com.zonlong.beloong.registry.ModBlocks;
import com.zonlong.beloong.registry.ModCriteria;
import com.zonlong.beloong.registry.ModDataComponents;
import com.zonlong.beloong.registry.ModEntities;
import com.zonlong.beloong.registry.ModMobEffects;
import com.zonlong.beloong.registry.ModParticles;
import com.zonlong.beloong.registry.ModSounds;
import com.zonlong.beloong.npcstory.NpcStoryLoader;
import com.zonlong.beloong.registry.ExecuteMarkSyncHandler;
import com.zonlong.beloong.registry.ManaLossHandler;
import com.zonlong.beloong.structure.StructureEffectHandler;
import com.zonlong.beloong.structure.StructureEffectLoader;
import com.zonlong.beloong.transport.DimensionTransportHandler;
import com.zonlong.beloong.treasure.TreasureGrowthLoader;
import com.zonlong.beloong.waystoneplacement.WaystonePlacementHandler;
import com.zonlong.beloong.waystoneplacement.WaystonePlacementLoader;
import com.zonlong.beloong.worldgen.BeloongSurfaceRules;
import terrablender.api.SurfaceRuleManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import com.zonlong.beloong.worldgen.DisasterBiomeSubstitution;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.slf4j.Logger;


/**
 * 化龙核心（BeLoong Core）模组主类。
 * <p>
 * 模组 ID：{@value #MODID}。
 * 这是 NeoForge 加载该模组的入口点，构造函数按以下顺序初始化所有子系统：
 * <ol>
 *   <li>物品注册（{@link ModItems}）</li>
 *   <li>方块和 BlockEntity 注册（{@link ModBlocks}）— 包含天灾传送门相关方块</li>
 *   <li>创造模式标签页注册（{@link ModCreativeModeTabs}）</li>
 *   <li>属性注册（{@link ModAttributes}）</li>
 *   <li>药水效果注册（{@link ModMobEffects}）</li>
 *   <li>事件处理器注册（{@link DimensionTransportHandler}）</li>
 *   <li>配置文件注册（客户端/通用/服务端 三个配置）</li>
 * </ol>
 *
 * @see BeLoongCoreClient 客户端初始化（渲染器注册）
 * @see Config 配置文件
 */
@Mod(BeLoongCore.MODID)
public class BeLoongCore {

    /** 模组 ID，全局唯一标识符。在 {@code neoforge.mods.toml} 中定义。 */
    public static final String MODID = "beloong";

    /** SLF4J 日志记录器。日志输出到 {@code run/logs/latest.log}。 */
    public static final Logger LOGGER = LogUtils.getLogger();

    /**
     * 模组构造函数。
     * FML 自动注入 {@link IEventBus} 和 {@link ModContainer} 参数。
     *
     * @param modEventBus  Mod 事件总线，用于注册方块、物品、配置等
     * @param modContainer 模组容器，用于注册配置文件
     */
    public BeLoongCore(IEventBus modEventBus, ModContainer modContainer) {
        modEventBus.addListener(this::commonSetup);
        BossTrophies.register();

        // === 注册阶段 ===
        ModItems.register(modEventBus);              // 物品
        ModDataComponents.register(modEventBus);     // 数据组件（魔源封存技能）
        ModBlocks.register(modEventBus);             // 方块 + BlockEntity
        ModEntities.register(modEventBus);           // 实体
        ModSounds.register(modEventBus);             // 音效
        ModParticles.register(modEventBus);          // 粒子类型
        ModCreativeModeTabs.register(modEventBus);   // 创造模式标签页
        ModAttributes.REGISTRY.register(modEventBus);
        ModMobEffects.REGISTRY.register(modEventBus);
        ModAttachments.register(modEventBus);        // 数据附件（斩杀冷却票据）
        ModCriteria.REGISTRY.register(modEventBus);  // 进度判据

        // === 事件处理器 ===
        NeoForge.EVENT_BUS.register(this);
        NeoForge.EVENT_BUS.register(TreasureGrowthLoader.INSTANCE);
        NeoForge.EVENT_BUS.register(new DimensionTransportHandler());
        NeoForge.EVENT_BUS.register(new CgCompletionHandler());           // CG 播完 ⇒ 授予进度（含掉线补授）
        NeoForge.EVENT_BUS.register(new NpcDebugView());                 // 调试视角：登录装载/登出清理
        NeoForge.EVENT_BUS.register(new NpcPrologueHandler());            // 序章：进游戏等一会儿 ⇒ 送回龙宫 ⇒ 生成分身 ⇒ 授予 root ⇒ 播登场 CG
        NeoForge.EVENT_BUS.register(new StoryTime());
        NeoForge.EVENT_BUS.register(new LoongPalacePortalActivation());   // 龙宫门：注水激活 + 提示节流清理
        var structureEffects = new StructureEffectHandler();
        NeoForge.EVENT_BUS.register(structureEffects);
        modEventBus.addListener(structureEffects::onConfigReload);
        NeoForge.EVENT_BUS.register(new ManaLossHandler());
        NeoForge.EVENT_BUS.register(new BeloongWaterContactHandler());
        NeoForge.EVENT_BUS.register(new WaystonePlacementHandler());
        NeoForge.EVENT_BUS.register(new ClawSwordAdvancementHandler());   // 爪牙槽教学进度
        NeoForge.EVENT_BUS.register(new LifeHealInterruptHandler());      // 灵愈：施法期间挨打则打断
        NeoForge.EVENT_BUS.register(new DeadKingAdvancementHandler());    // 死者之王击杀进度
        NeoForge.EVENT_BUS.register(new GoldCrownHandler());
        NeoForge.EVENT_BUS.register(new LoadedNpcIndex());               // 已加载 NPC 索引（S1：join/leave 事件维护，替代全实体扫描）
        NeoForge.EVENT_BUS.register(new NpcStoryHandler());              // NPC 剧情：获得起点进度 ⇒ 生成私有分身 + 由它播 CG
        NeoForge.EVENT_BUS.register(new NpcEmoteExpiryHandler());        // 一次性表情：到期把 DATA_EMOTE 清回 ""（修"重新追踪就重播"）
        NeoForge.EVENT_BUS.register(new LichLootFloatHandler());          // 暗夜巫妖：掉落悬停在死亡点 + 原版描边
        NeoForge.EVENT_BUS.register(new LoongPalaceSpellBanHandler());    // 龙宫：禁铁魔法常规施法（放行 /cast 龙技能）
        NeoForge.EVENT_BUS.register(new LastDialogueNpc());             // 玩家退出时清掉"最近对话过的 NPC"映射
        NeoForge.EVENT_BUS.register(new ScriptTalk());
        NeoForge.EVENT_BUS.register(new com.zonlong.beloong.npcstory.StoryTutorial());
        NeoForge.EVENT_BUS.register(new com.zonlong.beloong.npcstory.ArenaEncounter());
        NeoForge.EVENT_BUS.register(new com.zonlong.beloong.entity.PlayerProtection());
        NeoForge.EVENT_BUS.register(new WaystoneObjective());
        NeoForge.EVENT_BUS.register(new NpcDialogueHandler());            // NPC 对话：服务端受理右键
        NeoForge.EVENT_BUS.register(new HellGateKeyWatcher());             // 地狱之门钥匙 tag 的加载期体检
        // 斩杀标记同步：把标记的 amplifier 发给能看见该生物的玩家（原版只同步粒子外观，不同步效果本体）
        NeoForge.EVENT_BUS.register(new ExecuteMarkSyncHandler());
        // 特效实体"读盘闸门"：把修复前就已堆积在旧存档里的 camera_shake / dynamic_camera_zoom
        // 挡在世界之外（取消 join）。判定与账目见 perf/EffectEntityCap 与 perf/EffectEntityJoinGate。
        NeoForge.EVENT_BUS.register(new EffectEntityJoinGate());

        if (ModList.get().isLoaded("lockdown")) {
            NeoForge.EVENT_BUS.register(new LockdownTemplateMigration());
        }
        if (ModList.get().isLoaded("ftbchunks")) {
            LoongPalaceProtectionHandler.register();
        }
        if (ModList.get().isLoaded("betterendisland")) {
            NeoForge.EVENT_BUS.register(new DragonSummonHandler());
        }
        if (ModList.get().isLoaded("viscript_shop")) {
            NeoForge.EVENT_BUS.register(ShopUnlockManager.INSTANCE);
        }

        // === 配置文件 ===
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);
        modContainer.registerConfig(ModConfig.Type.SERVER, Config.SERVER_SPEC);

        // === 网络包注册 ===
        modEventBus.addListener(this::registerPayloads);
    }

    /**
     * 网络包注册（Play 阶段、服务端 → 客户端）。
     * <p>
     * 两条包的**下发时机刻意不同**：
     * <ul>
     *   <li>{@link TreasureSyncPayload} —— 玩家登录或数据包重载后同步财宝提示；</li>
     *   <li>{@link NpcDialogueOpenPayload} —— **不**做登录同步，只在玩家右键命中时把**那一条**发给他
     *       （对话是请求/响应式的，客户端只需要"这一次要显示的这一段"）。</li>
     *   <li>{@link NpcDialogueReplyPayload} —— 玩家选择回复或关闭会话。跳转目标由服务端解析。</li>
     * </ul>
     */
    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(MODID);
        registrar.versioned("2").playToClient(TreasureRangePayload.TYPE, TreasureRangePayload.CODEC, TreasureRangePayload::handleClient);
        registrar.versioned("2").playToClient(
                TreasureSyncPayload.TYPE,
                TreasureSyncPayload.STREAM_CODEC,
                TreasureSyncPayload::handleClient);
        // 对话打开与回复共享一个协议版本。客户端与服务端需要一起更新。
        PayloadRegistrar dialogueRegistrar = registrar.versioned("12");
        com.zonlong.beloong.npcstory.FinalePayload.register(dialogueRegistrar);
        dialogueRegistrar.playToClient(ArenaMarkerPayload.TYPE, ArenaMarkerPayload.STREAM_CODEC, ArenaMarkerPayload::handleClient);
        dialogueRegistrar.playToClient(TutorialPayload.TYPE, TutorialPayload.CODEC, TutorialPayload::receive);
        dialogueRegistrar.playToServer(TutorialPayload.Window.TYPE, TutorialPayload.Window.CODEC, TutorialPayload.Window::receive);
        dialogueRegistrar.playToClient(StoryTimePayload.TYPE, StoryTimePayload.CODEC, StoryTimePayload::receive);
        dialogueRegistrar.playToClient(InteractionPayload.TYPE, InteractionPayload.CODEC, InteractionPayload::receive);
        dialogueRegistrar.playToClient(InteractionPayload.Scene.TYPE, InteractionPayload.Scene.CODEC, InteractionPayload.Scene::receive);
        dialogueRegistrar.playToServer(InteractionPayload.SceneStep.TYPE, InteractionPayload.SceneStep.CODEC, InteractionPayload.SceneStep::receive);
        dialogueRegistrar.playToServer(InteractionPayload.Talk.TYPE, InteractionPayload.Talk.CODEC, InteractionPayload.Talk::receive);
        dialogueRegistrar.playToClient(
                NpcDialogueOpenPayload.TYPE,
                NpcDialogueOpenPayload.STREAM_CODEC,
                NpcDialogueOpenPayload::handleClient);
        // 斩杀标记同步：客户端拿不到生物的 MobEffectInstance（原版只同步粒子外观），
        // 所以由服务端在标记变化时补发 entityId + amplifier。见 ExecuteMarkSyncPayload 的类注释。
        registrar.playToClient(
                ExecuteMarkSyncPayload.TYPE,
                ExecuteMarkSyncPayload.STREAM_CODEC,
                ExecuteMarkSyncPayload::handleClient);
        // 注意方向：这是**服务端受理**的包（playToServer），不是 playToClient。
        dialogueRegistrar.playToServer(
                NpcDialogueReplyPayload.TYPE,
                NpcDialogueReplyPayload.STREAM_CODEC,
                NpcDialogueReplyPayload::handleServer);
        // NPC 一次性表情的时长申报（同样是 playToServer）：服务端据此到期清 DATA_EMOTE。
        // 长度是**客户端资产数据**，服务端无从知道 ⇒ 只能由客户端把结论送过来。
        registrar.versioned("2").playToServer(
                NpcEmoteDurationPayload.TYPE,
                NpcEmoteDurationPayload.STREAM_CODEC,
                NpcEmoteDurationPayload::handleServer);
        dialogueRegistrar.playToClient(NpcClientReadyPayload.TYPE, NpcClientReadyPayload.STREAM_CODEC,
                NpcClientReadyPayload::handleClient);
        dialogueRegistrar.playToServer(NpcClientReadyPayload.Click.TYPE, NpcClientReadyPayload.Click.CODEC,
                NpcClientReadyPayload.Click::receive);
        registrar.versioned("2").playToClient(NpcOpeningPreparePayload.TYPE, NpcOpeningPreparePayload.STREAM_CODEC,
                NpcOpeningPreparePayload::handleClient);
        registrar.playToServer(NpcOpeningSignalPayload.TYPE, NpcOpeningSignalPayload.STREAM_CODEC,
                NpcOpeningSignalPayload::handleServer);
        registrar.playToClient(NpcOpeningReleasePayload.TYPE, NpcOpeningReleasePayload.STREAM_CODEC,
                NpcOpeningReleasePayload::handleClient);
        // CG 开播和结束包用同一个实例编号配对。
        registrar.versioned("2").playToClient(
                CgStartedPayload.TYPE,
                CgStartedPayload.STREAM_CODEC,
                CgStartedPayload::handleClient);
        registrar.versioned("2").playToServer(
                CgFinishedPayload.TYPE,
                CgFinishedPayload.STREAM_CODEC,
                CgFinishedPayload::handleServer);
    }

    /** FML 通用设置（双端都执行）。 */
    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("BeLoong Launch!");

        // 天灾维度的 beloong: 命名空间地表规则。
        //
        // 时机要求：TerraBlender 的 MixinNoiseGeneratorSettings 会在**首次** surfaceRule() 调用时
        // 一次性构建并缓存 namespacedSurfaceRuleSource（含当时的规则表快照），
        // 那发生在服务端启动（LevelUtils.initializeBiomes）之后。
        // 因此在 common setup 注册即可——早于服务端启动。
        //
        // 必须用 enqueueWork 包起来：FMLCommonSetupEvent 是**并行分发**的，而
        // SurfaceRuleManager 内部是普通 HashMap（SurfaceRuleManager.java:35）。
        // BWG 自己也是这么做的（BiomesWeveGoneNeoForge.onInitialize 里
        // event.enqueueWork(() -> TerraBlenderRegister.register())）。
        // 若发生丢失更新，本规则会被静默丢弃——正是本功能最怕的失效模式
        // （windswept 变成草坡），且不会有任何报错。
        event.enqueueWork(() -> {
            SurfaceRuleManager.addSurfaceRules(
                    SurfaceRuleManager.RuleCategory.OVERWORLD,
                    "beloong",
                    BeloongSurfaceRules.makeRules());
            LOGGER.info("[BeLoong] registered beloong-namespaced surface rules (disaster-dimension custom biomes)");
        });
    }

    /** 注册服务器资源重载监听器。 */
    @SubscribeEvent
    public void addServerReloadListeners(AddReloadListenerEvent event) {
        event.addListener(TreasureGrowthLoader.INSTANCE);
        event.addListener(TreasureRangeLoader.INSTANCE);
        event.addListener(StructureEffectLoader.INSTANCE);
        event.addListener(BeloongWaterRegionLoader.INSTANCE);
        event.addListener(WaystonePlacementLoader.INSTANCE);
        event.addListener(ShopUnlockManager.INSTANCE);   // 进度 -> ViScriptShop 商店标记规则（目录 beloong/shop_unlocks）
        event.addListener(NpcDialogueLoader.INSTANCE);   // NPC 对话（服务端权威，读 data/ 树）
        // 交给加载器 registry access —— 只为让它能在**加载期**校验 dimension.host 是否存在
        // （维度没有静态注册表，而 AddReloadListenerEvent 正好带着这次重载的 RegistryAccess）。
        // 每次重载都会重新绑定；加载器本身仍是单例 INSTANCE。
        NpcStoryLoader.INSTANCE.bindRegistryAccess(event.getRegistryAccess());
        event.addListener(new NpcScripts(event.getServerResources().getAdvancements()));
        event.addListener(NpcStoryLoader.INSTANCE);     // NPC 剧情声明（同上，目录 beloong/npc_story）
    }

    /**
     * 注册命令。
     * <p>
     * {@code RegisterCommandsEvent} 在每次服务端启动（含单人世界的内置服务端）时触发，
     * 命令注册在**该次**的 dispatcher 上，因此每次都要重新注册。
     * <p>
     * 四条命令入口：{@link NpcCommand}（{@code npc}/{@code mynpc}/{@code npcdebug}，含过场动画播放）、
     * {@link RouteCommand}（按玩家定位的路线指派）、{@link EssenceCommand}（把技能注入主手魔源）、
     * {@link CleanDeadCommand}（清理假死尸体）。
     * 它们共享 {@code /beloong} 这个根字面量 —— 各自 {@code register} 一个同名 literal 是**可以**的：
     * Brigadier 会按下标名把子树合并（{@code CommandNode.addChild}）。
     * <p>
     * ⚠️ 合并**不带走**后注册者的 {@code requires} 谓词 ⇒ 每处都必须写同样的权限等级，
     * 否则改后注册的那一处是无效的。
     * <p>
     * ⚠️ {@link EssenceCommand} 额外需要 {@code event.getBuildContext()} ——
     * 只有它能提供数据包注册表（{@code dragonsurvival:dragon_ability}）的查找入口。
     */
    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        NpcCommand.register(event.getDispatcher(), event.getBuildContext());
        com.zonlong.beloong.npcstory.StoryCommands.register(event.getDispatcher());
        RouteCommand.register(event.getDispatcher());   // 按玩家定位的路线指派（ChatBox 选项调用）
        EssenceCommand.register(event.getDispatcher(), event.getBuildContext());   // 技能注入主手魔源
        CleanDeadCommand.register(event.getDispatcher());                          // 清理假死尸体（全维度、仅执行时扫描）
    }

    /** 服务端启动时触发。 */
    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("BeLoong Launch!");
    }

    /**
     * 服务端完全启动后，输出天灾维度的 worldgen 账目。
     * <p>
     * 三条注入路径各有一条对应的观测（见 {@link DisasterBiomeSubstitution}）：
     * index 0 兜底树的替换账目（初始化期打印）、region 树账目（初始化期打印）、
     * 以及此处的 <b>查询层 {@code possibleBiomes()} 账目</b>——
     * 它必须等到各维度的 {@code ServerLevel} 都建好才拿得到。
     */
    @SubscribeEvent
    public void onServerStarted(ServerStartedEvent event) {
        DisasterBiomeSubstitution.logPossibleBiomes(event.getServer());
        BeloongSurfaceRules.logRegisteredNamespaces();
        ShopWorldReload.onServerStarted(event);
    }
}
