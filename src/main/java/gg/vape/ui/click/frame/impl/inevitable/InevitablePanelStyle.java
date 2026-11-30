package gg.vape.ui.click.frame.impl.inevitable;

import gg.vape.Vape;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.module.ModuleComponent;
import gg.vape.ui.click.component.value.FloatingValueDropdownLayer;
import gg.vape.ui.click.frame.Frame;
import gg.vape.ui.click.frame.FrameComponent;
import gg.vape.ui.click.frame.FrameHeaderComponent;
import gg.vape.ui.click.frame.PopupFrame;
import gg.vape.ui.font.SmoothFontRenderer;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.ImageRenderer;
import java.awt.Color;

/** The click GUI's neutral palette; configured HUD colors are not changed. */
public final class InevitablePanelStyle {
    public static final Color BLACK = new Color(18, 19, 22);
    public static final Color WHITE = Color.WHITE;
    public static final Color BORDER = new Color(44, 44, 44);
    public static final Color DISABLED_TEXT = new Color(112, 112, 112);
    public static final Color HOVER_TEXT = new Color(190, 190, 190);
    public static final Color ACTIVE_BACKGROUND = new Color(245, 241, 228);
    public static final Color ACTIVE_TEXT = new Color(25, 25, 25);
    public static final Color HOVER_BACKGROUND = new Color(29, 30, 33);
    public static final Color VALUE_BACKGROUND = new Color(25, 26, 28);
    public static final Color VALUE_CHILD_BACKGROUND = new Color(30, 31, 33);
    public static final Color SETTING_TEXT = new Color(218, 218, 218);
    public static final Color SETTING_MUTED = new Color(145, 145, 145);
    public static final Color CONTROL_BACKGROUND = new Color(37, 38, 40);
    public static final Color CONTROL_HOVER = new Color(47, 48, 50);
    public static final Color CONTROL_BORDER = new Color(66, 66, 66);
    public static final Color TRACK = new Color(70, 70, 70);
    public static final Color SEPARATOR = new Color(255, 255, 255, 28);
    private InevitablePanelStyle() {}

    /** Ownership is also needed during input/layout, outside the render scope. */
    public static boolean isModuleEditorOwner(GuiComponent component) {
        if (component == null) return false;
        Frame frame = component.L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa();
        // Follow nested popups and detached list/target editors back to the
        // module panel. Bound the walk in case of an invalid ownership cycle.
        for (int depth = 0; frame != null && depth < 32; depth++) {
            if (frame instanceof InevitableModuleFrame) return true;
            if (frame instanceof PopupFrame) {
                frame = ((PopupFrame)frame).Q$src$Lgg_vape_ui_click_frame_Frame_$1y8ivjg();
            } else if (frame instanceof FloatingValueDropdownLayer) {
                GuiComponent source = ((FloatingValueDropdownLayer<?>)frame).getSourceComponent();
                frame = source == null ? null : source.L$src$Lgg_vape_ui_click_frame_Frame_$1djx6sa();
            } else {
                return false;
            }
        }
        return false;
    }

    public static boolean isModuleEditor(GuiComponent component) {
        return InevitableRenderScope.isActive() && isModuleEditorOwner(component);
    }

    /** Only top-level inserted value rows get the inset card, not their children. */
    public static boolean isModuleValueRow(GuiComponent component) {
        if (!InevitableRenderScope.isActive() || component == null) return false;
        FrameComponent parent = component.getParentFrameComponent();
        return parent instanceof InevitableModuleFrame && parent.f().contains(component)
                && !(component instanceof ModuleComponent) && !(component instanceof FrameHeaderComponent);
    }

    public static void valueRow(double x, double y, double width, double height, Color background) {
        if (width <= 4.0 || height <= 0.0) return;
        GuiRenderPrimitives.B(x + 2.0, y, width - 4.0, height, background, 1.5f);
        if (height > 4.0) GuiRenderPrimitives.C(x + 3.0, y + 2.0, 0.6, height - 4.0, BORDER);
    }

    public static void control(double x, double y, double width, double height, boolean hovered, boolean expanded) {
        if (width <= 0.0 || height <= 0.0) return;
        GuiRenderPrimitives.B(x, y, width, height, hovered || expanded ? CONTROL_HOVER : CONTROL_BACKGROUND, 3.0f);
        GuiRenderPrimitives.P(x, y, width, height, expanded ? SETTING_MUTED : CONTROL_BORDER, 3.0f, 0.75f, 1.0f);
    }

