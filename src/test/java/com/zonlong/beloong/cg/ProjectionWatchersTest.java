package com.zonlong.beloong.cg;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProjectionWatchersTest {
    @Test void fetchesOncePerAnchorIdentityOnlyForThisPass() {
        var calls = new AtomicInteger();
        var present = new ArrayList<Integer>();
        for (int i=0; i<32; i++) present.add(i);
        String anchor = new String("same");
        String other = new String("same");
        var pass = new ProjectionWatchers<String,Integer>(npc -> {
            calls.incrementAndGet();
            return npc == anchor ? List.copyOf(present) : List.of(101);
        });
        for (int i=0; i<32; i++) assertTrue(pass.contains(anchor,i));
        assertFalse(pass.contains(anchor,101));
        assertEquals(1,calls.get());
        assertTrue(pass.contains(other,101));
        assertFalse(pass.contains(other,1));
        assertEquals(2,calls.get());
        present.removeFirst();
        var next = new ProjectionWatchers<String,Integer>(npc -> List.copyOf(present));
        assertFalse(next.contains(anchor,0));
        assertTrue(next.contains(anchor,1));
    }
}
