import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.vape.Vape;
import gg.vape.config.ModuleProfileMetadataCodec;
import gg.vape.module.Mod;
import gg.vape.module.combat.AimAssist;
import gg.vape.module.combat.LeftClicker;
import gg.vape.module.combat.Reach;
import gg.vape.module.combat.Velocity;
import gg.vape.ui.click.frame.impl.VisibleModuleListFrame;
import java.util.Arrays;

/** Exercises the real favorites codec with real Gson and headless module/UI doubles. */
public final class ModuleProfileMetadataTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static JsonObject favorites(String... names) {
        JsonObject object = new JsonObject();
        JsonArray array = new JsonArray();
        for (String name : names) array.add(new com.google.gson.JsonPrimitive(name));
        object.add("modules", array);
        return object;
    }

    public static void main(String[] args) {
        Mod left = new LeftClicker(), aim = new AimAssist(), reach = new Reach(), velocity = new Velocity();
        Mod extra = new Mod("Extra");
        Vape.INSTANCE.mods.add(left, aim, reach, velocity, extra);
        ModuleProfileMetadataCodec codec = new ModuleProfileMetadataCodec();
        check(codec.getSelectedModules().equals(Arrays.asList(left, aim, reach, velocity)), "default order");
        check(left.isFavorite() && aim.isFavorite() && reach.isFavorite() && velocity.isFavorite(), "default flags");

        codec.loadJson(favorites("Extra", "Reach", "Extra", "Missing"));
        check(codec.getSelectedModules().equals(Arrays.asList(extra, reach)), "replacement, deduplication, unknown names");
        check(extra.isFavorite() && reach.isFavorite(), "replacement flags enabled");
        check(!left.isFavorite() && !aim.isFavorite() && !velocity.isFavorite(), "old flags cleared");
        check(codec.toJson().equals(favorites("Extra", "Reach")), "saved order reflects replacement");
        check(Vape.INSTANCE.saves == 0 && VisibleModuleListFrame.refreshes == 1, "loading refreshes but does not save");
        codec.loadJson(new JsonObject());
        check(codec.getSelectedModules().size() == 2 && extra.isFavorite(), "missing field leaves favorites unchanged");
        codec.loadJson(favorites());
        check(codec.getSelectedModules().isEmpty() && !extra.isFavorite() && !reach.isFavorite(), "empty profile clears flags");

        codec.addModule(left);
        codec.addModule(left);
        check(codec.getSelectedModules().size() == 1 && left.isFavorite() && Vape.INSTANCE.saves == 1, "add is idempotent");
        left.enabled = true;
        check(codec.getVisibleModuleCount() == 1, "visible count includes enabled favorites");
        codec.removeModule(left);
        codec.removeModule(left);
        check(codec.getSelectedModules().isEmpty() && !left.isFavorite() && Vape.INSTANCE.saves == 2, "remove is idempotent");
        System.out.println("Favorites metadata profile-switch checks passed (real codec and Gson, headless doubles)");
    }
}
