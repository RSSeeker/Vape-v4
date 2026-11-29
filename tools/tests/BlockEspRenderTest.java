import gg.vape.event.impl.EventRender3D;
import gg.vape.event.impl.EventRenderTracers3D;
import gg.vape.module.render.Search;
import gg.vape.ui.unmap.SearchBlock;
import gg.vape.unmap.ModeOption;
import gg.vape.utils.datas.SearchResultData;
import gg.vape.utils.processors.SearchProcessor;
import gg.vape.utils.render.BufferedRenderPrimitives;
import gg.vape.utils.render.GuiRenderPrimitives;
import gg.vape.utils.render.RenderBatchState;
import gg.vape.utils.render.RenderUtil;
import gg.vape.utils.render.RenderUtils;
import gg.vape.value.BooleanValue;
import gg.vape.value.ModeValue;
import gg.vape.value.NumberValue;
import gg.vape.wrapper.impl.ForgeVersion;
import java.awt.Color;
import java.lang.reflect.Field;
import java.util.List;

/** Real Search controller and render handlers, with simulated scan results and GL. */
public final class BlockEspRenderTest {
    private static int checks;
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks++; }
    private static Object field(Object object, String name) throws Exception {
        Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(object);
    }
    private static void style(Search search, String name) throws Exception {
        ((ModeValue)field(search, "renderStyle")).setValue((ModeOption)field(search, name));
    }
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        Search search = new Search();
        check(search.getName().equals("Search") && search.values.size() == 5, "existing module identity retained and new controls registered");
        search.onEnable(); check(SearchProcessor.starts == 2, "reuses the near and full Search scanners");
        SearchBlock ore = new SearchBlock(42, new Color(12, 34, 56, 200)); ore.tracers = true;
        SearchBlock disabled = new SearchBlock(43, Color.RED); disabled.enabled.set(false);
        search.addSearchBlock(ore);
        check(search.findSearchBlock(42, -1) == ore, "configured selected block is searchable");
        List<SearchResultData> results = (List<SearchResultData>)field(search, "searchResults");
        results.add(new SearchResultData(1, 2, 3, 42, ore, ore.enabled, 0));
        results.add(new SearchResultData(4, 5, 6, 43, disabled, disabled.enabled, 0));
        results.add(new SearchResultData(7, 8, 9, 0, ore, ore.enabled, 0));
        NumberValue opacity = (NumberValue)field(search, "opacity");
        EventRender3D frame = new EventRender3D();
        search.onRender3D(frame);
        check(RenderBatchState.alphas.size() == 1 && Math.abs(RenderBatchState.alphas.get(0) - 200.0/255.0) < .001,
                "26.2 default instanced outline uses enabled selected block and original alpha");
        opacity.setValue(50); search.onRender3D(frame);
        check(RenderBatchState.alphas.size() == 1 && Math.abs(RenderBatchState.alphas.get(0) - 100.0/255.0) < .001,
                "instanced outline uses opacity multiplier");
        ForgeVersion.version = 5; RenderUtil.reset(); search.onRender3D(frame);
        check(RenderUtil.outlines.size() == 1 && RenderUtil.outlines.get(0).getAlpha() == 100 && RenderUtil.fills.get(0) == null,
                "1.21.11 fallback outline receives the same alpha");
        ForgeVersion.version = 110; style(search, "filledStyle"); RenderUtil.reset(); search.onRender3D(frame);
        check(RenderUtil.outlines.size() == 1 && RenderUtil.outlines.get(0) == null && RenderUtil.fills.get(0).getAlpha() == 25,
                "filled style queues a translucent solid box without an outline");
        style(search, "bothStyle"); RenderUtil.reset(); search.onRender3D(frame);
        check(RenderUtil.outlines.size() == 2 && RenderUtil.outlines.get(0) == null
                        && RenderUtil.fills.get(0).getAlpha() == 25
                        && RenderUtil.outlines.get(1).getAlpha() == 100 && RenderUtil.fills.get(1) == null,
                "both style queues grouped fill and outline from the same scan");
        SearchResultData second = new SearchResultData(10, 11, 12, 42, ore, ore.enabled, 0);
        results.add(second); RenderUtil.reset(); search.onRender3D(frame);
        check(RenderUtil.fills.size() == 4 && RenderUtil.fills.get(0) != null && RenderUtil.fills.get(1) != null
                        && RenderUtil.outlines.get(2) != null && RenderUtil.outlines.get(3) != null,
                "both style groups fills before outlines for batching");
        results.remove(second);
        check(ore.color.getAlpha() == 200, "rendering never mutates configured block colors");
        ((BooleanValue)field(search, "useTracers")).setValue(true);
        BufferedRenderPrimitives.lines.clear(); search.onRender(new EventRenderTracers3D());
        check(BufferedRenderPrimitives.lines.size() == 1 && BufferedRenderPrimitives.lines.get(0).getAlpha() == 100,
                "enabled block tracers inherit opacity");
        GuiRenderPrimitives.buffered = false; RenderUtil.reset(); RenderUtils.used.clear();
        search.onRender3D(frame); search.onRender(new EventRenderTracers3D());
        check(RenderUtil.fills.get(0).getAlpha() == 25 && RenderUtils.used.get(0).getAlpha() == 100,
                "legacy box and tracer paths use opacity");
        opacity.setValue(0); RenderUtil.reset(); RenderUtils.used.clear();
        search.onRender3D(frame); search.onRender(new EventRenderTracers3D());
        check(RenderUtil.outlines.isEmpty() && RenderUtils.used.isEmpty(), "zero opacity hides both boxes and tracers");
        search.onDisable();
        check(SearchProcessor.stops == 2 && results.isEmpty(), "disabling stops both reused scanners and clears results");
        System.out.println("Block ESP: " + checks + " headless controller/render assertions passed");
    }
}
