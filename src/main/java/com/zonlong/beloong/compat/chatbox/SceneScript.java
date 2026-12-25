package com.zonlong.beloong.compat.chatbox;

import com.zhenshiz.chatbox.data.ChatBoxDialogues;
import com.zhenshiz.chatbox.data.ChatBoxDialogues.Dialogues;
import com.zhenshiz.chatbox.data.ChatBoxDialoguesLoader;
import com.zhenshiz.chatbox.data.ChatBoxThemeLoader;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/**
 * 私有演出的双端翻页规则。复用 ChatBox 加载的原生剧本，服务端独立推导结局，
 * 不执行公共对话的命令、队长广播或历史回跳。允许无分支正文、end_ 组末页和显式 finish 选项收尾。
 */
public record SceneScript(ResourceLocation id, ChatBoxDialogues data) {
    private static final Set<String> VISUAL_EVENTS = Set.of("SHOW","HIDE","REPLACE","PLAY_ANIMATION",
            "RESTART_ANIMATION","PLAY_VOICE","PLAY_SOUND","STOP_SOUND","SET_AUTOPLAY");
    public static final int NEXT = -1, INTERRUPTED = -2, FAILED = -3;
    public record Page(String group, int index) {}
    public static final Page START = new Page("start",0);
    // 虚拟终点只作为有效选择的结果，不从客户端接收组名或结局。
    public static final Page FINISH = new Page("",-1);

    public static SceneScript server(ResourceLocation id, Set<String> endings) {
        var data = ChatBoxDialoguesLoader.parsedDialogues.get(id);
        if (data == null || data.theme == null || !ChatBoxThemeLoader.themeMap.containsKey(ResourceLocation.parse(data.theme)))
            throw new IllegalArgumentException("Missing dialogue or theme: " + id);
        var script = new SceneScript(id,data);
        script.validate(endings);
        return script;
    }

    public boolean current() {
        return ChatBoxDialoguesLoader.parsedDialogues.get(id) == data;
    }

    public Dialogues at(Page page) {
        var group = data.dialogues.get(page.group);
        if (group == null || page.index < 0 || page.index >= group.size())
            throw new IllegalArgumentException("Invalid page " + page);
        return group.get(page.index);
    }

    public String ending(Page page) {
        var d = at(page);
        if (d.options != null && !d.options.isEmpty() || page.index + 1 < data.dialogues.get(page.group).size()) return null;
        if (page.group.equals("start")) return "finish";
        if (!page.group.matches("end_[a-z0-9_.-]+")) throw new IllegalArgumentException("Missing ending: " + page);
        return page.group.substring(4);
    }

    public Page advance(Page page, int choice) {
        var d = at(page);
        if (d.options == null || d.options.isEmpty()) {
            if (choice != NEXT || ending(page) != null) throw new IllegalArgumentException("Invalid advance");
            return new Page(page.group,page.index+1);
        }
        if (choice < 0 || choice >= d.options.size() || d.options.get(choice).isLock)
            throw new IllegalArgumentException("Invalid choice");
        String next = d.options.get(choice).next;
        if (next == null || next.isEmpty()) return new Page(page.group,page.index+1);
        if ("finish".equals(next)) return FINISH;
        if ("this".equalsIgnoreCase(next)) return page;
        if (next.matches("-?[0-9]+")) return new Page(page.group,Integer.parseInt(next));
        return new Page(next,0);
    }

    // 从每个可达页面都应有一条离开路径，允许问答循环。与可锁定的公共剧本隔离。
    public void validate(Set<String> endings) {
        if (!Boolean.TRUE.equals(data.isScreen) || data.isEsc || data.isPause || data.isHistoricalSkip || !data.hideGui)
            throw new IllegalArgumentException("Invalid scene flags");
        var parents = new HashMap<Page,List<Page>>();
        var seen = new HashSet<Page>();
        var todo = new ArrayDeque<Page>();
        var exits = new ArrayDeque<Page>();
        todo.add(START);
        while (!todo.isEmpty()) {
            var page = todo.remove();
            if (!seen.add(page)) continue;
            parents.computeIfAbsent(page,k -> new ArrayList<>());
            var d = at(page);
            boolean openingChoice = d.options != null && (page.equals(START) && d.options.size() >= 2
                    || id.toString().equals("beloong:prologue/trial_intro") && d.options.size()==1)
                    && d.options.stream().anyMatch(o -> !o.isLock);
            if (d.dialogBox == null || (!openingChoice && ChatBoxDialogues.getString(d.dialogBox.text).isBlank()) || d.stayTick < 0
                    || !d.command.isBlank() || d.video != null || d.renderEvents != null &&
                    d.renderEvents.stream().anyMatch(e -> !VISUAL_EVENTS.contains(e.type.toUpperCase(Locale.ROOT))
                            || !e.condition.isEmpty()))
                throw new IllegalArgumentException("Unsupported private scene page " + page);
            String result = ending(page);
            if (result != null) {
                if (!endings.contains(result)) throw new IllegalArgumentException("Disallowed ending " + result);
                exits.add(page);
                continue;
            }
            int count = d.options == null ? 0 : d.options.size();
            for (int i = count == 0 ? NEXT : 0; i < count; i++) {
                if (i >= 0) {
                    var option = d.options.get(i);
                    if (option.unlockCommand != null || option.click.type != null || ChatBoxDialogues.getString(option.text).isBlank())
                        throw new IllegalArgumentException("Invalid scene option " + page);
                    if (option.isLock) continue;
                }
                Page next = advance(page,i);
                if (next == FINISH) {
                    if (!endings.contains("finish")) throw new IllegalArgumentException("Disallowed finish option " + page);
                    exits.add(page);
                    continue;
                }
                parents.computeIfAbsent(next,k -> new ArrayList<>()).add(page);
                todo.add(next);
            }
        }
        while (!exits.isEmpty()) {
            var previous = parents.remove(exits.remove());
            if (previous != null) exits.addAll(previous);
        }
        if (!parents.isEmpty()) throw new IllegalArgumentException("Unfinishable scene " + parents.keySet());
    }
}
