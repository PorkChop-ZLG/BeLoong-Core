package com.zonlong.beloong.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.zonlong.beloong.Config;
import com.zonlong.beloong.dialogue.NpcDialogueEntry;
import com.zonlong.beloong.dialogue.NpcDialogueOpenPayload;
import com.zonlong.beloong.dialogue.NpcDialogueReplyPayload;
import com.zonlong.beloong.dialogue.NpcDialogueHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.locale.Language;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 原神式 NPC 对话屏。
 * <p>
 * 打字机、翻页和渲染在本地执行，选择回复或关闭时才通知服务端。
 * 内容经 {@link NpcDialogueOpenPayload} 一次性下发（入口见 {@link #open}）。
 * 界面不暂停世界，只有屏幕下方一段渐变压暗。
 * 因此{@link #renderBackground} 必须留空（见该方法说明）。
 * <p>
 * <b>交互状态机</b>（详见 {@code docs/plans/2026-09-20-npc-dialogue-design.md} §3.4）：
 * <pre>
 * TYPING(第 i 页, 已显示 n 字) --每 tick n += charsPerTick--&gt; 显示完 ⇒ WAIT_CLICK
 *        点击 ⇒ 本页立刻全显示 ⇒ WAIT_CLICK
 * WAIT_CLICK --点击且非末页--&gt; 第 i+1 页(TYPING, n=0)
 *            --点击且末页---&gt; SHOWING_OPTIONS（箭头隐藏、右侧弹出选项）
 * SHOWING_OPTIONS --点选项--&gt; 提交回复或关闭
 * 任意状态 --ESC--&gt; 关闭
 * </pre>
 * <p>
 * <b>全部布局常量集中在类顶部</b>：所有数值都是从参考图放大裁切量得的起始值，
 * 必然需要实机试玩微调 —— 调参只改这一处。
 */
@OnlyIn(Dist.CLIENT)
public class NpcDialogueScreen extends Screen {

    // ===================== 布局常量（试玩调参只改这里） =====================

    private int bodyTop() {
        return Math.min((int)(height*.86), height-24-lines.size()*(font.lineHeight+LINE_GAP));
    }

    private int nameY() {
        return bodyTop()-Math.max(20,(int)(height*.07));
    }
    /** 继续箭头纵坐标。 */
    private static final float ARROW_Y = 0.964F;
    /** 装饰线半宽（占屏宽）：全长 0.33 屏宽。 */
    private static final float RULE_HALF_WIDTH = 0.165F;

    /** 正文最大行宽（占屏宽）。 */
    private static final float TEXT_MAX_WIDTH = 0.80F;
    /** 行距：原版字高 + 2 像素。 */
    private static final int LINE_GAP = 2;

    /** 底部渐变：从 62% 屏高起，透明 → 深黑（alpha 0xE6）。 */
    private static final float GRADIENT_START = 0.62F;
    private static final int GRADIENT_TOP = 0x00000000;
    private static final int GRADIENT_BOTTOM = 0xE6000000;

    /** 金色（装饰线与箭头）。起始值取自参考图，待试玩调整。 */
    private static final int GOLD = 0xFFE8B84B;
    private static final int GOLD_BRIGHT = 0xFFFFD873;
    /** 名字与正文的基色：白色。名字的金色由语言文件里的 § 代码决定，代码不写死。 */
    private static final int WHITE = 0xFFFFFFFF;
    /** 继续箭头：菱形外框半径 / 内部三角尺寸。 */
    private static final int ARROW_RADIUS = 7;
    private static final int ARROW_TRI_WIDTH = 7;
    private static final int ARROW_TRI_HEIGHT = 4;

    /** 原版格式代码前缀（{@code §}）。 */
    private static final char SECTION_SIGN = '\u00a7';
    /**
     * 普通对话的默认「离开」。玩家先接话、剧本已提供明确拒绝选项时仅显示剧本回复。
     * <p>
     * 数据驱动的**回复**选项见 {@link NpcDialogueEntry#replies()}，它们排在「离开」**上方**。
     */
    private static final String LEAVE_KEY = "beloong.dialogue.option.leave";

    // ===================== 状态 =====================

    private enum State { TYPING, WAIT_CLICK, SHOWING_OPTIONS }

    private final Component speakerName;
    private final List<NpcDialogueEntry.Page> pages;
    /** 被右键实体的网络 id —— 点回复时原样回发，服务端据此找回实体与实体类型。 */
    private final int entityId;
    /**
     * 回复选项 —— **服务端已按阶段过滤好的可见项**，每项带它在数据 {@code replies[]} 里的原始下标。
     * 客户端不持有进度 id，也无法自行决定可见性（阶段闸门只在服务端；见 {@code NpcDialogueStage}）。
     */
    private final List<NpcDialogueOpenPayload.VisibleReply> replies;
    /** 选择回复与关闭都回传本次会话编号。 */
    private final int openId;
    private boolean replySubmitted;
    private record OptionPart(NpcDialogueOpenPayload.VisibleReply reply, Component label,
                              List<FormattedCharSequence> rows) {
        int height() { return Math.max(20,rows.size()*11+9); }
    }
    private int optionPage, optionPages;
    private int firstLine, nextLine;
    private List<String> wrapped = List.of();
    private int waitTicks, historyOffset;
    private boolean auto, historyOpen, pending;
    private DialogueHistory<Component,FormattedCharSequence> history = new DialogueHistory<>();
    private final java.util.function.BiFunction<Component,Integer,List<FormattedCharSequence>> splitHistory =
            (entry,available) -> font.split(entry,available);
    private int loggedPage = -1;

    private State state = State.TYPING;
    private int pageIndex;
    /** 当前页已显示的**可见字符数**（{@code §} 代码对不计入、也不被切断）。 */
    private int revealed;
    /** 当前页预排版后的各行原始文本（含 {@code §} 代码）。 */
    private List<String> lines = List.of();
    /** 当前页可见字符总数。 */
    private int visibleTotal;
    private int tickCount;

    public NpcDialogueScreen(Component speakerName, List<NpcDialogueEntry.Page> pages,
                             int entityId, List<NpcDialogueOpenPayload.VisibleReply> replies, int openId) {
        super(Component.empty());
        this.speakerName = speakerName;
        this.pages = pages;
        this.entityId = entityId;
        this.replies = replies;
        this.openId = openId;
    }

    /**
     * 「打开对话」的唯一入口 —— 由 {@code NpcDialogueOpenPayload} 的客户端处理器调用，
     * 把服务端发来的**最小事实**变成一个屏幕。
     * <p>
     * <b>名字回退链</b>：数据文件指定的翻译键 → 实体自身的显示名（实体在客户端存在时，
     * 含命名牌给的自定义名）→ 实体类型名（{@code EntityType#getDescriptionId()}，
     * 服务端随包发来的兜底键）。
     * <p>
     * 首版只有前两级，且隐含假设"实体一定在客户端存在"。现在内容由服务端下发，
     * 实体未必已同步到客户端，故补第三级 —— 不崩、不退屏，且实体在场时行为与首版一致
     * （命名牌自定义名仍然生效，首版 R6 语义未丢）。
     */
    @OnlyIn(Dist.CLIENT)
    public static void open(NpcDialogueOpenPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        // 只关闭指定的旧段落，迟到的撤销不能打断另一场对话。
        if (payload.pages().isEmpty() && !payload.startsWithReplies()) {
            if (minecraft.screen instanceof NpcDialogueScreen old && old.openId == payload.openId()) old.onClose();
            return;
        }
        // 发出请求后又开始施法时，按主动关闭处理，避免服务端会话占用交谈入口。
        if (minecraft.player != null && NpcDialogueHandler.rejectCasting(minecraft.player)) {
            PacketDistributor.sendToServer(new NpcDialogueReplyPayload(payload.entityId(),payload.openId(),Optional.empty()));
            if (minecraft.screen instanceof NpcDialogueScreen old && old.pending) old.onClose();
            return;
        }
        ScenePlayer.interrupt();
        if (payload.openId() < 0) NpcInteraction.dialogueOpened();
        Entity speaker = minecraft.level == null ? null : minecraft.level.getEntity(payload.entityId());

        // 显式写出 <Component>：translatable 返回 MutableComponent，与 getDisplayName /
        // translatable 的 Component 不同，不写见证会让 map/orElseGet 推断失败。
        Component name = payload.nameKey()
                .<Component>map(key -> "$player".equals(key) && minecraft.player != null
                        ? minecraft.player.getDisplayName() : Component.translatable(key))
                .orElseGet(() -> speaker != null
                        ? speaker.getDisplayName()
                        : Component.translatable(payload.fallbackNameKey()));

        var next = new NpcDialogueScreen(name,payload.pages(),payload.entityId(),payload.replies(),payload.openId());
        if (minecraft.screen instanceof NpcDialogueScreen old && old.pending && old.entityId == payload.entityId()) {
            next.history = old.history;
            next.auto = old.auto;
        }
        minecraft.setScreen(next);
    }

    // ===================== 生命周期 =====================

    @Override
    protected void init() {
        history.invalidate();
        if (pages.isEmpty()) {
            showOptions();
            return;
        }
        boolean choosing = state == State.SHOWING_OPTIONS;
        loadPage();
        if (choosing) {
            firstLine = Math.max(0,wrapped.size()-bodyRows());
            layoutBody();
            revealed = visibleTotal;
            showOptions();
        }
    }

    private int bodyRows() {
        return Math.max(1,(height/3-18)/(font.lineHeight+LINE_GAP));
    }

    private void layoutBody() {
        firstLine = Math.clamp(firstLine,0,Math.max(0,wrapped.size()-1));
        nextLine = Math.min(wrapped.size(),firstLine+bodyRows());
        lines = wrapped.subList(firstLine,nextLine);
        visibleTotal = lines.stream().mapToInt(NpcDialogueScreen::countVisible).sum();
        revealed = 0;
        state = State.TYPING;
    }

    /** 仅供当前客户端的角色表情读取，换页、提交或退出即失效。 */
    public static int lineTicks(int actorId, String textKey) {
        if (!(Minecraft.getInstance().screen instanceof NpcDialogueScreen screen)
                || screen.entityId != actorId || screen.replySubmitted || screen.pageIndex >= screen.pages.size()
                || !textKey.equals(screen.pages.get(screen.pageIndex).text())) return 0;
        return screen.tickCount;
    }

    private void nextPage() {
        if (nextLine >= wrapped.size() && pageIndex + 1 == pages.size() && isNaturalEnd()) {
            onReply(replies.getFirst());
            return;
        }
        if (nextLine < wrapped.size()) {
            firstLine = nextLine;
            layoutBody();
        } else {
            firstLine = 0;
            pageIndex++;
            loadPage();
        }
    }

    /** 载入当前页：取翻译 → 按 {@code \n} 分段 → 按宽度预排版 → 归零揭示进度。 */
    private void loadPage() {
        String raw = Component.translatable(this.pages.get(this.pageIndex).text()).getString();
        if (loggedPage != pageIndex) {
            history.append(Component.empty().append(speakerName).append("  §r")
                    .append(Component.translatable(pages.get(pageIndex).text())));
            loggedPage = pageIndex;
        }
        wrapped = wrap(raw,(int)(width*TEXT_MAX_WIDTH));
        layoutBody();
    }

    @Override
    public void tick() {
        this.tickCount++;
        if (pending) {
            if (++waitTicks > 80) onClose();
            return;
        }
        if (historyOpen) return;
        if (state == State.WAIT_CLICK && auto && ++waitTicks >= Math.max(36,visibleTotal)) {
            nextPage();
        }

        if (this.state == State.TYPING) {
            this.revealed += Config.NpcDialogue.charsPerTick.get();
            if (this.revealed >= this.visibleTotal) {
                this.revealed = this.visibleTotal;
                advanceOrFinish();
            }
        } else if (this.state == State.SHOWING_OPTIONS) {
            for (var child : this.children()) {
                if (child instanceof NpcDialogueOptionButton button) {
                    button.tickHover();
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (pending) return true;
        if (historyOpen) {
            historyOpen = false;
            return true;
        }
        if (mouseY < 23 && mouseX < 155) {
            if (mouseX < 77) auto = !auto;
            else historyOpen = true;
            return true;
        }
        switch (this.state) {
            case TYPING -> {
                // 打字中点击 ⇒ 本页立刻显示完，随后与"自然播放完"走同一条分支
                this.revealed = this.visibleTotal;
                advanceOrFinish();
                return true;
            }
            case WAIT_CLICK -> {
                // 只有中间页会进入这里（最后一页在 advanceOrFinish 里直接弹选项）
                nextPage();
                return true;
            }
            case SHOWING_OPTIONS -> {
                // 选项出现后必须做出选择；点空白处不关闭（避免误触打断选择）
                return super.mouseClicked(mouseX, mouseY, button);
            }
        }
        return true;
    }

    /**
     * 当前页显示完之后的分支：<b>中间页</b>等待点击继续（显示"继续箭头"），
     * <b>最后一页直接弹出选项</b>。
     * <p>
     * 最后一页不要求玩家多点一下 —— 实机反馈：文字播完还要再点一次才出选项是多余的。
     * 因此底部的继续箭头只会出现在中间页。
     */
    private boolean isNaturalEnd() {
        return openId < 0 && replies.size() == 1 && "advance".equals(replies.getFirst().icon());
    }

    private void advanceOrFinish() {
        waitTicks = 0;
        if (isNaturalEnd() || nextLine < wrapped.size() || pageIndex + 1 < pages.size()) {
            this.state = State.WAIT_CLICK;
        } else {
            showOptions();
        }
    }

    /**
     * 按剧本顺序从上向下排列，离开固定在最下方。
     * <p>
     * 选项**固定长度、左缘对齐**（与参考图一致）；回复的标签来自服务端下发的翻译键。
     */
    private void showOptions() {
        clearWidgets();
        state = State.SHOWING_OPTIONS;
        int w = Math.min(width-24,Math.max(144,(int)(width*.345f)));
        int x = width-w-2;
        int bottom = nameY()-7;
        if (!pages.isEmpty() && replies.stream().noneMatch(r -> "decline".equals(r.icon()))) {
            addRenderableWidget(new NpcDialogueOptionButton(x,bottom-20,w,20,Component.translatable(LEAVE_KEY),
                    "leave",false,this::onClose));
            bottom -= 25;
        }
        int available = Math.max(20,bottom-26);
        int rowsPerPart = Math.max(1,(available-9)/11);
        var groups = new ArrayList<List<OptionPart>>();
        List<OptionPart> group = new ArrayList<>();
        int used = 0;
        for (var reply : replies) {
            var label = Component.translatable(reply.text());
            var rows = font.split(label,w-34);
            if (rows.isEmpty()) rows = List.of(FormattedCharSequence.EMPTY);
            for (int row = 0; row < rows.size(); row += rowsPerPart) {
                var part = new OptionPart(reply,label,rows.subList(row,Math.min(rows.size(),row+rowsPerPart)));
                if (!group.isEmpty() && used + part.height() > available) {
                    groups.add(group);
                    group = new ArrayList<>();
                    used = 0;
                }
                group.add(part);
                used += part.height()+5;
            }
        }
        groups.add(group);
        optionPages = groups.size();
        optionPage = Math.clamp(optionPage,0,optionPages-1);
        group = groups.get(optionPage);
        int y = bottom - group.stream().mapToInt(part -> part.height()+5).sum()+5;
        for (var part : group) {
            var reply = part.reply;
            String icon = "decline".equals(reply.icon()) ? "leave" : reply.icon();
            var button = new NpcDialogueOptionButton(x,y,w,part.height(),part.label,icon,reply.read(),
                    () -> onReply(reply));
            button.rows(part.rows);
            addRenderableWidget(button);
            y += part.height()+5;
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 72 || historyOpen && key == 256) {
            historyOpen = !historyOpen;
            historyOffset = 0;
            return true;
        }
        if (historyOpen || pending) return true;
        if (key == 65) { auto = !auto; return true; }
        if (key == 32 || key == 257 || key == 335) {
            if (state != State.SHOWING_OPTIONS) return mouseClicked(0,30,0);
            if (getFocused() instanceof NpcDialogueOptionButton button) {
                button.onClick(0,0);
                return true;
            }
            if (pages.isEmpty() && replies.size() == 1) {
                onReply(replies.getFirst());
                return true;
            }
        }
        return super.keyPressed(key,scan,modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (historyOpen) {
            historyOffset = Math.max(0,historyOffset+(scrollY>0 ? 2 : -2));
            return true;
        }
        if (state != State.SHOWING_OPTIONS || pending) return false;
        if (scrollY > 0 && optionPage > 0) optionPage--;
        else if (scrollY < 0 && optionPage+1 < optionPages) optionPage++;
        else return false;
        showOptions();
        return true;
    }

    private void onReply(NpcDialogueOpenPayload.VisibleReply reply) {
        if (replySubmitted || minecraft == null || minecraft.getConnection() == null) return;
        replySubmitted = true;
        pending = reply.continues();
        waitTicks = 0;
        if (!"advance".equals(reply.icon())) history.append(Component.literal("› ").append(Component.translatable(reply.text())));
        if (!pending) minecraft.setScreen(null);
        PacketDistributor.sendToServer(new NpcDialogueReplyPayload(entityId,openId,Optional.of(reply.dataIndex())));
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(null);
        }
    }

    @Override
    public void removed() {
        super.removed();
        // Esc、离开和被其他界面替换都经过这里。断线时由服务端清理会话。
        ClientPacketListener listener = this.minecraft == null ? null : this.minecraft.getConnection();
        if (!this.replySubmitted && listener != null && listener.getConnection().isConnected()) {
            PacketDistributor.sendToServer(new NpcDialogueReplyPayload(this.entityId, this.openId, Optional.empty()));
        }
    }

    /**
     * 故意留空。
     * <p>
     * 原版 {@code Screen#renderBackground} 会调用 {@code renderBlurredBackground}
     * （把整个世界糊掉）与 {@code renderMenuBackground}（再盖一层暗底贴图）。
     * 本功能要的是"世界清晰可见、只有底部一段渐变压暗"，两者直接冲突。
     * 见设计文档 §8.2 / 决策 D13 —— 这里漏了覆写，症状会是"整个画面糊掉"，
     * 而调渐变参数怎么调都不对。
     */
    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // no-op
    }

    /** 用户裁定：不暂停，保持沉浸感（设计 D14）。 */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ===================== 渲染 =====================

    /**
     * 绘制顺序：底部渐变 → 名字 → 装饰线 → 正文 → 箭头 → **子控件（选项）最后**。
     * <p>
     * 选项必须最后画：它与底部渐变在纵向上有重叠（最下一颗按钮底边 0.787 屏高，
     * 渐变从 0.62 屏高开始 —— 即 {@link #GRADIENT_START}），若先画按钮就会被渐变压暗。
     */
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        if (historyOpen) {
            guiGraphics.fill(0,0,width,height,0xe0141924);
            var log = history.rows(Math.max(1,width-56),Language.getInstance(),splitHistory);
            int rows = Math.max(1,(height-48)/14);
            historyOffset = Math.clamp(historyOffset,0,Math.max(0,log.size()-rows));
            int end = log.size()-historyOffset;
            int first = Math.max(0,end-rows);
            guiGraphics.drawString(font,Component.translatable("beloong.npc.history"),26,12,GOLD);
            for (int i=first;i<end;i++) guiGraphics.drawString(font,log.get(i),26,32+(i-first)*14,WHITE);
            return;
        }
        guiGraphics.drawString(font,Component.translatable("beloong.npc.auto"),10,9,auto ? GOLD : WHITE);
        guiGraphics.drawString(font,Component.translatable("beloong.npc.history"),79,9,WHITE);
        if (state == State.SHOWING_OPTIONS && optionPages > 1)
            guiGraphics.drawString(font,"↕ "+(optionPage+1)+" / "+optionPages,width-68,10,GOLD);
        renderBottomGradient(guiGraphics);
        if (!pages.isEmpty()) {
            renderSpeakerName(guiGraphics);
            renderRule(guiGraphics);
            renderBody(guiGraphics);
            renderArrow(guiGraphics);
        }
        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private void renderBottomGradient(GuiGraphics guiGraphics) {
        int top = Math.min(nameY()-25,(int)(height*GRADIENT_START));
        guiGraphics.fillGradient(0, top, this.width, this.height, GRADIENT_TOP, GRADIENT_BOTTOM);
    }

    /**
     * 说话人名字：居中、以屏幕中轴为缩放中心。
     * <p>
     * 颜色**不写死**：语言文件里的 {@code §} 代码决定实际颜色（示例给 {@code §6} 金色），
     * 这里传白色基色只是兜底 —— 原版渲染链会在遇到 {@code §} 时覆盖它。
     */
    private void renderSpeakerName(GuiGraphics guiGraphics) {
        float scale = Config.NpcDialogue.nameScale.get().floatValue();
        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(this.width / 2.0F,
                (float)nameY() - this.font.lineHeight * scale / 2.0F, 0.0F);
        pose.scale(scale, scale, 1.0F);
        guiGraphics.drawCenteredString(this.font, Component.literal(this.speakerName.getString().replaceFirst("^§[0-9a-f]","")), 0, 0, GOLD_BRIGHT);
        pose.popPose();
    }

    /** 装饰线：名字与正文之间的一条横贯金线，两端各一个小菱形端饰。 */
    private void renderRule(GuiGraphics guiGraphics) {
        int y = nameY()+Math.max(10,height/32);
        int centerX = this.width / 2;
        int half = (int) (this.width * RULE_HALF_WIDTH);
        guiGraphics.fill(centerX - half, y, centerX + half, y + 1, GOLD);
        fillDiamond(guiGraphics, centerX - half, y, 3, GOLD);
        fillDiamond(guiGraphics, centerX + half, y, 3, GOLD);
    }

    /**
     * 正文：居中，逐字揭示。
     * <p>
     * 揭示按**可见字符**推进，因此必须用预排版好的 {@link #lines}（按行取前缀），
     * 而不是每帧重新按宽度切 —— 后者会让换行位置在打字过程中跳动。
     */
    private void renderBody(GuiGraphics guiGraphics) {
        int lineHeight = this.font.lineHeight + LINE_GAP;
        int y = bodyTop();
        int remaining = this.revealed;

        for (String line : this.lines) {
            if (remaining <= 0) {
                break;
            }
            int visible = countVisible(line);
            String shown = remaining >= visible ? line : prefixByVisibleChars(line, remaining);
            guiGraphics.drawCenteredString(this.font, Component.literal(shown), this.width / 2, y, WHITE);
            y += lineHeight;
            remaining -= visible;
        }
    }

    /** 继续箭头：菱形外框 + 内部向下的亮金三角，轻微上下浮动。仅"等待点击"时显示。 */
    private void renderArrow(GuiGraphics guiGraphics) {
        if (this.state != State.WAIT_CLICK) {
            return;
        }
        int centerX = this.width / 2;
        int centerY = (int) (this.height * ARROW_Y)
                + (int) Math.round(Math.sin(this.tickCount * 0.15) * 2.0);
        fillDiamondOutline(guiGraphics, centerX, centerY, ARROW_RADIUS, 1, GOLD);
        fillTriangleDown(guiGraphics, centerX, centerY - 2, ARROW_TRI_WIDTH, ARROW_TRI_HEIGHT, GOLD_BRIGHT);
    }

    // ===================== 文本工具 =====================

    /**
     * 按可用宽度贪心换行，返回**原始字符串**（保留 {@code §} 代码）。
     * <p>
     * 先按 {@code \n} 分段，再逐"原子单元"累加测宽：{@code §} 与其后一个字符作为一个整体，
     * 既不计入宽度也不允许被拆开。
     */
    private List<String> wrap(String raw, int maxWidth) {
        List<String> out = new ArrayList<>();
        for (String paragraph : raw.split("\n", -1)) {
            StringBuilder current = new StringBuilder();
            for (int i = 0; i < paragraph.length(); ) {
                String unit;
                if (paragraph.charAt(i) == SECTION_SIGN && i + 1 < paragraph.length()) {
                    unit = paragraph.substring(i, i + 2);
                    i += 2;
                } else {
                    unit = String.valueOf(paragraph.charAt(i));
                    i++;
                }
                boolean isCode = unit.charAt(0) == SECTION_SIGN;
                if (!isCode && current.length() > 0
                        && this.font.width(Component.literal(current + unit)) > maxWidth) {
                    out.add(current.toString());
                    current.setLength(0);
                }
                current.append(unit);
            }
            out.add(current.toString());
        }
        return out;
    }

    /** 统计可见字符数（{@code §} 代码对不计入）。 */
    private static int countVisible(String raw) {
        int visible = 0;
        for (int i = 0; i < raw.length(); ) {
            if (raw.charAt(i) == SECTION_SIGN && i + 1 < raw.length()) {
                i += 2;
            } else {
                i++;
                visible++;
            }
        }
        return visible;
    }

    /**
     * 取前 {@code n} 个**可见字符**。
     * <p>
     * {@code §} 代码对整对复制、不计入 n，因此切点永远不会把代码切开
     * （否则会短暂渲染出裸的 {@code §c} 或串色）。
     */
    private static String prefixByVisibleChars(String raw, int n) {
        StringBuilder out = new StringBuilder();
        int shown = 0;
        for (int i = 0; i < raw.length() && shown < n; ) {
            char c = raw.charAt(i);
            if (c == SECTION_SIGN && i + 1 < raw.length()) {
                out.append(c).append(raw.charAt(i + 1));
                i += 2;
            } else {
                out.append(c);
                i++;
                shown++;
            }
        }
        return out.toString();
    }

    // ===================== 图形工具（逐行 fill 手绘，不引入贴图） =====================

    /** 实心菱形。 */
    private static void fillDiamond(GuiGraphics guiGraphics, int centerX, int centerY, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = radius - Math.abs(dy);
            guiGraphics.fill(centerX - half, centerY + dy, centerX + half + 1, centerY + dy + 1, color);
        }
    }

    /** 空心菱形（只画左右两侧的边）。 */
    private static void fillDiamondOutline(GuiGraphics guiGraphics, int centerX, int centerY,
                                           int radius, int thickness, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = radius - Math.abs(dy);
            if (half <= thickness) {
                guiGraphics.fill(centerX - half, centerY + dy, centerX + half + 1, centerY + dy + 1, color);
            } else {
                guiGraphics.fill(centerX - half, centerY + dy, centerX - half + thickness, centerY + dy + 1, color);
                guiGraphics.fill(centerX + half - thickness + 1, centerY + dy, centerX + half + 1, centerY + dy + 1, color);
            }
        }
    }

    /** 向下的实心三角。 */
    private static void fillTriangleDown(GuiGraphics guiGraphics, int centerX, int top,
                                         int width, int height, int color) {
        for (int row = 0; row < height; row++) {
            int half = (width / 2) * (height - row) / height;
            guiGraphics.fill(centerX - half, top + row, centerX + half + 1, top + row + 1, color);
        }
    }
}
