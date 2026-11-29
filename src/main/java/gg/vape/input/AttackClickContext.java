package gg.vape.input;

import java.util.function.BooleanSupplier;

/** Identifies a local attack inside Minecraft's startAttack call.
 * Direct controller attacks nested in listeners must not advance the outer
 * click's weapon-swap phase. This is not a server hit guarantee. */
public final class AttackClickContext {
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<Frame>();
    private static final ThreadLocal<Frame> NEXT = new ThreadLocal<Frame>();

    private static final class Frame {
        Frame parent;
        final Object owner;
        final BooleanSupplier invalid;
        final Runnable finished;
        int controllerDepth;

        Frame(Object owner, BooleanSupplier invalid, Runnable finished) {
            this.owner = owner;
            this.invalid = invalid;
            this.finished = finished;
        }

        void finish() {
            if (this.finished != null) this.finished.run();
        }
    }

    private AttackClickContext() {}

    /** Set by the accepted click event immediately before its paired entry. */
    public static void prepareNextClick(Object owner) {
        prepareNextClick(owner, null, null);
    }

    public static void prepareNextClick(Object owner, BooleanSupplier invalid, Runnable finished) {
        discardPreparedClick();
        if (owner != null || invalid != null || finished != null) {
            NEXT.set(new Frame(owner, invalid, finished));
        }
    }

    /** A transformed caller can unwind even if its click-entry hook failed. */
    public static void discardPreparedClick() {
        Frame frame = NEXT.get();
        NEXT.remove();
        if (frame != null) frame.finish();
    }

    public static void enter() {
        Frame frame = NEXT.get();
        NEXT.remove();
        if (frame == null) frame = new Frame(null, null, null);
        frame.parent = CURRENT.get();
        CURRENT.set(frame);
    }

    public static void exit() {
        Frame frame = CURRENT.get();
        if (frame == null) return;
        if (frame.parent == null) CURRENT.remove();
        else CURRENT.set(frame.parent);
        frame.finish();
    }

    public static boolean isInsideClick() {
        return CURRENT.get() != null;
    }

    public static boolean isOwnedClick(Object owner) {
        Frame frame = CURRENT.get();
        return frame != null && owner != null && frame.owner == owner;
    }

    /** Revalidate a tracked click after pre-attack listeners, before the controller body. */
    public static boolean isCurrentClickInvalid() {
        Frame frame = CURRENT.get();
        return frame != null && frame.invalid != null && frame.invalid.getAsBoolean();
    }

    public static void enterControllerAttack() {
        Frame frame = CURRENT.get();
        if (frame != null) ++frame.controllerDepth;
    }

    public static void exitControllerAttack() {
        Frame frame = CURRENT.get();
        if (frame != null && frame.controllerDepth > 0) --frame.controllerDepth;
    }

    /** True only for the outer controller call belonging to this click frame. */
    public static boolean isClickControllerAttack() {
        Frame frame = CURRENT.get();
        return frame != null && frame.controllerDepth == 1;
    }
}
