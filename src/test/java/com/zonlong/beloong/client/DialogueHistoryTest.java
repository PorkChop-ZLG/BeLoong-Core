package com.zonlong.beloong.client;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

class DialogueHistoryTest {
    @Test
    void bothRepliesAndPagesShareOneCapAndLayout() {
        var history = new DialogueHistory<String,String>();
        var calls = new AtomicInteger();
        BiFunction<String,Integer,List<String>> split = (line,width) -> {
            calls.incrementAndGet();
            return List.of(line);
        };
        for (int i=0; i<140; i++) history.append((i%2==0 ? "reply " : "page ")+i);
        var language = new Object();
        var rows = history.rows(300,language,split);
        assertEquals(128,rows.size());
        assertEquals("reply 12",rows.getFirst());
        assertEquals("page 139",rows.getLast());
        for (int i=0; i<200; i++) assertSame(rows,history.rows(300,language,split));
        assertEquals(128,calls.get());
        history.rows(301,language,split);
        language = new Object();
        history.rows(301,language,split);
        history.invalidate();
        history.rows(301,language,split);
        history.append("new reply");
        assertEquals("new reply",history.rows(301,language,split).getLast());
        assertEquals(128*5,calls.get());
    }
}
