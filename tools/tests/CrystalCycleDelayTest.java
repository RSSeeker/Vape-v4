import gg.vape.module.combat.crystalaura.CrystalCycleDelay;

/** Deterministic timing tests; no Minecraft, packets, or wall-clock sleeps. */
public final class CrystalCycleDelayTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        ++checks;
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        CrystalCycleDelay delay = new CrystalCycleDelay();
        check(delay.hasElapsed(1000, 500), "the first action is not delayed by construction");
        delay.recordAction(1000);
        check(!delay.hasElapsed(1000, 100), "a positive configured delay follows an action");
        check(!delay.hasElapsed(1099, 100), "the selected delay is not skipped");
        check(delay.hasElapsed(1100, 100), "the selected delay expires on time");
        check(delay.hasElapsed(1000, 0), "zero configured delay remains immediate");
        delay.recordAction(1090); // a placement or an attack starts another cycle
        check(!delay.hasElapsed(1100, 100), "another action restarts the interval");
        check(!delay.hasElapsed(1090, 100), "target loss/reacquisition cannot reset pacing");
        check(delay.hasElapsed(1190, 100), "pacing expires after the most recent action");
        check(!delay.hasElapsed(1080, 100), "a backwards clock jump does not bypass pacing");
        System.out.println("Crystal cycle delay: " + checks + " deterministic assertions passed");
    }
}
