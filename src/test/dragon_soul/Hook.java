package lab;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Bootstrap bridge. Only the isolated server thread contributes to a measurement. */
public final class Hook {
    private static Thread owner;
    private static final int[] stack = new int[64];
    private static int depth;
    public static final int[] visits = new int[4], comparisons = new int[4], writes = new int[4];
    public static int copies, strict;
    public static Runnable workload;
    public static Runnable afterStop;

    public static void stopped() {
        if (afterStop != null) afterStop.run();
    }

    public static void reset() {
        Arrays.fill(visits, 0);
        Arrays.fill(comparisons, 0);
        Arrays.fill(writes, 0);
        copies = strict = 0;
    }
    public static void enter(int path) {
        if (Thread.currentThread() == owner) {
            stack[++depth] = path;
            visits[path]++;
        }
    }
    public static void leave() { if (Thread.currentThread() == owner) depth--; }
    public static void eq() { if (Thread.currentThread() == owner) comparisons[stack[depth]]++; }
    public static void copy() { if (Thread.currentThread() == owner) copies++; }
    public static void compare() { if (Thread.currentThread() == owner) strict++; }
    public static void write() { if (Thread.currentThread() == owner) writes[stack[depth]]++; }

    public static void tick(Object server) {
        var trigger = Path.of("../trigger");
        try {
            if (workload != null) workload.run();
            if (!Files.exists(trigger)) return;
            String request = Files.readString(trigger).strip();
            Files.delete(trigger);
            owner = Thread.currentThread();
            depth = 0;
            reset();
            workload = null;
            try (var loader = new URLClassLoader(new URL[]{Path.of("../probe").toUri().toURL()},
                                                 server.getClass().getClassLoader())) {
                loader.loadClass("lab.Probe").getMethod("run", Object.class, String.class)
                        .invoke(null, server, request);
            }
            if (depth != 0) throw new AssertionError("unbalanced menu hooks");
            System.out.println("SOUL_DONE " + request);
        } catch (Throwable ex) {
            workload = null;
            ex.printStackTrace();
            System.out.println("SOUL_FAIL probe");
        }
    }
}
