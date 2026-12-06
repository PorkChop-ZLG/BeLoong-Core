package com.zonlong.beloong.dialogue;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
// 只为 javadoc 的 {@link NpcEntity} 而导入（"stop_emote 只在被对话的实体是 NpcEntity 时生效"）
import com.zonlong.beloong.entity.NpcEntity;
import com.viscriptshop.util.ShopHelper;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/**
 * 一条 NPC 对话的数据定义（**一个实体类型一条**）。
 * <p>
 * 数据文件位于 {@code data/beloong/beloong/npc_dialogue/<entity>.json}，随模组 jar 分发，
 * 由**服务端**的 {@link NpcDialogueLoader} 经 {@code AddReloadListenerEvent} 解析。
 * 客户端**不持有全表** —— 玩家右键命中时服务端才把**那一条**经 {@link NpcDialogueOpenPayload}
 * 下发给他（见 {@code docs/plans/2026-09-25-npc-dialogue-data-driven-design.md}）。
 * <p>
 * 与「对话树」不同，本结构刻意只有**一维的页列表**：同类型实体只有一段对话，
 * 线性播放完即弹出选项。这是"仅供整合包使用"这一前提换来的简化，
 * 详见 {@code docs/plans/2026-09-20-npc-dialogue-design.md}。
 * <p>
 * 字段（除 {@code entity} 与 {@code pages} 外均可省略）：
 * <ul>
 *   <li>{@code entity} —— 绑定到哪个实体类型；</li>
 *   <li>{@code trigger} —— {@code empty_hand}（缺省）/ {@code any}，见 {@link Trigger}；</li>
 *   <li>{@code name} —— 说话人名字的**翻译键**；缺省用实体自身的显示名；</li>
 *   <li>{@code pages} —— 逐页文本，每页一个翻译键；页数即数组长度（不设计数字段，避免两处不同步）；</li>
 *   <li>{@code replies} —— 播放完毕后出现在「离开」**上方**的回复选项（可选，缺省空表）；
 *       每项指向一段 ChatBox 对话，是本系统与 ChatBox 的**唯一数据耦合点**，
 *       见 {@code docs/plans/2026-09-29-npc-dialogue-chatbox-bridge-design.md}；
 *       每项还可声明**开始进度 / 结束进度**（原版 advancement）来当阶段闸门 —— 判定见
 *       {@link NpcDialogueStage}，设计见
 *       {@code docs/plans/2026-09-29-npc-advancement-stage-system-design.md}。</li>
 * </ul>
 *
 * @param entity  绑定的实体类型
 * @param trigger 触发方式
 * @param name    说话人名字的翻译键（缺省用实体显示名）
 * @param pages   逐页文本（非空；空数组由加载器丢弃并报错）
 * @param replies 回复选项（可为空表 ⇒ 与从前完全一致，只有「离开」）
 */
