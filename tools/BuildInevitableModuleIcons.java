import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/** Rebuild the runtime sprite sheet from the original user-supplied PNGs. */
public final class BuildInevitableModuleIcons {
    private static final int COLUMNS = 8;
    private static final int CELL = 20;
    private static final int PADDING = 2;
    private static final int SPRITE = 16;
    private static final int WIDTH = 256;
    private static final int HEIGHT = 128;

    private static int clamp(int value) {
        return Math.max(0, Math.min(SPRITE - 1, value));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: BuildInevitableModuleIcons <source-directory> <output.png>");
        }
        Path source = Paths.get(args[0]);
        Path output = Paths.get(args[1]);
        List<String> lines = Files.readAllLines(source.resolve("sources.tsv"), StandardCharsets.UTF_8);
        BufferedImage sheet = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Set<String> names = new HashSet<String>();
        int count = 0;
        for (String line : lines) {
            if (line.trim().isEmpty() || line.startsWith("#")) continue;
            String[] fields = line.split("\\t");
            if (fields.length != 3 || !fields[0].matches("[a-z0-9_]+\\.png") || !names.add(fields[0])) {
                throw new IllegalArgumentException("Invalid or duplicate source: " + line);
            }
            int cellX = (count % COLUMNS) * CELL;
            int cellY = (count / COLUMNS) * CELL;
            if (cellX + CELL > WIDTH || cellY + CELL > HEIGHT) {
                throw new IllegalArgumentException("Sprite sheet is full");
            }
            BufferedImage image = ImageIO.read(source.resolve(fields[0]).toFile());
            if (image == null || image.getWidth() != SPRITE || image.getHeight() != SPRITE) {
                throw new IllegalArgumentException("Expected a 16x16 PNG: " + fields[0]);
            }
            // Copy pixels without resampling. Extruded edges prevent adjacent sprites
            // from bleeding into one another when the GUI texture is filtered.
            for (int y = -PADDING; y < SPRITE + PADDING; y++) {
                for (int x = -PADDING; x < SPRITE + PADDING; x++) {
                    sheet.setRGB(cellX + PADDING + x, cellY + PADDING + y,
                            image.getRGB(clamp(x), clamp(y)));
                }
            }
            count++;
        }
        if (count == 0) throw new IllegalArgumentException("No icon sources");
        if (output.getParent() != null) Files.createDirectories(output.getParent());
        if (!ImageIO.write(sheet, "png", output.toFile())) throw new IOException("PNG writer unavailable");
        System.out.println("Packed " + count + " source textures into " + output);
    }
}