    public static void chevron(double x, double centerY, boolean expanded, Color color) {
        double direction = expanded ? -1.0 : 1.0;
        GuiRenderPrimitives.u(x - 2.0, centerY - direction, x, centerY + direction, 0.7f, color);
        GuiRenderPrimitives.u(x, centerY + direction, x + 2.0, centerY - direction, 0.7f, color);
    }

    private static Color blend(Color from, Color to, double fraction) {
        double amount = Math.max(0.0, Math.min(1.0, fraction));
        return new Color((int)Math.round(from.getRed() + (to.getRed() - from.getRed()) * amount),
                (int)Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * amount),
                (int)Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * amount));
    }

    public static void toggle(double x, double y, double progress) {
        double amount = Math.max(0.0, Math.min(1.0, progress));
        GuiRenderPrimitives.B(x, y, 13.0, 7.0, blend(TRACK, ACTIVE_BACKGROUND, amount), 3.5f);
        GuiRenderPrimitives.B(x + 1.0 + 6.0 * amount, y + 1.0, 5.0, 5.0,
                blend(WHITE, ACTIVE_TEXT, amount), 2.5f);
    }

    public static void slider(double left, double right, double centerY, double selectedFrom, double selectedTo) {
        if (right <= left) return;
        double from = Math.max(left, Math.min(right, selectedFrom));
        double to = Math.max(from, Math.min(right, selectedTo));
        GuiRenderPrimitives.B(left, centerY - 1.0, right - left, 2.0, TRACK, 1.0f);
        if (to > from) GuiRenderPrimitives.B(from, centerY - 1.0, to - from, 2.0, ACTIVE_BACKGROUND, 1.0f);
    }

    public static void sliderHandle(double centerX, double centerY, double size) {
        double outer = Math.max(6.0, size);
        GuiRenderPrimitives.B(centerX - outer / 2.0, centerY - outer / 2.0, outer, outer, CONTROL_BACKGROUND, (float)(outer / 2.0));
        double inner = Math.max(3.0, outer - 2.0);
        GuiRenderPrimitives.B(centerX - inner / 2.0, centerY - inner / 2.0, inner, inner, ACTIVE_BACKGROUND, (float)(inner / 2.0));
    }

    public static void panel(double x, double y, double width, double height) {
        GuiRenderPrimitives.p(x, y, width, height, BLACK, false, 4.0f, 1.0f, 0.0f, BLACK, 15);
        GuiRenderPrimitives.P(x, y, width, height, BORDER, 4.0f, 0.65f, 1.0f);
    }

    public static void header(String title, String icon, double x, double y, double width, double height) {
        SmoothFontRenderer font = Vape.INSTANCE.getFontManager().W(0.78, true);
        GuiRenderPrimitives.F(icon, x + 10.0, y + height / 2.0, 7.0, 7.0, new Color(145, 145, 145));
        font.d(title, x + 18.0, y + height / 2.0 - font.d(title) / 2.0, WHITE);
        for (int row = 0; row < 3; row++) {
            GuiRenderPrimitives.C(x + width - 9.0, y + height / 2.0 - 3.0 + row * 2.0, 0.8, 0.8, DISABLED_TEXT);
            GuiRenderPrimitives.C(x + width - 6.5, y + height / 2.0 - 3.0 + row * 2.0, 0.8, 0.8, DISABLED_TEXT);
        }
        GuiRenderPrimitives.C(x + 4.0, y + height - 0.5, width - 8.0, 0.35, SEPARATOR);
    }

    public static void row(double x, double y, double width, double height, boolean active, boolean hovered) {
        if (active || hovered) {
            GuiRenderPrimitives.B(x + 4.0, y + 1.5, width - 8.0, height - 3.0,
                    active ? ACTIVE_BACKGROUND : HOVER_BACKGROUND, 3.0f);
        }
    }

    public static void wordmark(double x, double y) {
        // The supplied artwork is cropped without altering its transparent edges.
        ImageRenderer.drawImage(WHITE, (float)x, (float)y, "inevitable-wordmark", 79.74f, 30.0f, false);
    }
}
