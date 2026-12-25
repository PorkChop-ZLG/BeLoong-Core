package com.zonlong.beloong.client;

import com.zhenshiz.chatbox.client.screen.ChatBoxScreen;
import com.zhenshiz.chatbox.client.screen.HistoricalDialogueScreen;
import com.zhenshiz.chatbox.component.DialogBox;
import com.zhenshiz.chatbox.component.data.Attachment;
import com.zhenshiz.chatbox.component.data.ComponentEvent;
import com.zhenshiz.chatbox.data.ChatBoxTheme;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.utils.chatbox.SoundUtil;
import com.zonlong.beloong.compat.chatbox.SceneScript;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/**
 * ChatBox 原生屏幕的私有播放模式。公共 skipDialogues 会发 SKIP_CHAT_C2S，
 * 导致 ChatBoxServerEvents 将队长翻页同步给队员。只有页切换改走个人协议。
 */
final class StorySceneScreen extends ChatBoxScreen {
    private static final int FADE_MS = 560;
    private static final int ACTOR_REVEAL_MS = 240;
    private static final String ACTOR_PREFIX = "actor_";
    private final SceneScript script;
    private final ChatBoxTheme theme;
    private final boolean fadeFromBlack;
    private final HistoricalDialogueScreen log = new HistoricalDialogueScreen() {
        @Override public boolean isPauseScreen() { return false; }
        @Override public void onClose() { Minecraft.getInstance().setScreen(StorySceneScreen.this); }
        @Override public boolean mouseClicked(double x, double y, int button) {
            if (button == 0) return true; // 只读，不跳回公共剧本。
            return super.mouseClicked(x,y,button);
        }
    };
    private SceneScript.Page page = SceneScript.START;
    private int sequence;
    private long entered, leaving, actorEntered, interruptAt;
    private boolean finished;
    private int finalChoice = SceneScript.NEXT;

    StorySceneScreen(SceneScript script, boolean fadeFromBlack) {
        this.fadeFromBlack = fadeFromBlack;
        this.script = script;
        theme = ChatBoxUtil.themeMap.get(ResourceLocation.parse(script.data().theme));
        isEsc = isPause = isHistoricalSkip = false;
        setAnimationFPS(script.data().animationFPS);
        setDialogBox(theme.dialogBox.setDialogBoxTheme(new DialogBox()));
        setFunctionalButtons(ChatBoxTheme.setButtonTheme(theme.functionalButton));
    }

    boolean owns(Screen other) { return other == this || other == log; }
    boolean showsActor(String themeId) {
        return actorEntered != 0 && themeId.equals(script.data().theme);
    }
    int sequence() { return sequence; }
    void release() {
        playBgm("");
        SoundUtil.stopSound(voice);
        log.historicalDialogue.clearHistory();
    }

    // 打字机、@Options、功能按钮通过 ChatBox 的当前屏幕访问组件。只在调用栈内
    // 绑定，退出即还原，避免覆盖第三方剧本、编辑器和全局主题。
    private <T> T scoped(Supplier<T> body, T fallback) {
        var previous = ChatBoxUtil.chatBoxScreen;
        var history = ChatBoxUtil.historicalDialogue;
        var skin = ChatBoxUtil.chatBoxTheme;
        boolean screenMode = ChatBoxUtil.isScreen;
        try {
            ChatBoxUtil.chatBoxScreen = this;
            ChatBoxUtil.historicalDialogue = log;
            ChatBoxUtil.chatBoxTheme = theme;
            ChatBoxUtil.isScreen = true;
            return body.get();
        } catch (RuntimeException ex) {
            ScenePlayer.failed(ex);
            return fallback;
        } finally {
            ChatBoxUtil.chatBoxScreen = previous;
            ChatBoxUtil.historicalDialogue = history;
            ChatBoxUtil.chatBoxTheme = skin;
            ChatBoxUtil.isScreen = screenMode;
        }
    }

    void start() {
        entered = Util.getMillis();
        scoped(() -> { showPage(); return true; },false);
    }

    private void showPage() {
        var d = script.at(page);
        ScenePlayer.onPage(page);
        dialogBox.setNameAndText(d.dialogBox.name == null ? new com.google.gson.JsonPrimitive("") : d.dialogBox.name,
                d.dialogBox.text);
        // 由原生附件机制把姓名牌绘在面板与文字之间，旁白没有空牌。
        dialogBox.setAttachments(dialogBox.name.isEmpty() || theme.dialogBox.attachment == null
                ? new Attachment[0] : theme.dialogBox.attachment);
        setPortrait(d.setPortraitDialogues(portraits));
        // 只有从无人物页进入角色页时才淡入，换表情、快进和重开回顾不重播。
        if (portraits.stream().noneMatch(p -> p.getId().startsWith(ACTOR_PREFIX))) actorEntered = 0;
        else if (actorEntered == 0) actorEntered = Util.getMillis();
        setBackgroundImage(d.backgroundImage);
        setChatOptions(d.setChatOptionDialogues());
        for (int i=0; i<chatOptions.size(); i++) {
            var option = chatOptions.get(i);
            // 原生渲染先测鼠标再排列。第一帧也必须按实际行命中，防止底部连续点错。
            if (option.alignY == com.zhenshiz.chatbox.component.AbstractComponent.AlignY.BOTTOM)
                option.y = option.originY - (chatOptions.size()-1-i)*option.height;
            option.isLock = d.options.get(i).isLock;
            option.setIsLock(option.isLock);
            // 保留原生按钮点击判定和主题事件，仅替换这一页选项的公共 JUMP。
            int choice = i;
            option.getOrCreateEvents().getEvents().replaceAll(e -> {
                if (!"JUMP".equalsIgnoreCase(e.type)) return e;
                return new ComponentEvent() {
                    { trigger = ON_CLICK; }
                    @Override protected boolean execute() { advance(choice); return true; }
                };
            });
        }
        setAutoPlayTick(script.data().autoPlayTick).setStayTick(d.stayTick);
        playVoice(d.sound).playBgm(d.bgm);
        setEvents(d.renderEvents);
        if (choicesOnly()) {
            // The theme hides options until the native END event. Empty text never
            // reaches the typewriter callback, so finish this page explicitly.
            dialogBox.setAllOver(true);
            return;
        }
        log.addHistoricalInfo(script.id(),page.group(),page.index(),dialogBox.name,dialogBox.text);
    }

