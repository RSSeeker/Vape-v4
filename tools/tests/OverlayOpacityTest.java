import gg.vape.utils.render.OverlayOpacity;
import java.awt.Color;

/** Tests the shared alpha math independently of OpenGL and Minecraft. */
public final class OverlayOpacityTest {
    private static int checks;
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        Color original = new Color(12, 34, 56, 100);
        check(OverlayOpacity.scale(original, 100).equals(original), "100 percent keeps configured alpha and RGB");
        check(OverlayOpacity.scale(original, 50).equals(new Color(12, 34, 56, 50)), "50 percent multiplies existing alpha");
        check(OverlayOpacity.scale(original, 0).getAlpha() == 0, "zero is transparent");
        check(original.getAlpha() == 100, "stored color is not mutated");
        check(OverlayOpacity.scale(original, -20).getAlpha() == 0, "negative settings clamp to zero");
        check(OverlayOpacity.scale(original, 200).getAlpha() == 100, "large settings clamp to 100");
        check(OverlayOpacity.scale(original, Double.NaN).equals(original), "invalid settings fall back to 100");
        check(OverlayOpacity.alpha(-1, 100) == 0 && OverlayOpacity.alpha(500, 100) == 255, "alpha channels clamp");
        check(OverlayOpacity.textColor(Color.WHITE, 0) == 0, "zero alpha text must be skipped");
        check(new Color(OverlayOpacity.textColor(Color.WHITE, 1), true).getAlpha() == 4, "very faint text avoids the RGB fallback");
        check(new Color(OverlayOpacity.textColor(Color.WHITE, 50), true).getAlpha() == 128, "label alpha scales normally");
        System.out.println("Overlay opacity: " + checks + " math assertions passed");
    }
}
