import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.input.SmallTextInputComponent;
import gg.vape.ui.click.frame.impl.inevitable.InevitableActionRow;
import gg.vape.ui.click.frame.impl.inevitable.InevitableSearchFrame;

/** Real search-frame controller with headless input and layout doubles. */
public final class InevitableSearchFrameTest {
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    public static void main(String[] args) {
        InevitableSearchFrame frame = new InevitableSearchFrame();
        SmallTextInputComponent input = null;
        InevitableActionRow close = null;
        for (GuiComponent child : frame.f()) {
            if (child instanceof SmallTextInputComponent) input = (SmallTextInputComponent)child;
            if (child instanceof InevitableActionRow) close = (InevitableActionRow)child;
        }
        check(input != null && close != null, "search input and clear action are present");
        input.setText("block esp"); frame.A$src$V$4ceaf0();
        check(ClientSettings.INSTANCE.query.equals("block esp") && ClientSettings.INSTANCE.applies == 1,
                "typing publishes the query");
        frame.focus(); frame.focus(); frame.A$src$V$4ceaf0();
        check(input.getText().equals("block esp") && ClientSettings.INSTANCE.applies == 1 && input.focuses == 2,
                "refocusing preserves text and does not republish unchanged input");
        input.setText("blockesp"); frame.A$src$V$4ceaf0();
        check(ClientSettings.INSTANCE.query.equals("blockesp") && ClientSettings.INSTANCE.applies == 2,
                "editing publishes the new query");
        close.click(); check(ClientSettings.INSTANCE.closes == 1, "clear-and-close invokes the controller");
        frame.reset(); frame.A$src$V$4ceaf0();
        check(input.getText().isEmpty() && ClientSettings.INSTANCE.applies == 2,
                "reset clears the input without republishing stale text");
        System.out.println("Inevitable search-frame focus, filtering and reset checks passed (headless UI doubles)");
    }
}
