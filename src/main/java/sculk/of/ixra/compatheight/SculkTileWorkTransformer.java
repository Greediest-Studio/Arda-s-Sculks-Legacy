package sculk.of.ixra.compatheight;

import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Place work on the objects that need it, never scan World.loadedTileEntityList. */
public final class SculkTileWorkTransformer implements IClassTransformer {
    private static final String ITEMS="sculk/of/ixra/content/LegacyStructureItems";
    private static final String RECIPES="sculk/of/ixra/content/LegacyRecipes";
    @Override public byte[] transform(String name,String transformedName,byte[] bytes) {
        boolean stack="net.minecraft.item.ItemStack".equals(transformedName);
        boolean furnace="net.minecraft.tileentity.TileEntityFurnace".equals(transformedName);
        boolean sensor="xy177.farmersfuturedelight.common.tile.TileEntitySculkSensor".equals(transformedName);
        if(bytes==null || !(stack||furnace||sensor)) return bytes;
        ClassNode node=new ClassNode(Opcodes.ASM5);new ClassReader(bytes).accept(node,0);
        int count=0;
        for(MethodNode method:node.methods) {
            String mapped=FMLDeobfuscatingRemapper.INSTANCE.mapMethodName(node.name,method.name,method.desc);
            String desc=FMLDeobfuscatingRemapper.INSTANCE.mapMethodDesc(method.desc);
            if(stack && method.name.equals("<init>") && desc.equals("(Lnet/minecraft/nbt/NBTTagCompound;)V")) {
                Type nbt=Type.getArgumentTypes(method.desc)[0];
                InsnList migration=new InsnList();
                migration.add(new VarInsnNode(Opcodes.ALOAD,1));
                migration.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"sculk/of/ixra/content/MoltenBuckets","migrate",
                        "("+nbt.getDescriptor()+")"+nbt.getDescriptor(),false));
                migration.add(new VarInsnNode(Opcodes.ASTORE,1));
                migration.add(new VarInsnNode(Opcodes.ALOAD,1));
                migration.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"sculk/of/ixra/entity/LegacyEntities","migrateEgg",
                        "("+nbt.getDescriptor()+")"+nbt.getDescriptor(),false));
                migration.add(new VarInsnNode(Opcodes.ASTORE,1));
                method.instructions.insert(migration);
                for(AbstractInsnNode insn:method.instructions.toArray()) if(insn.getOpcode()==Opcodes.RETURN) {
                    InsnList hook=new InsnList();hook.add(new VarInsnNode(Opcodes.ALOAD,0));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC,ITEMS,"migrate","(L"+node.name+";)Z",false));
                    hook.add(new InsnNode(Opcodes.POP));method.instructions.insertBefore(insn,hook);
                }
                count++;
            }
            if((sensor||furnace) && (mapped.equals("func_73660_a")||mapped.equals("update")) && method.desc.equals("()V")) {
                InsnList hook=new InsnList();hook.add(new VarInsnNode(Opcodes.ALOAD,0));
                if(sensor) {
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC,ITEMS,"restoreSensorPhase","(L"+node.superName+";)Z",false));
                    hook.add(new InsnNode(Opcodes.POP));
                } else hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC,RECIPES,"updateFurnaceTime","(L"+node.name+";)V",false));
                method.instructions.insert(hook);count++;
            }
            if(furnace && (mapped.equals("func_174904_a")||mapped.equals("getCookTime")) && desc.equals("(Lnet/minecraft/item/ItemStack;)I")) {
                for(AbstractInsnNode insn:method.instructions.toArray()) if(insn.getOpcode()==Opcodes.IRETURN) {
                    InsnList hook=new InsnList();hook.add(new VarInsnNode(Opcodes.ALOAD,0));hook.add(new VarInsnNode(Opcodes.ALOAD,1));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC,RECIPES,"furnaceCookingTime",
                            "(IL"+node.name+";"+Type.getArgumentTypes(method.desc)[0].getDescriptor()+")I",false));
                    method.instructions.insertBefore(insn,hook);
                }
                count++;
            }
        }
        if(count!=(furnace?2:1)) throw new IllegalStateException("AS targeted tile hooks missing in "+transformedName+": "+count);
        ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);node.accept(writer);return writer.toByteArray();
    }
}
