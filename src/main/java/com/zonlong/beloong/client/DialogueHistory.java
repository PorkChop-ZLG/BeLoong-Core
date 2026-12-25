package com.zonlong.beloong.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** Owned by one conversation, including its consecutive reply screens. */
final class DialogueHistory<Entry, Row> {
    private static final int LIMIT = 128;
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();
    private List<Row> lines;
    private int width;
    private Object language;

    void append(Entry entry) {
        if (entries.size() == LIMIT) entries.removeFirst();
        entries.addLast(entry);
        invalidate();
    }

    void invalidate() {
        lines = null;
        language = null;
    }

    List<Row> rows(int available, Object currentLanguage, BiFunction<Entry, Integer, List<Row>> split) {
        if (lines == null || available != width || language != currentLanguage) {
            var next = new ArrayList<Row>();
            for (Entry entry : entries) next.addAll(split.apply(entry,available));
            lines = List.copyOf(next);
            language = currentLanguage;
            width = available;
        }
        return lines;
    }
}
