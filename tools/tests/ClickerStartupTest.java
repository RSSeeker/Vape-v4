import gg.vape.click.ClickEngine;
import gg.vape.input.InputEventDispatcher;
import gg.vape.module.combat.ClickerMod;
import gg.vape.utils.SleepUtil;
import gg.vape.wrapper.impl.Minecraft;
import java.lang.reflect.Field;

/** Executes the real ClickerMod against doubles; no OS clicks or Minecraft ticks. */
public final class ClickerStartupTest {
    private static int checks;
    private static void check(boolean ok, String text) { ++checks; if (!ok) throw new AssertionError(text); }
    private static final class ConfiguredClicker extends ClickerMod {
        double delay;
        ConfiguredClicker() { super("test"); }
        @Override public double getStartDelayMillis() { return delay; }
    }
    private static void ageActivation(ConfiguredClicker clicker, long millis) throws Exception {
        Field f=ClickerMod.class.getDeclaredField("activationStartTime"); f.setAccessible(true);
        f.setLong(clicker, System.currentTimeMillis()-millis);
    }
    public static void main(String[] args) throws Exception {
        ConfiguredClicker clicker=new ConfiguredClicker();
        ClickEngine engine=new ClickEngine(); clicker.setClickEngine(engine);
        clicker.runClickCycle();
        check(engine.presses==1 && engine.releases==1, "zero-delay activation clicks on the first cycle");
        check(SleepUtil.calls==2 && SleepUtil.total>0, "CPS-based hold and release pacing remains");
        engine.held=false; clicker.runClickCycle(); engine.held=true;
        clicker.delay=200; clicker.runClickCycle();
        check(engine.presses==1, "explicit start delay is honored");
        ageActivation(clicker,201); clicker.runClickCycle();
        check(engine.presses==2, "click proceeds once the configured start delay elapses");
        InputEventDispatcher.getInstance().focus.focused=false; clicker.runClickCycle();
        InputEventDispatcher.getInstance().focus.focused=true; clicker.runClickCycle();
        check(engine.presses==2, "focus loss resets activation rather than skipping the configured delay");
        ageActivation(clicker,201); clicker.runClickCycle();
        check(engine.presses==3, "focus regain permits a new delayed activation");
        Minecraft.s.open=true; clicker.runClickCycle(); Minecraft.s.open=false; clicker.runClickCycle();
        check(engine.presses==3, "GUI interruption resets the activation delay");
        clicker.onDisable(); clicker.delay=0; clicker.runClickCycle();
        check(engine.presses==4, "re-enabling with zero start delay does not inherit an old hold");
        System.out.println("Clicker startup: "+checks+" headless activation assertions passed");
    }
}
