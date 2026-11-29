package gg.vape.ui.click.frame.impl.inevitable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Presentation-only grouping. Saved module categories and IDs are unchanged. */
public enum InevitableCategory {
    COMBAT("COMBAT", "combat"),
    MOVEMENT("MOVEMENT", "world"),
    VISUAL("VISUAL", "render"),
    WORLD("WORLD", "world"),
    INVENTORY("INVENTORY", "inventory"),
    UTILITY("UTILITY", "utility"),
    MINIGAMES("MINIGAMES", "minigames"),
    OTHER("OTHER", "other"),
    EXTENSIONS("EXTENSIONS", "extension");

    private static final Set<String> MOVEMENT_NAMES = new HashSet<String>(Arrays.asList(
            "sprint", "omnisprint", "keepsprint", "speed", "fly", "longjump", "strafe",
            "safewalk", "parkour", "invwalk", "noslowdown", "phase", "antifall", "autoladder"));
    private static final Set<String> COMBAT_NAMES = new HashSet<String>(Arrays.asList(
            "killaura", "hitboxes", "velocity", "knockbackdelay", "hitswap", "antifireball",
            "autototem", "autoheal", "autoanchor", "backtrack", "noitemrelease"));
    private static final Set<String> VISUAL_NAMES = new HashSet<String>(Arrays.asList(
            "freecam", "xray", "bedplates", "prophunt"));
    private final String title;
    private final String icon;
    InevitableCategory(String title, String icon) { this.title = title; this.icon = icon; }
    public String title() { return this.title; }
    public String icon() { return this.icon; }

    /** The first row mirrors the four module panels in the reference design. */
    public boolean isPrimary() {
        return this == COMBAT || this == MOVEMENT || this == VISUAL || this == UTILITY;
    }

    /** Returns null only for internal entries. Unknown categories remain accessible in Other. */
    public static InevitableCategory forModule(String category, String moduleName) {
        // Freelook is a HUD module with a saved Category.NONE identity. Expose
        // the same object in Visual without exposing the other internal entries.
        if ("None".equalsIgnoreCase(category) && "Freelook".equalsIgnoreCase(moduleName)) return VISUAL;
        if (category == null || "None".equalsIgnoreCase(category) || "Favorites".equalsIgnoreCase(category)) return null;
        // Third-party scripts belong together even when their names match a built-in override.
        if ("Extension".equalsIgnoreCase(category)) return EXTENSIONS;
        String name = moduleName == null ? "" : moduleName.toLowerCase(Locale.ROOT).replace("-", "").replace(" ", "");
        if (MOVEMENT_NAMES.contains(name)) return MOVEMENT;
        if (COMBAT_NAMES.contains(name) || "Combat".equalsIgnoreCase(category)) return COMBAT;
        if (VISUAL_NAMES.contains(name) || "Render".equalsIgnoreCase(category)) return VISUAL;
        if ("World".equalsIgnoreCase(category)) return WORLD;
        if ("Inventory".equalsIgnoreCase(category)) return INVENTORY;
        if ("Utility".equalsIgnoreCase(category)) return UTILITY;
        if ("Minigames".equalsIgnoreCase(category)) return MINIGAMES;
        return OTHER;
    }
}
