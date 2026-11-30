import func.skidline.RectData;
import gg.vape.Vape;
import gg.vape.input.MouseInput;
import gg.vape.manager.ModManager;
import gg.vape.manager.ValueManager;
import gg.vape.module.Category;
import gg.vape.module.Mod;
import gg.vape.module.none.ClientSettings;
import gg.vape.ui.click.GuiMouseEvent;
import gg.vape.ui.click.MouseButton;
import gg.vape.ui.click.MousePosition;
import gg.vape.ui.click.component.DropdownSelectComponent;
import gg.vape.ui.click.component.DropdownSelectOptionComponent;
import gg.vape.ui.click.component.GuiComponent;
import gg.vape.ui.click.component.GuiComponentContract;
import gg.vape.ui.click.component.PanelComponent;
import gg.vape.ui.click.component.module.ModuleComponent;
import gg.vape.ui.click.component.value.BooleanToggleComponent;
import gg.vape.ui.click.component.value.CompactListValueComponent;
import gg.vape.ui.click.component.value.EntityTargetFilterComponent;
import gg.vape.ui.click.component.value.FloatingValueDropdownLayer;
import gg.vape.ui.click.component.value.ListValueComponent;
import gg.vape.ui.click.component.value.NumberSliderComponent;
import gg.vape.ui.click.component.value.NumberSliderInputHandle;
import gg.vape.ui.click.component.value.RandomRangeSliderComponent;
import gg.vape.ui.click.component.value.StringValueTextInputComponent;
import gg.vape.ui.click.frame.Frame;
import gg.vape.ui.click.frame.PopupFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitableCategory;
import gg.vape.ui.click.frame.impl.inevitable.InevitableFrameStack;
import gg.vape.ui.click.frame.impl.inevitable.InevitableModuleFrame;
import gg.vape.ui.click.frame.impl.inevitable.InevitablePanelStyle;
import gg.vape.ui.click.frame.impl.inevitable.InevitableRenderScope;
import gg.vape.ui.font.FontManager;
import gg.vape.ui.font.FontOption;
import gg.vape.ui.font.FontSelector;
import gg.vape.ui.font.SmoothFontRenderer;
import gg.vape.unmap.ModeOption;
import gg.vape.unmap.ModeSelection;
import gg.vape.unmap.PropertyContainer;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.RenderUtils;
import gg.vape.value.BooleanValue;
import gg.vape.value.EntityTargetFilterValue;
import gg.vape.value.OptionalLimitValue;
import gg.vape.value.ModeValue;
import gg.vape.value.NumberValue;
import gg.vape.value.RandomValue;
import gg.vape.value.StringValue;
import java.awt.Color;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Real module/value components and popup ownership from the built payload.
 * Only the native, font, mouse and GL boundaries are replaced. This checks
 * rendering calls and input state, not actual pixels or Minecraft behavior.
 */
