package gg.vape.module.combat.crystalaura;

/** Paces real crystal-cycle actions without imposing a delay before the first one. */
public final class CrystalCycleDelay {
    private boolean hasAction;
    private long lastActionMillis;

    public boolean hasElapsed(long nowMillis, long delayMillis) {
        return !this.hasAction || nowMillis - this.lastActionMillis >= Math.max(0L, delayMillis);
    }

    public void recordAction(long nowMillis) {
        this.lastActionMillis = nowMillis;
        this.hasAction = true;
    }
}