    private boolean choicesOnly() {
        return !chatOptions.isEmpty()
                && com.zhenshiz.chatbox.data.ChatBoxDialogues.getString(script.at(page).dialogBox.text).isBlank();
    }

    private boolean transitioning() {
        return leaving != 0 || Util.getMillis()-entered < FADE_MS;
    }

    private void advance(int choice) {
        if (transitioning() || interruptedPage() && interruptAt==0) return;
        var next = script.ending(page) != null ? SceneScript.FINISH : script.advance(page,choice);
        if (next == SceneScript.FINISH) {
            finalChoice = choice;
            leaving = Util.getMillis();
            fastForward = autoPlay = false;
            return;
        }
        page = next;
        ScenePlayer.send(choice);
        sequence++;
        showPage();
    }

    private boolean interruptedPage() {
        return script.id().toString().equals("beloong:prologue/soul_change") && script.ending(page)!=null;
    }

    @Override public void dialogBoxClick() {
        if (transitioning() || tick < stayTick) return;
        if (!dialogBox.isAllOver) super.dialogBoxClick();
        else if (!interruptedPage() && shouldGotoNext()) advance(SceneScript.NEXT);
    }

    @Override public void tick() {
        if (leaving != 0) {
            if (!finished && Util.getMillis()-leaving >= FADE_MS) {
                finished = true;
                ScenePlayer.send(finalChoice);
            }
        } else if (!transitioning()) {
            scoped(() -> { super.tick(); return true; },false);
            if (leaving==0 && interruptedPage() && dialogBox.isAllOver) {
                if (interruptAt==0) interruptAt=Util.getMillis()+500;
                if (Util.getMillis()>=interruptAt) advance(SceneScript.NEXT);
            }
        }
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        return transitioning() || scoped(() -> super.mouseClicked(x,y,button),true);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return transitioning() || scoped(() -> super.mouseScrolled(x,y,dx,dy),true);
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        // Esc 不退出，F3 不进入 ChatBox 编辑调试；Ctrl 仍由原生 tick 检测。
        return true;
    }

    @Override public void onClose() {}

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        scoped(() -> {
            long now = Util.getMillis();
            float f = Math.clamp((leaving == 0 ? now-entered : FADE_MS-(now-leaving))/(float)FADE_MS,0f,1f);
            float alpha = 100*f*f*(3-2*f);
            if (leaving!=0 && (interruptedPage() || script.id().toString().equals("beloong:prologue/evacuation")))
                graphics.fill(0,0,width,height,0xff000000);
            if (fadeFromBlack && leaving == 0 && alpha < 100)
                graphics.fill(0,0,width,height,Math.round(255*(1-alpha/100)) << 24);
            if (alpha < .1f) return true;
            float dy = 1.5f*(1-alpha/100);
            dialogBox.setOpacity(choicesOnly() ? 0 : alpha);
            dialogBox.y = theme.dialogBox.y == null ? dy : theme.dialogBox.y+dy;
            // 姓名与选项以基准线居中。图标的宽高都以屏高为基准。
            float halfLine = font.lineHeight * 50f / height;
            dialogBox.nameY = theme.dialogBox.nameY - halfLine;
            for (var p : portraits) {
                var source = theme.portrait.get(p.getId());
                if (source == null) continue;
                switch (p.getId()) {
                    case "backdrop" -> p.setOpacity(alpha);
                    case "next" -> {
                        p.hidden = !dialogBox.isAllOver || !chatOptions.isEmpty();
                        p.y = source.y + dy + .16f*(float)Math.sin(now*.004);
                        p.setOpacity(alpha);
                    }
                    default -> {
                        if (p.getId().startsWith(ACTOR_PREFIX) && p.keyframes.isEmpty()) {
                            float reveal = Math.clamp((now-actorEntered)/(float)ACTOR_REVEAL_MS,0f,1f);
                            float opacity = source.opacity == null ? 100f : source.opacity;
                            p.setOpacity(opacity * Math.min(alpha/100f, reveal));
                        }
                    }
                }
            }
            for (var button : functionalButtons) button.setOpacity(alpha);
            for (var option : chatOptions) {
                option.optionChatY = option.height/2 - halfLine;
            }
            super.render(graphics,mouseX,mouseY,partial);
            return true;
        },false);
    }
}