public final class InevitableSettingsComponentsTest {
    private static int checks;
    private static final RecordingFont FONT = new RecordingFont();

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static void near(double expected, double actual, String message) {
        check(Math.abs(expected - actual) < 0.001, message + ": expected=" + expected + " actual=" + actual);
    }
    private static Object allocate(Class<?> type) throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeClass.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return unsafeClass.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), type);
    }
    private static void setField(Object object, Class<?> owner, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }
    private static Object getField(Object object, Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
    private static void mouse(int x, int y) { RenderUtils.mouse = new MousePosition(x, y); }
    private static GuiMouseEvent click(int x, int y) {
        mouse(x, y);
        return new GuiMouseEvent(x, y, MouseButton.LEFT_CLICK);
    }
    private static final class TextCall {
        final String text;
        final int color;
        TextCall(String text, int color) { this.text = text; this.color = color; }
    }
    private static final class RecordingFont extends SmoothFontRenderer {
        final List<TextCall> calls = new ArrayList<TextCall>();
        String throwOn;
        @Override public void i(String text, double x, double y, Color color) {}
        @Override public void g(String text, double x, double y, int color) {}
        @Override public void O(String text, double x, double y, int color, boolean shadow) {
            if (text.equals(this.throwOn)) throw new IllegalStateException("simulated font error");
            calls.add(new TextCall(text, color));
        }
        @Override public double R(String text, boolean bold) { return 6.0; }
        @Override public double Y(String text, boolean bold) { return text.length() * 3.5; }
        @Override public void t(String text, double x, double y, Color from, Color to, boolean shadow) {}
        @Override public void V(String text, double x, double y, Color color, boolean shadow) {}
        void clear() { calls.clear(); }
        boolean saw(String text) {
            for (TextCall call : calls) if (call.text.equals(text)) return true;
            return false;
        }
        int colorOf(String text) {
            for (TextCall call : calls) if (call.text.equals(text)) return call.color;
            throw new AssertionError("missing text: " + text);
        }
    }
    private static final class RecordingFonts extends FontManager {
        @Override public SmoothFontRenderer Y() { return FONT; }
        @Override public SmoothFontRenderer Y(double scale) { return FONT; }
        @Override public SmoothFontRenderer W(double scale, boolean bold) { return FONT; }
    }
    private static final class HeadlessVape extends Vape {
        @Override public void saveAndStop() {} // no profile I/O in this test
    }
    private static final class HeadlessSettings extends gg.vape.config.ClientSettings {
        @Override public double getGuiScaleFactor() { return 1.0; }
    }
    private static final class TestFloatingLayer extends FloatingValueDropdownLayer<ListValueComponent> {
        TestFloatingLayer(ListValueComponent source) { super(source); }
        @Override public void refreshContents() {}
    }
    private static void initialize() throws Exception {
        Vape vape = (Vape)allocate(HeadlessVape.class);
        Vape.INSTANCE = vape;
        setField(vape, Vape.class, "fontManager", new RecordingFonts());
        setField(vape, Vape.class, "fontSelector", new FontSelector());
        setField(vape, Vape.class, "valueManager", new ValueManager());
        setField(vape, Vape.class, "clientSettings", new HeadlessSettings());
        setField(vape, Vape.class, "modManager", new ModManager());
        ClientSettings settings = (ClientSettings)allocate(ClientSettings.class);
        ClientSettings.INSTANCE = settings;
        ClientSettings.inevitableStack = new InevitableFrameStack();
        setField(settings, ClientSettings.class, "activeStack", ClientSettings.inevitableStack);
        ClientSettings.UI_EXECUTOR.runPending(); // bind popup cleanup to this test's UI thread
    }
    private static boolean hasShape(String kind, Color color) {
        for (GuiRenderPrimitives.Shape shape : GuiRenderPrimitives.shapes) {
            if (shape.kind.equals(kind) && shape.color.equals(color)) return true;
        }
        return false;
    }
    private static DropdownSelectOptionComponent option(PanelComponent panel, String label) {
        for (GuiComponent child : panel.f()) {
            if (child instanceof DropdownSelectOptionComponent && ((DropdownSelectOptionComponent)child).getLabel().equals(label)) {
                return (DropdownSelectOptionComponent)child;
            }
        }
        throw new AssertionError("missing option " + label);
    }
    private static PanelComponent content(PopupFrame popup) {
        return (PanelComponent)popup.D$src$Lgg_vape_ui_click_component_GuiComponent_$srx612();
    }

    @SuppressWarnings("unchecked")
    private static void testModuleSettings() throws Exception {
        InevitableFrameStack stack = ClientSettings.inevitableStack;
        InevitableModuleFrame panel = new InevitableModuleFrame(InevitableCategory.COMBAT);
        panel.M(100.0, 100.0);
        stack.addPanel(panel);
        Mod mod = new Mod("Harness", 0, Category.COMBAT);
        ModeOption alpha = new ModeOption("Alpha");
        ModeOption beta = new ModeOption("Beta");
        beta.putProperty(PropertyContainer.NEW_BADGE, true);
        beta.putProperty(PropertyContainer.BETA_BADGE, true);
        ModeValue mode = ModeValue.create(mod, "Mode", alpha, alpha, beta);
        BooleanValue enabled = BooleanValue.create(mod, "Enable extra", true);
        NumberValue number = NumberValue.create(mod, "Speed", "0.0", "", 0, 3, 10, 1);
        RandomValue range = RandomValue.createWithIncrement(mod, "Range", "0.0", "", 0, 2, 8, 10, 1);
        BooleanValue betaOnly = BooleanValue.create(mod, "Beta only", false);
        StringValue text = StringValue.create(mod, "Text", "initial");
        mode.setPersistenceSuppressed(true);
        enabled.setPersistenceSuppressed(true);
        number.setPersistenceSuppressed(true);
        range.setPersistenceSuppressed(true);
        betaOnly.setPersistenceSuppressed(true);
        text.setPersistenceSuppressed(true);
        enabled.addDependentValues(number);
        mode.addActiveMode(betaOnly, beta);
        mod.addValue(mode, enabled, number, range, betaOnly, text);
        ModuleComponent row = new ModuleComponent(panel, mod);
        panel.h(row, "wrap");
        row.expandValueComponents();
        panel.H(true);
        check(row.getValueComponents().size() == 6, "real module creates all six value editors");
        DropdownSelectComponent<ModeSelection> dropdown = null;
        BooleanToggleComponent toggle = null;
        GuiComponent betaEditor = null;
        NumberSliderComponent slider = null;
        RandomRangeSliderComponent rangeSlider = null;
        StringValueTextInputComponent textInput = null;
        for (GuiComponent editor : row.getValueComponents()) {
            check(editor.getParentFrameComponent() == panel && panel.f().contains(editor), "value editor is a panel sibling");
            check(editor.V$src$Z$1xhop3l() == (editor.getBoundValue() != betaOnly), "expanded editor respects mode visibility");
            if (editor instanceof DropdownSelectComponent) dropdown = (DropdownSelectComponent<ModeSelection>)editor;
            if (editor instanceof BooleanToggleComponent && editor.getBoundValue() == enabled) toggle = (BooleanToggleComponent)editor;
            if (editor.getBoundValue() == betaOnly) betaEditor = editor;
            if (editor instanceof NumberSliderComponent) slider = (NumberSliderComponent)editor;
            if (editor instanceof RandomRangeSliderComponent) rangeSlider = (RandomRangeSliderComponent)editor;
            if (editor instanceof StringValueTextInputComponent) textInput = (StringValueTextInputComponent)editor;
        }
        check(dropdown != null && toggle != null && slider != null && rangeSlider != null && betaEditor != null && textInput != null, "expected editor types");
        check(InevitablePanelStyle.isModuleEditorOwner(dropdown), "dropdown resolves module owner");
        check(InevitablePanelStyle.isModuleEditor(dropdown), "module theme applies during render scope");
        check(InevitablePanelStyle.isModuleValueRow(dropdown), "top-level value receives inset row");
        check(!InevitablePanelStyle.isModuleValueRow(row), "module header is not a value card");
        check(slider.getDisabledOverlayColor().equals(InevitablePanelStyle.VALUE_CHILD_BACKGROUND), "conditional child retains its own background");
        near(27.0, dropdown.C(), "module dropdown's themed height");
        InevitableRenderScope.setActive(false);
        check(InevitablePanelStyle.isModuleEditorOwner(dropdown) && !InevitablePanelStyle.isModuleEditor(dropdown),
                "ownership works for layout while styling remains scoped to rendering");
        GuiRenderPrimitives.clear();
        dropdown.H();
        check(hasShape("legacy-control", GuiComponentContract.J.i), "out-of-scope render uses the legacy drawing path");
        InevitableRenderScope.setActive(true);
        GuiRenderPrimitives.clear();
        FONT.clear();
        dropdown.H();
        check(hasShape("rounded", InevitablePanelStyle.CONTROL_BACKGROUND), "themed dropdown draws rounded dark control");
        check(FONT.saw("Mode") && FONT.saw("Alpha"), "themed dropdown draws title and value separately");
        check(RenderUtils.depth == 0, "trigger restores its clip");
        RenderUtils.m(0, 0, 10, 10);
        FONT.throwOn = "Mode";
        try {
            dropdown.H();
            throw new AssertionError("trigger font exception was not raised");
        } catch (IllegalStateException expected) {
            check(RenderUtils.depth == 1, "trigger restores nested clip after a font error");
        } finally {
            FONT.throwOn = null;
            RenderUtils.T();
        }

        int triggerX = (int)dropdown.G$src$D$1b2f02a() + 10;
        int triggerY = (int)dropdown.n() + 10;
        dropdown.setDisabled(true);
        dropdown.dispatchMouseEvent(click(triggerX, triggerY));
        check(!dropdown.isExpanded(), "disabled dropdown ignores input");
        dropdown.setDisabled(false);
        dropdown.dispatchMouseEvent(click(triggerX, triggerY));
        PopupFrame popup = dropdown.getPopupFrame();
        check(popup != null && dropdown.isExpanded(), "mouse dispatch opens the real popup");
        check(ClientSettings.activeComponent == dropdown, "opening the popup captures active component");
        check(stack.Y().contains(popup) && panel.s$src$Ljava_util_ArrayList_$1a2240q().contains(popup), "popup registered with stack and owner");
        near(dropdown.n() + dropdown.L() - 3.0, popup.n(), "themed popup follows taller trigger");
        popup.H(true); // the normal frame pass lays out the popup after positioning
        PanelComponent options = content(popup);
        check(options.isShowDisabledOverlay(), "themed popup has its own background");
        check(options.getOutlineColor().equals(InevitablePanelStyle.BORDER), "themed popup has neutral outline");
        DropdownSelectOptionComponent first = option(options, "Alpha");
        DropdownSelectOptionComponent second = option(options, "Beta");
        check(first.isSelected() && !second.isSelected(), "current mode is marked selected");
        near(15.0, first.L(), "themed popup option height");
        check(InevitablePanelStyle.isModuleEditor(first), "option follows popup ownership to module");
        check(!InevitablePanelStyle.isModuleValueRow(first), "popup option is not a top-level value card");
        GuiRenderPrimitives.clear();
        FONT.clear();
        first.H();
        check(hasShape("rounded", InevitablePanelStyle.ACTIVE_BACKGROUND), "selected option receives highlight");
        check(FONT.colorOf("Alpha") == InevitablePanelStyle.ACTIVE_TEXT.getRGB(), "selected text contrasts with highlight");
        second.setTextColor(Color.MAGENTA);
        FONT.clear();
        second.H();
        check(FONT.colorOf("Beta") == Color.MAGENTA.getRGB(), "custom unselected option color is preserved");
        check(FONT.saw("New!") && FONT.saw("Beta"), "option badges are retained");
        check(RenderUtils.depth == 0, "option and badge clipping is balanced");
        RenderUtils.m(0, 0, 10, 10);
        FONT.throwOn = "Alpha";
        try {
            first.H();
            throw new AssertionError("font exception was not raised");
        } catch (IllegalStateException expected) {
            check(RenderUtils.depth == 1, "option restores nested clip even when text rendering throws");
        } finally {
            FONT.throwOn = null;
            RenderUtils.T();
        }
        check(RenderUtils.depth == 0 && RenderUtils.maximumDepth >= 2, "outer clip remains intact");

        PanelComponent nestedContent = new PanelComponent(40.0, 20.0);
        PopupFrame nestedPopup = ClientSettings.createPopup(first, nestedContent, PopupFrame.class);
        DropdownSelectOptionComponent nestedOption = new DropdownSelectOptionComponent("Nested");
        nestedContent.h(nestedOption, "wrap");
        check(InevitablePanelStyle.isModuleEditor(nestedOption), "nested popup inherits the module theme");
        check(stack.Y().contains(nestedPopup), "nested popup is registered");
        int optionX = (int)second.G$src$D$1b2f02a() + 8;
        int optionY = (int)second.n() + 6;
        options.setHovered(true);
        second.setHovered(true);
        popup.dispatchMouseEvent(click(optionX, optionY));
        check(mode.getValue() == beta, "popup mouse dispatch changes the real bound mode");
        check(betaEditor.V$src$Z$1xhop3l(), "selecting a mode reveals its dependent editor");
        check(!dropdown.isExpanded() && ClientSettings.activeComponent == null, "selection closes popup and clears focus");
        check(!stack.Y().contains(popup) && !stack.Y().contains(nestedPopup), "selection removes the nested popup tree");

        dropdown.dispatchMouseEvent(click(triggerX, triggerY));
        PopupFrame reopened = dropdown.getPopupFrame();
        check(option(content(reopened), "Beta").isSelected(), "reopening highlights the newly selected mode");
        row.collapseValueComponents();
        check(!dropdown.isExpanded() && !stack.Y().contains(reopened), "collapsing module closes its popup");
        for (GuiComponent editor : row.getValueComponents()) check(!editor.V$src$Z$1xhop3l(), "collapsed editor is hidden");
        row.expandValueComponents();
        panel.H(true);
        check(row.getValueComponents().size() == 6 && mode.getValue() == beta, "re-expansion preserves values without duplicates");
        gg.vape.wrapper.impl.Minecraft.width = 300;
        gg.vape.wrapper.impl.Minecraft.height = 340;
        dropdown.togglePopup();
        PopupFrame constrained = dropdown.getPopupFrame();
        near(150.0 - constrained.A(), constrained.G$src$D$1b2f02a(), "popup clamps to right viewport edge");
        near(Math.floor(dropdown.n() - constrained.L()), constrained.n(), "popup flips above trigger near bottom");
        dropdown.closePopup();
        gg.vape.wrapper.impl.Minecraft.width = 1600;
        gg.vape.wrapper.impl.Minecraft.height = 900;

        GuiRenderPrimitives.clear();
        toggle.c();
        check(hasShape("rounded", InevitablePanelStyle.ACTIVE_BACKGROUND), "enabled toggle draws neutral switch");
        check(toggle.isShowDisabledOverlay(), "toggle restores overlay state after rendering children");
        check(slider.V$src$Z$1xhop3l(), "dependent slider initially visible");
        toggle.setReadOnly(true);
        toggle.dispatchMouseEvent(click((int)toggle.G$src$D$1b2f02a() + 6, (int)toggle.n() + 6));
        check(enabled.getEffectiveValue(), "read-only toggle does not modify its bound value");
        toggle.setReadOnly(false);
        toggle.dispatchMouseEvent(click((int)toggle.G$src$D$1b2f02a() + 6, (int)toggle.n() + 6));
        check(!enabled.getEffectiveValue() && !slider.V$src$Z$1xhop3l(), "toggle click hides dependent setting");
        toggle.dispatchMouseEvent(click((int)toggle.G$src$D$1b2f02a() + 6, (int)toggle.n() + 6));
        check(enabled.getEffectiveValue() && slider.V$src$Z$1xhop3l(), "second toggle click restores dependent setting");

        GuiRenderPrimitives.clear();
        slider.H();
        check(hasShape("rounded", InevitablePanelStyle.TRACK), "number slider draws themed track");
        RectData numberBounds = (RectData)getField(slider, NumberSliderComponent.class, "handleBounds");
        check(numberBounds.e() > 0.0, "themed number slider still updates hit bounds");
        int sx = (int)(numberBounds.o() + numberBounds.e() / 2.0);
        int sy = (int)(numberBounds.W() + numberBounds.R() / 2.0);
        MouseInput.down = true;
        slider.g(click(sx, sy));
        check(slider.isDragging(), "number slider begins dragging");
        mouse(sx + 20, sy);
        slider.H();
        check(number.getValue() > 3.0, "dragging themed number slider updates its bound value");
        MouseInput.down = false;
        slider.H();
        check(!slider.isDragging(), "number slider releases dragging");
        NumberSliderInputHandle numberInput = null;
        for (GuiComponent child : slider.f()) if (child instanceof NumberSliderInputHandle) numberInput = (NumberSliderInputHandle)child;
        check(numberInput != null, "number slider keeps editable input child");
        numberInput.setText("7.0");
        numberInput.submit();
        near(7.0, number.getValue(), "numeric input remains editable");

        GuiRenderPrimitives.clear();
        rangeSlider.H();
        check(hasShape("rounded", InevitablePanelStyle.TRACK), "range slider draws themed track");
        RectData minBounds = (RectData)getField(rangeSlider, RandomRangeSliderComponent.class, "minimumHandleBounds");
        RectData maxBounds = (RectData)getField(rangeSlider, RandomRangeSliderComponent.class, "maximumHandleBounds");
        check(minBounds.e() > 0.0 && maxBounds.e() > 0.0, "range slider keeps both input bounds");
        int rx = (int)(minBounds.o() + minBounds.e() / 2.0);
        int ry = (int)(minBounds.W() + minBounds.R() / 2.0);
        double oldMinimum = range.getMinimumValue();
        MouseInput.down = true;
        rangeSlider.g(click(rx, ry));
        mouse(rx + 20, ry);
        rangeSlider.H();
        check(range.getMinimumValue() > oldMinimum && range.getMinimumValue() <= range.getMaximumValue(), "range drag changes minimum and respects maximum");
        MouseInput.down = false;
        rangeSlider.H();

        textInput.requestFocus();
        check(ClientSettings.activeComponent == textInput, "string editor can take focus");
        String longText = "a deliberately long literal string that exceeds the width of this editor";
        textInput.setText(longText);
        check(longText.equals(text.getValue()), "string editing updates the bound value");
        textInput.submit();
        check(ClientSettings.activeComponent == null, "submitting the string editor clears focus");
        GuiRenderPrimitives.clear();
        FONT.clear();
        textInput.H();
        check(hasShape("rounded", InevitablePanelStyle.CONTROL_BACKGROUND), "string editor draws a themed field");
        check(FONT.saw(longText) && RenderUtils.depth == 0, "long literal string is drawn with a balanced clip");
        boolean translationWasDisabled = FontOption.isTranslationDisabled();
        RenderUtils.m(0, 0, 10, 10);
        FONT.throwOn = longText;
        try {
            textInput.H();
            throw new AssertionError("string font exception was not raised");
        } catch (IllegalStateException expected) {
            check(RenderUtils.depth == 1, "string editor restores nested clip after a font error");
            check(FontOption.isTranslationDisabled() == translationWasDisabled, "string editor restores translation scope after error");
        } finally {
            FONT.throwOn = null;
            RenderUtils.T();
        }

        OptionalLimitValue list = OptionalLimitValue.create(mod, "items", "Items", Color.WHITE);
        ListValueComponent listComponent = new ListValueComponent(list);
        panel.h(listComponent, "wrap");
        panel.H(true);
        GuiRenderPrimitives.clear();
        listComponent.H();
        check(hasShape("rounded", InevitablePanelStyle.CONTROL_BACKGROUND), "list setting draws a themed control");
        listComponent.dispatchPrimaryClick();
        check(listComponent.isExpanded(), "list setting opens its real floating editor");
        Frame realListLayer = null;
        for (Frame frame : stack.Y()) {
            if (frame instanceof FloatingValueDropdownLayer
                    && ((FloatingValueDropdownLayer<?>)frame).getSourceComponent() == listComponent) realListLayer = frame;
        }
        check(realListLayer != null, "floating list editor is registered on the owning stack");
        stack.closeEditorTree(listComponent);
        check(!listComponent.isExpanded() && !stack.Y().contains(realListLayer), "editor cleanup closes the floating list");
        EntityTargetFilterComponent target = new EntityTargetFilterComponent(new EntityTargetFilterValue(mod, "Targets"));
        panel.h(target, "wrap");
        panel.H(true);
        GuiRenderPrimitives.clear();
        target.H();
        check(hasShape("rounded", InevitablePanelStyle.CONTROL_BACKGROUND), "target setting draws a themed control");
        target.dispatchPrimaryClick();
        Frame targetLayer = null;
        for (Frame frame : stack.Y()) {
            if (frame instanceof FloatingValueDropdownLayer
                    && ((FloatingValueDropdownLayer<?>)frame).getSourceComponent() == target) targetLayer = frame;
        }
        check(target.isExpanded() && targetLayer != null, "target filter opens its real floating editor");
        boolean foundTargetToggle = false;
        for (GuiComponent child : targetLayer.f()) {
            if (child instanceof BooleanToggleComponent) {
                foundTargetToggle = true;
                check(InevitablePanelStyle.isModuleEditor(child), "target editor toggle follows floating ownership");
            }
        }
        check(foundTargetToggle, "target editor retains its toggles");
        stack.closeEditorTree(target);
        check(!target.isExpanded() && !stack.Y().contains(targetLayer), "editor cleanup closes the target filter");
        BooleanValue compactValue = BooleanValue.create(mod, "Compact list", true);
        compactValue.setPersistenceSuppressed(true);
        compactValue.setCompactListValue(list);
        BooleanToggleComponent compactToggle = new BooleanToggleComponent(compactValue);
        panel.h(compactToggle, "wrap");
        panel.H(true);
        CompactListValueComponent compact = compactToggle.getCompactListComponent();
        check(compact != null && InevitablePanelStyle.isModuleEditor(compact), "compact child inherits module theme");
        GuiRenderPrimitives.clear();
        compactToggle.c();
        int rowIndex = -1, childIndex = -1;
        for (int i = 0; i < GuiRenderPrimitives.shapes.size(); i++) {
            GuiRenderPrimitives.Shape shape = GuiRenderPrimitives.shapes.get(i);
            if (shape.kind.equals("rounded") && shape.color.equals(compactToggle.getDisabledOverlayColor())) rowIndex = i;
            if (shape.kind.equals("rounded") && shape.color.equals(InevitablePanelStyle.CONTROL_BACKGROUND)
                    && Math.abs(shape.x - compact.G$src$D$1b2f02a()) < 0.001) childIndex = i;
        }
        check(rowIndex >= 0 && childIndex > rowIndex, "compact control is drawn after its parent background");
        compact.dispatchPrimaryClick();
        check(compact.isExpanded(), "compact child can still open its list editor");
        stack.closeEditorTree(compactToggle);
        check(!compact.isExpanded(), "parent cleanup closes its compact list editor");
        TestFloatingLayer floating = new TestFloatingLayer(listComponent);
        DropdownSelectOptionComponent floatingOption = new DropdownSelectOptionComponent("Floating");
        floating.h(floatingOption, "wrap");
        check(InevitablePanelStyle.isModuleEditor(floatingOption), "floating editor follows source ownership");
        PanelComponent floatingContent = new PanelComponent(40, 20);
        PopupFrame floatingPopup = ClientSettings.createPopup(floatingOption, floatingContent, PopupFrame.class);
        DropdownSelectOptionComponent floatingNested = new DropdownSelectOptionComponent("Floating nested");
        floatingContent.h(floatingNested, "wrap");
        check(InevitablePanelStyle.isModuleEditor(floatingNested), "popup on floating editor follows the full owner chain");
        stack.closePopupTree(floatingPopup);
    }

    private static void testLongMenu() {
        InevitableModuleFrame panel = new InevitableModuleFrame(InevitableCategory.UTILITY);
        panel.M(300, 50);
        ClientSettings.inevitableStack.addPanel(panel);
        ModeOption[] entries = new ModeOption[20];
        for (int i = 0; i < entries.length; i++) entries[i] = new ModeOption("Option " + i);
        ModeValue mode = ModeValue.create(null, "Long menu", entries[0], entries);
        mode.setPersistenceSuppressed(true);
        DropdownSelectComponent<ModeSelection> dropdown = new DropdownSelectComponent<ModeSelection>(mode);
        panel.h(dropdown, "wrap");
        panel.H(true);
        dropdown.togglePopup();
        PopupFrame popup = dropdown.getPopupFrame();
        popup.H(true);
        PanelComponent options = content(popup);
        near(120.0, options.L(), "long menu retains its bounded viewport");
        check(options.k$src$Z$if6xeb(), "long menu enables scrolling");
        DropdownSelectOptionComponent last = option(options, "Option 19");
        options.b(-10000.0);
        check(!last.isChildRenderingSuppressed() && last.n() >= options.n()
                && last.n() + last.L() <= options.n() + options.L(), "last option becomes reachable after scrolling");
        options.setHovered(true);
        last.setHovered(true);
        popup.dispatchMouseEvent(click((int)last.G$src$D$1b2f02a() + 8, (int)last.n() + 6));
        check(mode.getValue() == entries[19] && !dropdown.isExpanded(), "scrolled option remains selectable");
    }

    private static void testLegacyIsolation() {
        Frame legacy = new Frame() { @Override public String getName() { return "legacy-test"; } };
        legacy.M(30, 30);
        legacy.t(true, false);
        ClientSettings.inevitableStack.q(legacy);
        ModeOption first = new ModeOption("First");
        ModeOption second = new ModeOption("Second");
        ModeValue mode = ModeValue.create(null, "Legacy", first, first, second);
        mode.setPersistenceSuppressed(true);
        DropdownSelectComponent<ModeSelection> dropdown = new DropdownSelectComponent<ModeSelection>(mode);
        legacy.h(dropdown, "wrap");
        legacy.H(true);
        check(!InevitablePanelStyle.isModuleEditorOwner(dropdown), "non-module frame does not inherit module styling");
        near(20.0, dropdown.C(), "legacy dropdown height remains unchanged");
        GuiRenderPrimitives.clear();
        FONT.clear();
        dropdown.H();
        check(!hasShape("rounded", InevitablePanelStyle.CONTROL_BACKGROUND), "legacy dropdown does not draw module control");
        check(FONT.saw("Legacy - First"), "legacy dropdown retains single-line text");
        dropdown.togglePopup();
        PopupFrame popup = dropdown.getPopupFrame();
        PanelComponent options = content(popup);
        check(!options.isShowDisabledOverlay(), "legacy popup keeps its default overlay state");
        check(options.getOutlineColor() == null, "legacy popup keeps its default outline");
        check(options.getDisabledOverlayColor().equals(GuiComponentContract.J.R), "legacy popup keeps its default color");
        DropdownSelectOptionComponent firstOption = option(options, "First");
        near(12.0, firstOption.L(), "legacy popup option height unchanged");
        check(!InevitablePanelStyle.isModuleEditor(firstOption), "legacy popup option is not themed");
        GuiRenderPrimitives.clear();
        firstOption.H();
        check(!hasShape("rounded", InevitablePanelStyle.ACTIVE_BACKGROUND), "legacy selected option has no themed highlight");
        dropdown.closePopup();
        check(!ClientSettings.inevitableStack.Y().contains(popup), "legacy popup still closes");
    }

    public static void main(String[] args) throws Exception {
        initialize();
        boolean previous = InevitableRenderScope.setActive(true);
        try {
            testModuleSettings();
            testLongMenu();
            testLegacyIsolation();
            InevitableRenderScope.setActive(false);
            check(!InevitablePanelStyle.isModuleEditor(null), "theme is inactive outside render scope");
            check(RenderUtils.depth == 0 && RenderUtils.clipsStarted == RenderUtils.clipsEnded, "all clips are restored");
            System.out.println("Inevitable production settings rendering and interaction checks passed ("
                    + checks + " assertions; native/GL doubles, no live pixels)");
        } finally {
            InevitableRenderScope.setActive(previous);
            MouseInput.down = false;
        }
    }
}
