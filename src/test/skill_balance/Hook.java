package lab;
import java.nio.file.*;
import java.net.*;
public class Hook {
    public static Runnable action;
    public static void tick(Object host) {
        try {
            if (action != null) action.run();
            Path file = Path.of("../trigger");
            if (!Files.exists(file)) return;
            String cmd = Files.readString(file).trim();
            Files.delete(file);
            var loader = new URLClassLoader(new URL[]{Path.of("../../probe").toUri().toURL()},host.getClass().getClassLoader());
            loader.loadClass("lab."+(host.getClass().getName().endsWith(".Minecraft")?"Client":"Probe"))
                .getMethod("run",Object.class,String.class).invoke(null,host,cmd);
        } catch(Throwable t) {
            action = null;
            t.printStackTrace();
            System.out.println("SKILL FAIL");
        }
    }
}
