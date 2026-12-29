import java.lang.instrument.*;
import java.security.ProtectionDomain;
import java.util.jar.JarFile;
import jdk.internal.org.objectweb.asm.*;
import static jdk.internal.org.objectweb.asm.Opcodes.*;

/** Observer only. No user JVM, menu, effect or registry replacement. */
public class Agent {
    public static void premain(String options, Instrumentation instrument) throws Exception {
        instrument.appendToBootstrapClassLoaderSearch(new JarFile("../../bridge.jar"));
        instrument.addTransformer(new ClassFileTransformer() {
            @Override public byte[] transform(ClassLoader loader, String name, Class<?> cls,
                                               ProtectionDomain protection, byte[] data) {
                if (name == null) return null;
                boolean handler = name.equals("com/zonlong/beloong/structure/StructureEffectHandler");
                boolean world = name.equals("net/minecraft/world/level/StructureManager");
                boolean player = name.equals("net/minecraft/world/entity/LivingEntity");
                boolean server = name.equals("net/minecraft/server/MinecraftServer");
                boolean cache = name.equals("net/minecraft/server/level/ServerChunkCache");
                boolean candidates = name.equals("com/zonlong/beloong/structure/StructureCandidates");
                if (!handler && !server && (!"count".equals(options) || !world && !player && !cache && !candidates)) return null;
                ClassReader reader = new ClassReader(data);
                ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                reader.accept(new ClassVisitor(ASM8, writer) {
                    @Override public MethodVisitor visitMethod(int flags,String method,String desc,String sig,String[] ex) {
                        MethodVisitor out = super.visitMethod(flags,method,desc,sig,ex);
                        boolean enter = handler && method.equals("onServerTick");
                        boolean tick = server && method.equals("tickServer");
                        String counter = switch (method) {
                            case "get" -> candidates ? "candidates" : null;
                            case "getChunk" -> cache && desc.startsWith("(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)") ? "starts" : null;
                            case "collectPresentEntries" -> "scans";
                            case "getStructureAt" -> "lookups";
                            case "addEffect" -> desc.contains("Lnet/minecraft/world/entity/Entity;") ? "adds" : null;
                            case "onEffectRemoved" -> handler ? "removals" : null;
                            default -> null;
                        };
                        if (!tick && !enter && (counter == null || !"count".equals(options))) return out;
                        return new MethodVisitor(ASM8,out) {
                            @Override public void visitCode() {
                                super.visitCode();
                                if (enter) {
                                    super.visitVarInsn(ALOAD,0);
                                    super.visitVarInsn(ALOAD,1);
                                    super.visitMethodInsn(INVOKESTATIC,"lab/Bridge","run","(Ljava/lang/Object;Ljava/lang/Object;)V",false);
                                } else if (tick) {
                                    super.visitMethodInsn(INVOKESTATIC,"lab/Bridge","start","()V",false);
                                } else if ("starts".equals(counter)) {
                                    super.visitVarInsn(ALOAD,3);
                                    String type="net/minecraft/world/level/chunk/status/ChunkStatus";
                                    super.visitFieldInsn(GETSTATIC,type,"STRUCTURE_STARTS","L"+type+";");
                                    super.visitMethodInsn(INVOKESTATIC,"lab/Bridge","request","(Ljava/lang/Object;Ljava/lang/Object;)V",false);
                                } else {
                                    super.visitFieldInsn(GETSTATIC,"lab/Bridge",counter,"J");
                                    super.visitInsn(LCONST_1);
                                    super.visitInsn(LADD);
                                    super.visitFieldInsn(PUTSTATIC,"lab/Bridge",counter,"J");
                                }
                            }
                            @Override public void visitInsn(int opcode) {
                                if (tick && opcode==RETURN)
                                    super.visitMethodInsn(INVOKESTATIC,"lab/Bridge","finish","()V",false);
                                super.visitInsn(opcode);
                            }
                        };
                    }
                },0);
                return writer.toByteArray();
            }
        });
    }
}
