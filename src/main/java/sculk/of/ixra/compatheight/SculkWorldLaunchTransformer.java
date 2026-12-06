package sculk.of.ixra.compatheight;

import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** This transformer references client classes only by name, so dedicated servers never load them. */
public final class SculkWorldLaunchTransformer implements IClassTransformer {
    private static final String TARGET = "net.minecraft.client.Minecraft";
    private static final String HOOK = "sculk/of/ixra/client/WorldLaunchGuard";

    @Override public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(name) && !TARGET.equals(transformedName)) return basicClass;
        ClassNode node = new ClassNode(Opcodes.ASM5);
        new ClassReader(basicClass).accept(node, 0);
        int patched = 0;
        for (MethodNode method : node.methods) {
            Type[] arguments = Type.getArgumentTypes(method.desc);
            if (!("launchIntegratedServer".equals(method.name) || "func_71371_a".equals(method.name) || "a".equals(method.name))
                    || arguments.length != 3 || !"Ljava/lang/String;".equals(arguments[0].getDescriptor())
                    || !"Ljava/lang/String;".equals(arguments[1].getDescriptor()) || arguments[2].getSort() != Type.OBJECT
                    || !Type.VOID_TYPE.equals(Type.getReturnType(method.desc))) continue;
            for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; instruction = instruction.getNext())
                if (instruction instanceof MethodInsnNode && HOOK.equals(((MethodInsnNode) instruction).owner)) return basicClass;
            LabelNode original = new LabelNode();
            InsnList guard = new InsnList();
            guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
            guard.add(new VarInsnNode(Opcodes.ALOAD, 1));
            guard.add(new VarInsnNode(Opcodes.ALOAD, 3));
            guard.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "allowLaunch",
                    "(L" + node.name + ";Ljava/lang/String;" + arguments[2].getDescriptor() + ")Z", false));
            guard.add(new JumpInsnNode(Opcodes.IFNE, original));
            guard.add(new InsnNode(Opcodes.RETURN));
            guard.add(original);
            guard.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(guard);
            patched++;
        }
        if (patched != 1) throw new IllegalStateException("AS W02 compatibility expected one Minecraft integrated-server launcher; found " + patched);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        LogManager.getLogger("Arda Sculk Compatibility").info("Enabled W02 world validation before integrated-server startup and world writes");
        return writer.toByteArray();
    }
}