public record NpcDialogueEntry(
        EntityType<?> entity,
        Trigger trigger,
        Optional<String> name,
        List<Page> pages,
        List<Reply> replies
) {

    /**
     * 触发方式 —— <b>现在只决定"手持物品时要不要也开对话"，与任何原版交互无关</b>。
     * <p>
     * ⚠️ 2026-10-13 起，{@code NpcDialogueHandler} 对**本模组所有 NPC** 一律取消原版右键交互
     * （见 {@code docs/NPC系统总设计.md} §12.8）⇒ 本枚举原先的理由
     * （「缺省 EMPTY_HAND 是为了让『手持铁锭右键铁傀儡 = 回血』那类原版交互不被吃掉」、
     * 「代价是那类交互会被抢走 —— 逐实体的显式选择」）**已不成立**：
     * 原版交互在本模组的 NPC 上**永远**不会发生，与 trigger 取什么值无关。
     * <p>
     * 于是它只剩一个纯 UX 选择：
     * <ul>
     *   <li>{@link #EMPTY_HAND}（缺省）= 必须**空手**才能对话；</li>
     *   <li>{@link #ANY} = 手持任意物品也能对话（例如玩家手里正拿着任务道具）。</li>
     * </ul>
     * 有意不提供"潜行豁免"之类的隐式规则（用户裁定）：规则越少越不容易踩坑。
     */
    public enum Trigger {
        /** 仅空手时触发（缺省）。 */
        EMPTY_HAND,
        /** 手持任意物品也触发。 */
        ANY
    }

    /**
     * 一页对话。
     *
     * @param text  文本的翻译键；值内可用 {@code \n} 分行，可用 {@code §} 颜色代码
     * @param sound 预留的声音事件 ID（可选）。<b>当前版本只解析不播放</b>，
     *              用于将来接入配音：schema 先定型，实装时只需加一行播放调用
     */
    public record Page(String text, Optional<ResourceLocation> sound) {
        public static final Codec<Page> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("text").forGetter(Page::text),
                ResourceLocation.CODEC.optionalFieldOf("sound").forGetter(Page::sound)
        ).apply(instance, Page::new));

        /**
         * 声音字段的线格式。
         * <p>
         * <b>刻意不用 {@link ResourceLocation#STREAM_CODEC}</b>：它是
         * {@code STRING_UTF8.map(ResourceLocation::parse, …)}，而 {@code parse} 对畸形输入会**抛**，
         * 解码期抛异常会中止连接（不是丢一个包）。{@link ResourceLocation#tryParse} 则返回
         * {@code null} 而**不抛**，换成它之后"线格式全函数"这条不变量才真正成立。
         * <p>
         * 实践中畸形值不可能出现（唯一的生产者是我们自己的服务端，而它读的是非抛的 JSON codec），
         * 这里纯属防御 —— 但正是因为"线载荷永不抛"是 {@link NpcDialogueOpenPayload}
         * 整个形状的设计依据，这条不变量必须是**真的**，不能只是听起来对。
         */
        private static final StreamCodec<ByteBuf, Optional<ResourceLocation>> SOUND_STREAM_CODEC =
                ByteBufCodecs.STRING_UTF8.map(
                        s -> Optional.ofNullable(ResourceLocation.tryParse(s)),
                        o -> o.map(ResourceLocation::toString).orElse(""));

        /**
         * 线格式（网络下发用），与 {@link #CODEC} 语义一致、只是载体不同。
         * <p>
         * 本 codec 是**全函数**：两个字段都能无条件解出，没有任何会抛的分支。
         * 这是刻意的 —— {@code StreamCodec} 解码失败**无法优雅降级**（NeoForge 会中止连接），
         * 所以线载荷里不能出现"可能查不到/可能抛"的东西。详见
         * {@link NpcDialogueOpenPayload} 的类注释。
         */
        public static final StreamCodec<ByteBuf, Page> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Page::text,
                SOUND_STREAM_CODEC, Page::sound,
                Page::new);
    }

    /**
     * 一条「回复」选项 —— NPC 对话播放完毕后出现在「离开」**上方**，点击后进入 ChatBox 的某段对话。
     * <p>
     * <b>这是本模组对话系统与 ChatBox 的唯一数据耦合点。</b>{@code chatbox} + {@code group} + {@code index}
     * 指向 {@code data/<ns>/chatbox/dialogues/} 里的一段对话；能否真的打开由服务端在点击时预检
     * （ChatBox 那侧几乎没有服务端失败信号：服务端 util 无校验无日志 {@code ChatBoxCommandUtil.java:65-69}，
     * 客户端只在"组缺失或为空"时打一条 WARN {@code ChatBoxUtil.java:143-154}）。设计见
     * {@code docs/plans/2026-09-29-npc-dialogue-chatbox-bridge-design.md}。
     * <p>
     * <b>为什么 {@code index} 是 {@link Optional} 而不是 {@code int} 缺省 0</b>：ChatBox 那侧的页序号
     * <b>绝不可为 null</b> —— 它会被编码成字符串 {@code "null"}，让客户端 {@code Integer.parseInt} 抛异常。
     * 用 {@code Optional} 把"未填写"与"填了 0"分开表达，缺省在**我们这一侧**就折成 0，
     * 这样那条约束在类型层面就不可违反。
     * <p>
     * <b>标签文本与 {@code pages} 一样是翻译键</b>；而页序与目标**不会发给客户端** ——
     * 客户端点击后只回传"实体网络 id + 回复下标"，目标由服务端用自己的表解析
     * （客户端因此无法让服务端播放任意对话；见设计的 D1）。
     *
     * <p>
     * <b>两个进度字段是这个回复的"阶段闸门"</b>（都可省略；省略 = 无该约束）：
     * <ul>
     *   <li>{@code start_advancement} —— 玩家**已完成**它时，这条回复才有资格显示；</li>
     *   <li>{@code end_advancement} —— 玩家一旦完成它，这条回复**永久不再显示**（结束优先于开始）。</li>
     * </ul>
     * 完整规则、以及"未知进度 id 一律视为不可见"（fail-closed）的取舍见 {@link NpcDialogueStage}。
     * <b>本模组不发放、也不撤销进度</b>（只查询完成状态）：结束进度由 ChatBox 那段对话**最后一页的
     * 「好的」选项在点击时**发放 —— 见 {@code data/beloong/chatbox/dialogues/mo.json} 的
     * {@code options[0].click}（**不是**"文字播完时"：页级 {@code renderEvents} 收不到 {@code ON_END}）。
     *
     * <p>
     * <b>{@code stop_emote}（可选，缺省 {@code false} = 不清）</b>：点这条回复时**停掉该 NPC 当前的表情动画**。
     * 用在"NPC 正坐着/站着摆姿势，玩家一开口就该收起来"这类场合。缺省不清是刻意的 ——
     * 大多数回复不该打断 NPC 的姿态，尤其是路线终点用 {@code end_emote} 播出来的那个姿势。
     * 只在被对话的实体确实是 {@link NpcEntity} 时生效（对话表按实体类型挂，可以是任意实体类型）。
     *
     * <p>
     * <b>每条回复恰好声明一种动作</b>：要么打开 ChatBox 对话（{@code chatbox} + {@code group}），
     * 要么打开商店（{@code open_shop}）。两者同时出现、或都没有、或给商店回复配
     * {@code group}/{@code index}，都会在加载期被拒（文件级隔离）。
     *
     * @param text             标签的翻译键
     * @param chatbox          ChatBox 对话文件的 ResourceLocation（如 {@code beloong:mo}；与 open_shop 二选一）
     * @param group            该文件里的组名（chatbox 必填，如 {@code start}）
     * @param index            页序号（0 基；缺省 0，仅 chatbox 有效）
     * @param startAdvancement 开始进度（缺省无约束）
     * @param endAdvancement   结束进度（缺省无约束）
     * @param openShop         服务端商店 ID（如 {@code beloong}；与 chatbox 二选一）
     * @param stopEmote        点击时是否停掉该 NPC 的表情动画（缺省 false = 不清）
     */
    /**
     * 商店 ID 的加载期规范化（与整条回复的 {@link #validate} 同属"坏数据在加载期拒绝"）。
     *
     * <p>规则与上游 {@code ShopHelper.normalizeShopLocation} 对齐后更严格：不带 {@code .shop} 后缀、
     * 不接受绝对路径 / {@code .} / {@code ..} 段 / 反斜杠 / 冒号 —— 这些只可能是手写错误，
     * 静默放过就会在点击时变成"商店不存在"，难以排查。
     */
    static String parseShopId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("open_shop must not be blank");
        }
        String id;
        try {
            id = ShopHelper.normalizeShopLocation(raw);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("open_shop is not a valid shop id: " + raw);
        }
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("open_shop is not a valid shop id: " + raw);
        }
        if (id.toLowerCase(Locale.ROOT).endsWith(".shop")) {
            throw new IllegalArgumentException("open_shop must not include the .shop suffix: " + raw);
        }
        if (id.indexOf('\\') >= 0 || id.indexOf(':') >= 0 || id.startsWith("/")) {
            throw new IllegalArgumentException("open_shop must be a relative shop id: " + raw);
        }
        for (String segment : id.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new IllegalArgumentException("open_shop must not contain empty, '.' or '..' segments: " + raw);
            }
        }
        return id;
    }

    private static final Codec<String> SHOP_ID_CODEC = Codec.STRING.comapFlatMap(
            raw -> {
                try {
                    return DataResult.success(parseShopId(raw));
                } catch (IllegalArgumentException e) {
                    return DataResult.error(e::getMessage);
                }
            },
            Function.identity());

    public record Reply(String text, Optional<ResourceLocation> chatbox, Optional<String> group,
                        Optional<Integer> index,
                        Optional<ResourceLocation> startAdvancement,
                        Optional<ResourceLocation> endAdvancement,
                        Optional<String> openShop,
                        boolean stopEmote) {
        public static final Codec<Reply> CODEC = RecordCodecBuilder.<Reply>create(instance -> instance.group(
                Codec.STRING.fieldOf("text").forGetter(Reply::text),
                ResourceLocation.CODEC.optionalFieldOf("chatbox").forGetter(Reply::chatbox),
                Codec.STRING.optionalFieldOf("group").forGetter(Reply::group),
                Codec.INT.optionalFieldOf("index").forGetter(Reply::index),
                ResourceLocation.CODEC.optionalFieldOf("start_advancement").forGetter(Reply::startAdvancement),
                ResourceLocation.CODEC.optionalFieldOf("end_advancement").forGetter(Reply::endAdvancement),
                SHOP_ID_CODEC.optionalFieldOf("open_shop").forGetter(Reply::openShop),
                // 可选：缺省 false = 不清表情（与 arrival_radius 同款的"带默认值的 optionalFieldOf"）
                Codec.BOOL.optionalFieldOf("stop_emote", false).forGetter(Reply::stopEmote)
        ).apply(instance, Reply::new)).validate(Reply::validate);

        /** 恰好一种动作；ChatBox 必须有非空 group，商店回复不得混入 group/index。 */
        private static DataResult<Reply> validate(Reply reply) {
            boolean chatbox = reply.chatbox().isPresent();
            boolean shop = reply.openShop().isPresent();
            if (chatbox == shop) {
                return DataResult.error(() -> chatbox
                        ? "reply: chatbox and open_shop are mutually exclusive"
                        : "reply: must declare either chatbox or open_shop");
            }
            if (chatbox) {
                if (reply.group().isEmpty() || reply.group().get().isBlank()) {
                    return DataResult.error(() -> "reply: chatbox requires a non-empty group");
                }
            } else if (reply.group().isPresent() || reply.index().isPresent()) {
                return DataResult.error(() -> "reply: open_shop cannot be combined with group or index");
            }
            if (shop && reply.openShop().get().isBlank()) {
                return DataResult.error(() -> "reply: open_shop must not be blank");
            }
            if (reply.index().isPresent() && reply.index().get() < 0) {
                return DataResult.error(() -> "reply: index must be >= 0");
            }
            return DataResult.success(reply);
        }
    }

    /**
     * 实体类型编解码。
     * <p>
     * 用 {@code flatXmap}（**双向**都可失败）而 {@code comapFlatMap}（只有解码可失败）
     * 或 {@code xmap}（都不可失败）：未知实体类型必须变成 {@link DataResult#error}，
     * 由加载器把**这一个文件**隔离掉；若在 {@code xmap} 里抛异常，异常会穿透 codec 框架，
     * 变成整个数据包重载失败。与 {@code StructureEffectEntry:21-25} 同款做法。
     * <p>
     * 两个方向都写成**显式签名的方法**而不是内联 lambda：{@code flatXmap} 的通配符签名
     * 会让内联 lambda 的类型推断失败。
     */
    private static final Codec<EntityType<?>> ENTITY_CODEC =
            ResourceLocation.CODEC.flatXmap(NpcDialogueEntry::decodeEntity, NpcDialogueEntry::encodeEntity);

    private static DataResult<EntityType<?>> decodeEntity(ResourceLocation location) {
        Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(location);
        if (type.isEmpty()) {
            return DataResult.error(() -> "Unknown entity type: " + location);
        }
        return DataResult.success(type.get());
    }

    /**
     * 反向（编码）。未注册的实体类型 {@code getKey} 返回 {@code null}，
     * 直接交给 codec 会得到 null / NPE —— 当前没有序列化路径，但 schema 将来会被
     * 校验工具或配置导出复用，显式报错比静默产出 null 好。
     */
    private static DataResult<ResourceLocation> encodeEntity(EntityType<?> entity) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entity);
        if (id == null) {
            return DataResult.error(() -> "Entity type is not registered: " + entity);
        }
        return DataResult.success(id);
    }

    /** 触发方式编解码：取值只有 {@code empty_hand} 与 {@code any}，未知取值报错而非静默回退。 */
    private static final Codec<Trigger> TRIGGER_CODEC = Codec.STRING.comapFlatMap(
            name -> switch (name) {
                case "empty_hand" -> DataResult.success(Trigger.EMPTY_HAND);
                case "any" -> DataResult.success(Trigger.ANY);
                default -> DataResult.error(() ->
                        "Unknown trigger: " + name + " (expected empty_hand|any)");
            },
            trigger -> trigger == Trigger.ANY ? "any" : "empty_hand");

    public static final Codec<NpcDialogueEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ENTITY_CODEC.fieldOf("entity").forGetter(NpcDialogueEntry::entity),
            TRIGGER_CODEC.optionalFieldOf("trigger", Trigger.EMPTY_HAND).forGetter(NpcDialogueEntry::trigger),
            Codec.STRING.optionalFieldOf("name").forGetter(NpcDialogueEntry::name),
            Codec.list(Page.CODEC).fieldOf("pages").forGetter(NpcDialogueEntry::pages),
            // 缺省空表 ⇒ 已有数据文件（都没有 replies 字段）的行为完全不变
            Codec.list(Reply.CODEC).optionalFieldOf("replies", List.of()).forGetter(NpcDialogueEntry::replies)
    ).apply(instance, NpcDialogueEntry::new));

    /** 供日志使用：本条绑定的实体 id。 */
    public ResourceLocation entityId() {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity);
    }
}
