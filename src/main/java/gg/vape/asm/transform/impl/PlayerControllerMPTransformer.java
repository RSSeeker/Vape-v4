package gg.vape.asm.transform.impl;

import gg.vape.Vape;
import gg.vape.asm.helper.TypedIndexedLocal;
import gg.vape.asm.transform.ClassTransformer;
import gg.vape.event.impl.EventPostAttack;
import gg.vape.event.impl.EventPreAttack;
import gg.vape.mapping.MappedClasses;
import gg.vape.mapping.MappingMethod;
import gg.vape.mapping.PlayerControllerMPEventMappingTask;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

public class PlayerControllerMPTransformer
extends ClassTransformer {
    private static int opaqueState;

    static {
        if (PlayerControllerMPTransformer.opaquePredicate() != 0) {
            PlayerControllerMPTransformer.setOpaqueState(19);
        }
    }

    public static int getOpaqueState() {
        return opaqueState;
    }

    public PlayerControllerMPTransformer() {
        super(MappedClasses.ld);
    }


    public static void setOpaqueState(int state) {
        opaqueState = state;
    }

    @Override
    public void transform() {
        if (!PlayerControllerMPEventMappingTask.U) {
            return;
        }
        MappingMethod mappingMethod = Vape.INSTANCE.getMappings().hj.i;
        // Insert at real returns, not at the last source line: the latter can
        // precede the final game-side attack work or be absent altogether.
        // Do this before the entry injection so a canceled pre-event is not
        // mistaken for a completed attack.
        for (MethodNode method : this.classNode.methods) {
            if (!mappingMethod.getResolvedName().equals(method.name)
                    || !mappingMethod.getDescriptor().equals(method.desc)) continue;
            for (AbstractInsnNode instruction = method.instructions.getFirst(); instruction != null; ) {
                AbstractInsnNode next = instruction.getNext();
                if (instruction.getOpcode() == Opcodes.RETURN) {
                    String name = EventPostAttack.class.getName().replace('.', '/');
                    InsnList post = new InsnList();
                    post.add(new TypeInsnNode(Opcodes.NEW, name));
                    post.add(new InsnNode(Opcodes.DUP));
                    post.add(new VarInsnNode(Opcodes.ALOAD, 2));
                    post.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, name, "<init>", "(Ljava/lang/Object;)V", false));
                    post.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, name, "fire", "()Z", false));
                    post.add(new InsnNode(Opcodes.POP));
                    method.instructions.insertBefore(instruction, post);
                }
                instruction = next;
            }
            break;
        }
        // The second reference parameter is JVM local slot 2. Do not depend
        // on debug local-variable table entries or their ordering.
        this.injectEventAtEntry(mappingMethod, EventPreAttack.class, new TypedIndexedLocal(2, "Ljava/lang/Object;"));
    }

    public static int opaquePredicate() {
        int state = PlayerControllerMPTransformer.getOpaqueState();
        if (state == 0) {
            return 52;
        }
        return 0;
    }
}

