package sculk.of.ixra.compatheight;

import net.minecraft.launchwrapper.IClassTransformer;
import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Keep AS template policies at the shared loader, including saved-piece reloads. */
public final class SculkTemplateTransformer implements IClassTransformer {
    private static final String TARGET = "xy177.farmersfuturedelight.common.worldgen.FFDJigsawPlacement";
    private static final String HOOK = "sculk/of/ixra/world/SculkTemplateHooks";

    @Override public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(name) && !TARGET.equals(transformedName)) return basicClass;
        ClassNode node = new ClassNode(Opcodes.ASM5);
        new ClassReader(basicClass).accept(node, 0);
        int states = 0, inventories = 0;
        for (MethodNode method : node.methods) {
            Type[] arguments = Type.getArgumentTypes(method.desc);
            if (!"readTemplate".equals(method.name) || arguments.length != 3
                    || !"Ljava/io/File;".equals(arguments[1].getDescriptor())) continue;
            for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null;) {
                AbstractInsnNode next = instruction.getNext();
                if (instruction instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) instruction;
                    if (HOOK.equals(call.owner)) return basicClass;
                    Type[] parameters = Type.getArgumentTypes(call.desc);
                    Type result = Type.getReturnType(call.desc);
                    if (call.getOpcode() == Opcodes.INVOKESTATIC && node.name.equals(call.owner)
                            && "parseFinalState".equals(call.name) && parameters.length == 1) {
                        method.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 2));
                        call.owner = HOOK;
                        call.name = "parseTemplateState";
                        call.desc = "(" + parameters[0].getDescriptor() + arguments[2].getDescriptor() + ")" + result.getDescriptor();
                        states++;
                    } else if (call.getOpcode() == Opcodes.INVOKESTATIC && parameters.length == 2
                            && "Ljava/io/DataInput;".equals(parameters[0].getDescriptor()) && result.getSort() == Type.OBJECT) {
                        InsnList prepare = new InsnList();
                        prepare.add(new VarInsnNode(Opcodes.ALOAD, 2));
                        prepare.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "prepareTemplateData",
                                "(" + result.getDescriptor() + arguments[2].getDescriptor() + ")" + result.getDescriptor(), false));
                        method.instructions.insert(call, prepare);
                        inventories++;
                    }
                }
                instruction = next;
            }
        }
        if (states != 1 || inventories != 1)
            throw new IllegalStateException("AS template compatibility requires FFD's palette and NBT loader; found " + states + "/" + inventories);
        // Only operands are added; retain existing frames without loading game classes.
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        LogManager.getLogger("Arda Sculk Compatibility").info("Enabled AS template material and reward compatibility in FFD's loader");
        return writer.toByteArray();
    }
}
