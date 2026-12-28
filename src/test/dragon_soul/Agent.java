import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.jar.JarFile;
import jdk.internal.org.objectweb.asm.*;
import static jdk.internal.org.objectweb.asm.Opcodes.*;

/** Isolated test JVM only. The timing pass leaves all comparison and menu methods untouched. */
public final class Agent {
    public static void premain(String mode, Instrumentation instrumentation) throws Exception {
        instrumentation.appendToBootstrapClassLoaderSearch(new JarFile("../hook.jar"));
        instrumentation.addTransformer(new ClassFileTransformer() {
            @Override
            public byte[] transform(ClassLoader loader, String name, Class<?> type,
                                    ProtectionDomain domain, byte[] bytes) {
                if (name == null) return null;
                boolean server = name.equals("net/minecraft/server/MinecraftServer");
                boolean menu = name.equals("net/minecraft/world/inventory/AbstractContainerMenu");
                boolean soul = name.equals("by/dragonsurvivalteam/dragonsurvival/registry/data_components/DragonSoulData");
                boolean helper = name.equals("com/zonlong/beloong/perf/DragonSoulSnapshot");
                boolean lifecycle = name.equals("net/neoforged/neoforge/server/ServerLifecycleHooks");
                if (!server && !menu && !soul && !helper && !lifecycle) return null;
                try {
                    if (menu) Files.write(Path.of("../AbstractContainerMenu.class"), bytes);
                    if (!server && !"count".equals(mode)) return null;
                    ClassReader reader = new ClassReader(bytes);
                    ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                    reader.accept(new ClassVisitor(ASM8, writer) {
                        @Override
                        public MethodVisitor visitMethod(int flags, String method, String desc,
                                                         String sig, String[] exceptions) {
                            MethodVisitor out = super.visitMethod(flags, method, desc, sig, exceptions);
                            int path = switch (method) {
                                case "triggerSlotListeners" -> 1;
                                case "synchronizeSlotToRemote" -> 2;
                                case "synchronizeCarriedToRemote" -> 3;
                                default -> 0;
                            };
                            // Profiling must run after the server's tick timer and pre-tick event start.
                            boolean tick = server && method.equals("profile".equals(mode) ? "tickChildren" : "tickServer");
                            boolean count = soul && method.equals("equals");
                            boolean stopped = lifecycle && method.equals("handleServerStopped");
                            if (!tick && !count && !stopped && !helper && !(menu && (path != 0 || method.contains("beloong$")))) {
                                return out;
                            }
                            return new MethodVisitor(ASM8, out) {
                                private void hook(String method, String descriptor) {
                                    super.visitMethodInsn(INVOKESTATIC, "lab/Hook", method, descriptor, false);
                                }
                                @Override public void visitCode() {
                                    super.visitCode();
                                    if (tick) {
                                        super.visitVarInsn(ALOAD, 0);
                                        hook("tick", "(Ljava/lang/Object;)V");
                                    } else if (count) {
                                        hook("eq", "()V");
                                    } else if (path != 0) {
                                        super.visitInsn(ICONST_0 + path);
                                        hook("enter", "(I)V");
                                    }
                                }
                                @Override public void visitMethodInsn(int op, String owner, String n, String d, boolean itf) {
                                    if (helper && n.equals("copy")) hook("copy", "()V");
                                    if (helper && n.equals("equals")) hook("compare", "()V");
                                    if (menu && method.contains("beloong$") && n.equals("set")
                                            && owner.endsWith("NonNullList")) hook("write", "()V");
                                    super.visitMethodInsn(op, owner, n, d, itf);
                                }
                                @Override public void visitFieldInsn(int op, String owner, String n, String d) {
                                    if (menu && method.contains("beloong$") && op == PUTFIELD && n.equals("remoteCarried")) {
                                        hook("write", "()V");
                                    }
                                    super.visitFieldInsn(op, owner, n, d);
                                }
                                @Override public void visitInsn(int op) {
                                    if (path != 0 && op == RETURN) hook("leave", "()V");
                                    if (stopped && op == RETURN) hook("stopped", "()V");
                                    super.visitInsn(op);
                                }
                            };
                        }
                    }, 0);
                    return writer.toByteArray();
                } catch (Exception e) {
                    System.err.println("SOUL_FAIL transform " + name);
                    e.printStackTrace();
                    return null;
                }
            }
        });
    }
}
