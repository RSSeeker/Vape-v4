package gg.vape.module.combat;

import gg.vape.module.Mod;

/** Prevents overlapping combat modules from replacing one another's weapon swap. */
public final class CombatSwapCoordinator {
    private static Mod owner;

    private CombatSwapCoordinator() {}

    public static synchronized boolean tryAcquire(Mod module) {
        if (owner != null && owner != module) return false;
        owner = module;
        return true;
    }

    public static synchronized boolean isOwner(Mod module) {
        return owner == module;
    }

    public static synchronized boolean isOwnedByOther(Mod module) {
        return owner != null && owner != module;
    }

    public static synchronized void release(Mod module) {
        if (owner == module) owner = null;
    }
}
