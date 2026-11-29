package gg.vape.ui.click.frame.impl.inevitable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Presentation-only icon assignments. Module names and saved IDs are unchanged. */
public final class InevitableModuleIcons {
    public static final String RESOURCE = "inevitable-module-icons";
    public static final int SPRITE_SIZE = 16;
    private static final int COLUMNS = 8;
    private static final int CELL_SIZE = 20;
    private static final int PADDING = 2;

    // This order is the tile order in assets/inevitable-module-icons/sources.tsv.
    private static final String[] ICONS = {
            "arrow", "barrel_side", "barrier", "book", "bow", "clock_00", "compass_00", "diamond_axe",
            "diamond_boots", "diamond_chestplate", "diamond_ore", "diamond_pickaxe", "diamond_sword", "elytra",
            "end_crystal", "ender_eye", "ender_pearl", "feather", "filled_map", "fire_charge", "fishing_rod",
            "glowstone_dust", "golden_apple", "hopper", "iron_sword", "ladder", "mace", "name_tag",
            "netherite_sword", "oak_planks", "obsidian", "potion", "red_bed_head_up", "redstone",
            "respawn_anchor_side0", "shears", "snowball", "spawner", "splash_potion", "spyglass", "stick",
            "tnt_side", "totem_of_undying", "water_bucket", "wind_charge"
    };
    private static final Map<String, Integer> ICON_INDEX = new HashMap<String, Integer>();
    private static final Map<String, Integer> MODULE_ICON = new HashMap<String, Integer>();

    static {
        for (int index = 0; index < ICONS.length; index++) {
            if (ICON_INDEX.put(ICONS[index], index) != null) throw new IllegalStateException("Duplicate icon");
        }
        assign("diamond_sword", "AimAssist", "AutoClicker", "Triggerbot", "BlockHit", "HitFlick");
        assign("iron_sword", "HitSelect", "SilentAura", "MurdererFinder", "HitSwap");
        assign("netherite_sword", "Killaura");
        assign("diamond_axe", "ShieldBreaker");
        assign("mace", "AutoMace");
        assign("end_crystal", "CrystalAura");
        assign("bow", "Trajectories", "BowAimbot");
        assign("arrow", "Arrows", "Tracers");
        assign("snowball", "Projectiles");
        assign("wind_charge", "WindCharge");
        assign("ender_pearl", "AutoPearl", "PearlCatch", "Blink");
        assign("totem_of_undying", "AutoTotem");
        assign("golden_apple", "AutoHeal", "Health");
        assign("splash_potion", "Throwpot", "ThrowDebuff");
        assign("potion", "AntiDebuff");
        assign("diamond_chestplate", "AutoArmor", "ArmorSwitch");
        assign("diamond_boots", "JumpReset", "WTap", "KeepSprint", "SafeWalk", "Parkour", "Sprint",
                "InvWalk", "NoSlowdown", "Speed");
        assign("feather", "Velocity", "KnockbackDelay");
        assign("stick", "Reach", "NoItemRelease");
        assign("elytra", "Fly");
        assign("redstone", "RightClicker");
        assign("clock_00", "BackTrack", "FakeLag", "Timer", "Anti-AFK");
        assign("ender_eye", "ESP", "Chams", "TargetFilter", "HitBoxes", "ItemESP");
        assign("spyglass", "Freecam", "Freelook", "PropHunt");
        assign("compass_00", "Indicators", "BaseFinder");
        assign("diamond_ore", "Xray", "Search");
        assign("barrel_side", "ChestSteal", "StorageESP");
        assign("spawner", "SpawnerFinder");
        assign("diamond_pickaxe", "AutoTool");
        assign("hopper", "InventoryManager", "InventoryFill", "AutoHotbar", "Refill");
        assign("shears", "InvCleaner");
        assign("water_bucket", "MLG", "Clutch");
        assign("oak_planks", "Scaffold", "FastPlace");
        assign("obsidian", "Block-In");
        assign("ladder", "AutoLadder");
        assign("red_bed_head_up", "BedPlates", "BedBreaker");
        assign("tnt_side", "Explosions");
        assign("respawn_anchor_side0", "AutoAnchor");
        assign("barrier", "Panic");
        assign("fishing_rod", "AutoFish");
        assign("name_tag", "NameTags");
        assign("glowstone_dust", "Fullbright");
        assign("fire_charge", "AntiFireball");
        assign("book", "Reload Scripts");
    }

    private InevitableModuleIcons() {}

    private static void assign(String icon, String... modules) {
        Integer index = ICON_INDEX.get(icon);
        if (index == null) throw new IllegalStateException("Unknown icon: " + icon);
        for (String module : modules) {
            if (MODULE_ICON.put(normalize(module), index) != null) {
                throw new IllegalStateException("Duplicate module icon: " + module);
            }
        }
    }

    private static String normalize(String text) {
        if (text == null) return "";
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder result = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char character = lower.charAt(i);
            if (Character.isLetterOrDigit(character)) result.append(character);
        }
        return result.toString();
    }

    /** Useful for checking that newly registered built-in modules get a deliberate icon. */
    public static boolean hasSpecificIcon(String moduleName) {
        return MODULE_ICON.containsKey(normalize(moduleName));
    }

    /** Unknown modules still get a category-appropriate supplied texture. */
    public static int forModule(String moduleName, String category) {
        String normalizedCategory = normalize(category);
        // Script names may coincide with built-ins, but are still extensions.
        if ("extension".equals(normalizedCategory) || "extensions".equals(normalizedCategory)) {
            return ICON_INDEX.get("book");
        }
        Integer specific = MODULE_ICON.get(normalize(moduleName));
        if (specific != null) return specific;
        if ("combat".equals(normalizedCategory)) return ICON_INDEX.get("diamond_sword");
        if ("movement".equals(normalizedCategory)) return ICON_INDEX.get("diamond_boots");
        if ("render".equals(normalizedCategory) || "visual".equals(normalizedCategory)) return ICON_INDEX.get("ender_eye");
        if ("world".equals(normalizedCategory)) return ICON_INDEX.get("compass_00");
        if ("inventory".equals(normalizedCategory)) return ICON_INDEX.get("hopper");
        if ("utility".equals(normalizedCategory)) return ICON_INDEX.get("diamond_pickaxe");
        if ("minigames".equals(normalizedCategory)) return ICON_INDEX.get("red_bed_head_up");
        return ICON_INDEX.get("filled_map");
    }

    public static int count() { return ICONS.length; }

    public static String iconName(int index) {
        if (index < 0 || index >= ICONS.length) throw new IllegalArgumentException("icon index");
        return ICONS[index];
    }

    public static int sourceX(int index) {
        iconName(index); // Validate before calculating tile coordinates.
        return (index % COLUMNS) * CELL_SIZE + PADDING;
    }

    public static int sourceY(int index) {
        iconName(index);
        return (index / COLUMNS) * CELL_SIZE + PADDING;
    }
}
