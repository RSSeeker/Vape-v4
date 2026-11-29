package gg.vape.mapping;

import gg.vape.input.AttackKeyController;
import javassist.CannotCompileException;
import javassist.expr.ExprEditor;
import javassist.expr.MethodCall;

/** Pairs a vanilla key-loop call to startAttack with the immediately preceding dequeue. */
public final class AttackClickCallExprEditor extends ExprEditor {
    private final MappingMethod attack;
    private int matches;

    public AttackClickCallExprEditor(MappingMethod attack) {
        this.attack = attack;
    }

    @Override
    public void edit(MethodCall call) throws CannotCompileException {
        if (!call.getMethodName().equals(this.attack.getResolvedName())
                || !call.getSignature().equals(this.attack.getDescriptor())
                || !call.getClassName().equals(this.attack.getOwnerClass().getName())) return;
        ++this.matches;
        String controller = AttackKeyController.class.getName();
        call.replace("{ " + controller + ".beginAttackKeyClick(); try { $_ = $proceed($$); } finally { "
                + controller + ".endAttackKeyClick(); } }");
    }

    public int getMatches() {
        return this.matches;
    }
}
