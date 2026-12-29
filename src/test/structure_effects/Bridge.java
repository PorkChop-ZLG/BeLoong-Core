package lab;
import java.net.*;
import java.nio.file.*;
import java.util.function.BiConsumer;

/** The server only loads a new test when an explicit request is present. */
public final class Bridge {
    public static long starts, candidates, scans, lookups, adds, removals, started, lastTick;
    private static BiConsumer<Object,Object> step;
    private static boolean busy;
    public static void start() { started=System.nanoTime(); }
    public static void finish() { lastTick=System.nanoTime()-started; }
    public static void request(Object type,Object expected) { if (type==expected) starts++; }
    public static void reset() { starts=candidates=scans=lookups=adds=removals=0; }
    @SuppressWarnings("unchecked")
    public static void run(Object handler,Object event) {
        if (busy) return;
        busy=true;
        try {
            if (Files.deleteIfExists(Path.of("../run"))) {
                URLClassLoader cl=new URLClassLoader(new URL[]{Path.of("../../probe").toUri().toURL()},
                        handler.getClass().getClassLoader());
                step=(BiConsumer<Object,Object>)cl.loadClass("lab.Probe").getConstructor().newInstance();
            }
            if (step!=null) step.accept(handler,event);
        } catch(Throwable t) {
            step=null;
            t.printStackTrace();
        } finally { busy=false; }
    }
}
