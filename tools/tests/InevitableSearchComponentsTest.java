import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.GuiMouseEvent;
import gg.vape.ui.click.MouseButton;
import gg.vape.ui.click.component.GlyphIconComponent;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.input.SmallTextInputComponent;
import gg.vape.ui.click.frame.impl.inevitable.InevitablePanelHeader;
import gg.vape.ui.click.frame.impl.inevitable.InevitableRenderScope;
import gg.vape.ui.click.frame.impl.inevitable.InevitableSearchFrame;

/** Real component geometry and dispatch without a Minecraft or OpenGL runtime. */
public final class InevitableSearchComponentsTest {
    private static int checks;

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static void near(double expected, double actual, String message) {
        check(Math.abs(expected - actual) < 0.0001,
                message + ": expected=" + expected + " actual=" + actual);
    }

    public static void main(String[] args) {
        // The normal GUI render scope supplies the neutral accent during construction.
        boolean previousScope = InevitableRenderScope.setActive(true);
        try {
            InevitableSearchFrame frame = new InevitableSearchFrame();
            check(!frame.V$src$Z$1xhop3l(), "search starts hidden until its GUI opens");
            frame.M(638.0, 5.0);
            SmallTextInputComponent input = null;
            GlyphIconComponent close = null;
            InevitablePanelHeader handle = null;
            for (GuiComponent child : frame.f()) {
                if (child instanceof SmallTextInputComponent) input = (SmallTextInputComponent)child;
                if (child instanceof GlyphIconComponent) close = (GlyphIconComponent)child;
                if (child instanceof InevitablePanelHeader) handle = (InevitablePanelHeader)child;
            }
            check(input != null && close != null && handle != null, "all controls are present");
            check(handle.w$src$Lgg_vape_ui_click_frame_Frame_$y4htd0() == frame, "handle belongs to search frame");
            check("newclose".equals(close.getIconResource()) && !input.f().contains(close),
                    "close is a separate sibling of the input");
            check(!input.getActionButton().V$src$Z$1xhop3l(), "unused input action is hidden");
            near(150.0, frame.A(), "frame width");
            near(22.0, frame.L(), "frame height");
            near(16.0, handle.A(), "handle width");
            near(114.0, input.A(), "input width");
            near(20.0, close.A(), "close width");
            near(638.0, handle.G$src$D$1b2f02a(), "handle x");
            near(654.0, input.G$src$D$1b2f02a(), "input x");
            near(768.0, close.G$src$D$1b2f02a(), "close x");
            near(5.0, input.n(), "input y");
            near(5.0, close.n(), "close y");
            check(handle.D(645, 16) && !handle.D(680, 16), "drag region does not cover input");

            // Simulate the focused-input dispatch followed by frame dispatch.
            // Hover state normally comes from rendering, which this test does not run.
            final int[] clicked = {0};
            close.setClickListener(() -> clicked[0]++);
            frame.t(true, false);
            input.requestFocus();
            close.setHovered(true);
            GuiMouseEvent closeClick = new GuiMouseEvent(778, 16, MouseButton.LEFT_CLICK);
            input.dispatchMouseEvent(closeClick);
            check(ClientSettings.activeComponent == null, "outside click releases input focus");
            frame.dispatchMouseEvent(closeClick);
            check(clicked[0] == 1, "close receives one click after focus is released");
            close.setHovered(false);
            input.setHovered(true);
            frame.dispatchMouseEvent(new GuiMouseEvent(680, 16, MouseButton.LEFT_CLICK));
            check(ClientSettings.activeComponent == input, "clicking the input focuses it");
            ClientSettings.activeComponent = null;
            frame.M(100.0, 60.0);
            near(100.0, handle.G$src$D$1b2f02a(), "relocated handle x");
            near(116.0, input.G$src$D$1b2f02a(), "relocated input x");
            near(230.0, close.G$src$D$1b2f02a(), "relocated close x");
            near(60.0, close.n(), "relocated row y");
            System.out.println("Inevitable search production-component geometry and dispatch passed ("
                    + checks + " assertions; no Minecraft/OpenGL runtime)");
        } finally {
            InevitableRenderScope.setActive(previousScope);
        }
    }
}
