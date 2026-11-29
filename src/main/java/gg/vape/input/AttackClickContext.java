package gg.vape.input;

/** Identifies the local attack performed inside Minecraft's startAttack call.
 * Direct controller attacks from other modules must not consume a queued click's
 * weapon-swap phase. This is a thread-local scope, not a server hit guarantee. */
public final class AttackClickContext {
    private static final ThreadLocal<Integer> DEPTH = new ThreadLocal<Integer>();

    private AttackClickContext() {}

    public static void enter() {
        Integer depth = DEPTH.get();
        DEPTH.set(depth == null ? 1 : depth + 1);
    }

    public static void exit() {
        Integer depth = DEPTH.get();
        if (depth == null || depth <= 1) DEPTH.remove();
        else DEPTH.set(depth - 1);
    }

    public static boolean isInsideClick() {
        Integer depth = DEPTH.get();
        return depth != null && depth > 0;
    }
}
