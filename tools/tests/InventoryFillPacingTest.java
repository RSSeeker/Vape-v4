import gg.vape.click.AutoClickerTimingState;
import gg.vape.event.impl.EventPreRenderTick;
import gg.vape.input.KeyBindingInputState;
import gg.vape.input.KeyboardInput;
import gg.vape.module.utility.InventoryFill;
import gg.vape.utils.TimerUtil;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.GuiScreen;
import gg.vape.wrapper.impl.Slot;
import java.lang.reflect.Field;

/** Real InventoryFill with a scripted clock, timing source, and GUI doubles. */
public final class InventoryFillPacingTest {
    private static int checks;
    private static void check(boolean ok, String message) { ++checks; if (!ok) throw new AssertionError(message); }
    private static void reset() {
        TimerUtil.elapsed = 0;
        AutoClickerTimingState.samples = 0;
        KeyBindingInputState.held = true;
        KeyBindingInputState.downs = 0;
        KeyBindingInputState.ups = 0;
        KeyboardInput.shift = true;
        GuiScreen.container = true;
        Slot.index = 1;
        Slot.valid = true;
    }
    private static void tick(InventoryFill mod) { mod.onPreRenderTick(new EventPreRenderTick()); }
    public static void main(String[] args) throws Exception {
        reset();
        InventoryFill mod = new InventoryFill();
        tick(mod);
        check(AutoClickerTimingState.samples == 1 && KeyBindingInputState.downs == 0,
                "first eligible frame samples one 100ms delay");
        TimerUtil.elapsed = 10;
        tick(mod); tick(mod); tick(mod);
        check(AutoClickerTimingState.samples == 1 && KeyBindingInputState.downs == 0,
                "render frames cannot reroll a shorter delay before the chosen delay expires");
        TimerUtil.elapsed = 100;
        tick(mod);
        check(AutoClickerTimingState.samples == 1 && KeyBindingInputState.downs == 1 && KeyBindingInputState.ups == 1,
                "one mouse click is emitted when the selected delay expires");
        Slot.index = 2;
        tick(mod);
        check(AutoClickerTimingState.samples == 2 && KeyBindingInputState.downs == 1,
                "the next click gets its own delay only after the previous click");
        TimerUtil.elapsed = 1;
        tick(mod);
        check(KeyBindingInputState.downs == 2 && KeyBindingInputState.ups == 2,
                "the next sampled interval is honored");

        reset();
        mod = new InventoryFill();
        KeyBindingInputState.held = false;
        tick(mod);
        check(AutoClickerTimingState.samples == 0 && KeyBindingInputState.downs == 0,
                "inactive input does not consume a timing sample");
        KeyBindingInputState.held = true;
        GuiScreen.container = false;
        tick(mod);
        check(AutoClickerTimingState.samples == 0 && KeyBindingInputState.downs == 0,
                "non-container screens do not consume a timing sample");
        GuiScreen.container = true;
        KeyboardInput.shift = false;
        tick(mod);
        check(AutoClickerTimingState.samples == 0 && KeyBindingInputState.downs == 0,
                "released shift does not consume a timing sample");

        reset();
        mod = new InventoryFill();
        Field cps = InventoryFill.class.getDeclaredField("cpsValue");
        cps.setAccessible(true);
        ((NumberValue)cps.get(mod)).value = 20;
        tick(mod);
        check(AutoClickerTimingState.samples == 1 && KeyBindingInputState.downs == 0,
                "the maximum displayed CPS does not disable pacing");
        TimerUtil.elapsed = 99;
        tick(mod);
        check(KeyBindingInputState.downs == 0 && AutoClickerTimingState.samples == 1,
                "maximum CPS still waits for the selected interval");
        TimerUtil.elapsed = 100;
        tick(mod);
        check(KeyBindingInputState.downs == 1 && KeyBindingInputState.ups == 1,
                "maximum CPS permits the click after the interval");

        reset();
        mod = new InventoryFill();
        Slot.valid = false;
        tick(mod);
        TimerUtil.elapsed = 100;
        tick(mod); tick(mod);
        check(AutoClickerTimingState.samples == 1 && KeyBindingInputState.downs == 0,
                "hovering no usable slot does not consume a new sample");
        Slot.valid = true;
        tick(mod);
        check(KeyBindingInputState.downs == 1, "an eligible slot can use the elapsed interval");

        reset();
        mod = new InventoryFill();
        cps = InventoryFill.class.getDeclaredField("cpsValue");
        cps.setAccessible(true);
        tick(mod);
        ((NumberValue)cps.get(mod)).value = 5;
        tick(mod);
        check(AutoClickerTimingState.samples == 1 && AutoClickerTimingState.minimum == 14,
                "changing the slider does not reroll a pending interval");
        TimerUtil.elapsed = 100;
        tick(mod);
        Slot.index = 2;
        tick(mod);
        check(AutoClickerTimingState.samples == 2 && AutoClickerTimingState.minimum == 4
                        && AutoClickerTimingState.maximum == 6,
                "the next interval uses the updated slider setting");
        System.out.println("InventoryFill pacing: " + checks + " deterministic assertions passed (GUI/timer doubles)");
    }
}
