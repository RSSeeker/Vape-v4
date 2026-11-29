import gg.vape.ui.click.frame.impl.inevitable.InevitableModuleIcons;
import gg.vape.unmap.ImageParser;
import gg.vape.unmap.ImageParser$Format;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/** Checks real source artwork, sprite order, mappings and the client's PNG decoder. */
public final class InevitableModuleIconsTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static String icon(String module, String category) {
        return InevitableModuleIcons.iconName(InevitableModuleIcons.forModule(module, category));
    }
    private static int clamp(int n) { return Math.max(0, Math.min(15, n)); }

    public static void main(String[] args) throws Exception {
        check("end_crystal".equals(icon("Crystal Aura", "Combat")), "Crystal Aura uses the supplied crystal");
        check("diamond_sword".equals(icon("Aim Assist", "Combat")), "Aim Assist uses the supplied sword");
        check("compass_00".equals(icon("BaseFinder", "Render")), "BaseFinder uses the supplied compass");
        check("diamond_ore".equals(icon("Search", "Render")), "Block ESP uses the supplied ore icon");
        check("spyglass".equals(icon("Freelook", "None")), "Freelook uses the supplied spyglass");
        check("mace".equals(icon("AutoMace", "Combat")), "mace mapping");
        check("diamond_axe".equals(icon("ShieldBreaker", "Combat")), "shield breaker mapping");
        check("red_bed_head_up".equals(icon("BedBreaker", "Minigames")), "bed mapping");
        check("splash_potion".equals(icon("Throwpot", "Inventory")), "potion mapping");
        check("book".equals(icon("CrystalAura", "Extension")), "scripts cannot masquerade as built-ins");
        check("ender_eye".equals(icon("Unknown", "Render")), "visual fallback");
        check("filled_map".equals(icon("Unknown", "Unexpected")), "unknown category fallback");
        check("filled_map".equals(icon(null, null)), "null fallback");
        check(args.length >= 75, "registered module names were supplied by the test runner");
        for (String name : args) {
            check(InevitableModuleIcons.hasSpecificIcon(name), "Missing deliberate icon for registered module: " + name);
            int index = InevitableModuleIcons.forModule(name, "Other");
            check(index >= 0 && index < InevitableModuleIcons.count(), "bad icon index for " + name);
        }

        Path directory = Paths.get("assets/inevitable-module-icons");
        List<String> files = new ArrayList<String>();
        Set<String> unique = new HashSet<String>();
        for (String line : Files.readAllLines(directory.resolve("sources.tsv"), StandardCharsets.UTF_8)) {
            if (line.trim().isEmpty() || line.startsWith("#")) continue;
            String[] fields = line.split("\\t");
            check(fields.length == 3 && ("item".equals(fields[1]) || "block".equals(fields[1])) && !fields[2].isEmpty(),
                    "source provenance: " + line);
            check(unique.add(fields[0]), "duplicate source " + fields[0]);
            files.add(fields[0]);
        }
        check(files.size() == InevitableModuleIcons.count(), "manifest and registry count agree");
        byte[] bytes = Files.readAllBytes(Paths.get("src/main/resources/resources/textures/" + InevitableModuleIcons.RESOURCE + ".png"));
        BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(bytes));
        check(sheet != null && sheet.getWidth() == 256 && sheet.getHeight() == 128, "power-of-two sprite sheet dimensions");
        String regeneratedPath = System.getProperty("icon.regenerated");
        if (regeneratedPath != null) {
            BufferedImage regenerated = ImageIO.read(Paths.get(regeneratedPath).toFile());
            check(regenerated != null && regenerated.getWidth() == sheet.getWidth()
                    && regenerated.getHeight() == sheet.getHeight(), "regenerated dimensions");
            for (int y = 0; y < sheet.getHeight(); y++) for (int x = 0; x < sheet.getWidth(); x++) {
                check(sheet.getRGB(x, y) == regenerated.getRGB(x, y), "regenerated sheet at " + x + "," + y);
            }
        }
        for (int index = 0; index < files.size(); index++) {
            String name = InevitableModuleIcons.iconName(index);
            check(files.get(index).equals(name + ".png"), "tile order for " + name);
            BufferedImage source = ImageIO.read(directory.resolve(files.get(index)).toFile());
            check(source != null && source.getWidth() == 16 && source.getHeight() == 16, "source size for " + name);
            int sx = InevitableModuleIcons.sourceX(index), sy = InevitableModuleIcons.sourceY(index);
            boolean visible = false;
            for (int y = -2; y < 18; y++) for (int x = -2; x < 18; x++) {
                int pixel = source.getRGB(clamp(x), clamp(y));
                check(sheet.getRGB(sx + x, sy + y) == pixel, "source pixel or padding changed: " + name + " " + x + "," + y);
                if (x >= 0 && x < 16 && y >= 0 && y < 16 && (pixel >>> 24) != 0) visible = true;
            }
            check(visible, "empty icon: " + name);
        }
        // The in-client decoder, not just ImageIO, must preserve the entire RGBA sheet.
        ImageParser parser = new ImageParser(new ByteArrayInputStream(bytes));
        ByteBuffer rgba = ByteBuffer.allocate(sheet.getWidth() * sheet.getHeight() * 4);
        parser.decode(rgba, sheet.getWidth() * 4, ImageParser$Format.RGBA);
        for (int y = 0; y < sheet.getHeight(); y++) for (int x = 0; x < sheet.getWidth(); x++) {
            int offset = (y * sheet.getWidth() + x) * 4;
            int argb = (rgba.get(offset + 3) & 255) << 24 | (rgba.get(offset) & 255) << 16
                    | (rgba.get(offset + 1) & 255) << 8 | (rgba.get(offset + 2) & 255);
            check(sheet.getRGB(x, y) == argb, "client PNG decode mismatch at " + x + "," + y);
        }
        System.out.println("Module icon mappings, " + args.length + " registered names, source pixels, padding and PNG decoder passed");
    }
}
