import java.lang.instrument.*;
import java.security.ProtectionDomain;
import java.util.jar.JarFile;
import jdk.internal.org.objectweb.asm.*;
import static jdk.internal.org.objectweb.asm.Opcodes.*;

// Isolated lab only. No edits to skill, damage, rendering or packet code.
public class Agent {
    public static void premain(String args, Instrumentation instrumentation) throws Exception {
        instrumentation.appendToBootstrapClassLoaderSearch(new JarFile("../../hook.jar"));
        instrumentation.addTransformer(new ClassFileTransformer() {
            public byte[] transform(ClassLoader l, String n, Class<?> c, ProtectionDomain d, byte[] bytes) {
                boolean client = "net/minecraft/client/Minecraft".equals(n);
                if (!client && !"net/minecraft/server/MinecraftServer".equals(n)) return null;
                var reader = new ClassReader(bytes);
                var writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                reader.accept(new ClassVisitor(ASM8, writer) {
                    public MethodVisitor visitMethod(int flags, String name, String desc, String sig, String[] ex) {
                        var out = super.visitMethod(flags,name,desc,sig,ex);
                        if (!name.equals(client ? "tick" : "tickServer")) return out;
                        return new MethodVisitor(ASM8, out) {
                            public void visitCode() {
                                super.visitCode();
                                super.visitVarInsn(ALOAD, 0);
                                super.visitMethodInsn(INVOKESTATIC,"lab/Hook","tick","(Ljava/lang/Object;)V",false);
                            }
                        };
                    }
                },0);
                return writer.toByteArray();
            }
        });
    }
}
