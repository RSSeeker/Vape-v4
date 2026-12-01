package gg.vape.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.vape.api.ApiHttpClient;
import gg.vape.brand.InevitablePaths;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Local, offline config storage. Writes a single JSON document to
 * {@code <vape.directory>\.inevitable\config.json} for a fresh install, or
 * an existing .soulbound / .vapeclient folder when present. Without a
 * launcher-supplied directory it uses the working directory;
 * it does not import data from the old %APPDATA% location.
 */
public final class LocalConfigStore {
    private static final String FILE_NAME = "config.json";
    private static final String TMP_NAME = "config.json.tmp";
    private static boolean migrationAttempted = false;

    private LocalConfigStore() {
    }

    public static File baseDirectory() {
        String nativeDirectory = System.getProperty("vape.directory");
        if (nativeDirectory == null || nativeDirectory.trim().isEmpty()) {
            nativeDirectory = System.getProperty("user.dir", ".");
        }
        return InevitablePaths.clientDirectory(new File(nativeDirectory));
    }

    public static File directory() {
        File directory = baseDirectory();
        if (!directory.exists()) {
            directory.mkdirs();
        }
        hideDirectory(directory);
        return directory;
    }

    private static void hideDirectory(File directory) {
        try {
            java.nio.file.Path path = directory.toPath();
            if (java.nio.file.Files.exists(path)) {
                java.nio.file.Files.setAttribute(path, "dos:hidden", true);
            }
        }
        catch (Exception ignored) {
            // hiding is cosmetic; never fail config access over it
        }
    }

    public static File configFile() {
        return new File(directory(), FILE_NAME);
    }

    private static JsonObject read() {
        File file = configFile();
        if (!file.isFile()) {
            return null;
        }
        try (InputStreamReader reader = new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8)) {
            // new JsonParser().parse(Reader) works on every Gson generation;
            // JsonParser.parseReader(...) is missing on the Gson bundled with
            // 1.8.9-era Minecraft (NoSuchMethodError).
            return new JsonParser().parse(reader).getAsJsonObject();
        }
        catch (Exception ignored) {
            return null;
        }
    }

    private static boolean write(JsonObject root) {
        try {
            File target = configFile();
            File temporary = new File(directory(), TMP_NAME);
            try (FileOutputStream stream = new FileOutputStream(temporary);
                 OutputStreamWriter writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
                ApiHttpClient.GSON.toJson(root, writer);
                writer.flush();
                stream.getFD().sync();
            }
            try {
                Files.move(temporary.toPath(), target.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        }
        catch (Exception ignored) {
            return false;
        }
    }

    private static JsonObject mutableRoot() {
        JsonObject root = read();
        if (root == null) {
            File existing = configFile();
            if (existing.isFile()) {
                // Preserve an unreadable file before starting a new snapshot.
                // If preservation fails, refuse to overwrite the original.
                File backup = new File(directory(), "config.corrupt-" + System.currentTimeMillis()
                        + "-" + System.nanoTime() + ".json");
                try {
                    Files.copy(existing.toPath(), backup.toPath());
                } catch (Exception cannotPreserve) {
                    return null;
                }
            }
            root = new JsonObject();
            root.addProperty("version", 1);
        }
        return root;
    }

    public static synchronized boolean saveSettings(JsonObject settings) {
        if (settings == null) {
            return false;
        }
        JsonObject root = mutableRoot();
        if (root == null) return false;
        root.add("settings", settings);
        return write(root);
    }

    public static synchronized boolean saveProfiles(JsonObject profiles) {
        if (profiles == null) {
            return false;
        }
        JsonObject root = mutableRoot();
        if (root == null) return false;
        root.add("profiles", profiles);
        return write(root);
    }

    /** Write the two parts of one captured snapshot together. */
    public static synchronized boolean saveSettingsAndProfiles(JsonObject settings, JsonObject profiles) {
        return saveSettingsAndProfiles(settings, profiles, null);
    }

    /** Persist pending sync intents in the same transaction as their profiles. */
    public static synchronized boolean saveSettingsAndProfiles(JsonObject settings, JsonObject profiles, JsonObject pendingSync) {
        // Callers unaware of selection preserve the existing selection.
        return saveSettingsAndProfiles(settings, profiles, pendingSync, loadLastActiveProfileId());
    }

    public static synchronized boolean saveSettingsAndProfiles(JsonObject settings, JsonObject profiles,
                                                                JsonObject pendingSync, String activeLocalId) {
        if (settings == null || profiles == null) return false;
        JsonObject root = mutableRoot();
        if (root == null) return false;
        root.add("settings", settings);
        root.add("profiles", profiles);
        if (pendingSync != null) root.add("pendingProfileSync", pendingSync);
        if (activeLocalId != null) root.addProperty("lastActiveProfile", activeLocalId);
        else root.remove("lastActiveProfile");
        return write(root);
    }

    public static synchronized boolean saveGlobal(JsonObject global) {
        if (global == null) {
            return false;
        }
        JsonObject root = mutableRoot();
        if (root == null) return false;
        root.add("global", global);
        return write(root);
    }

    public static synchronized JsonObject loadSettings() {
        JsonObject root = read();
        return root != null ? ConfigJsonUtils.getJsonObject(root, "settings") : null;
    }

    public static synchronized JsonObject loadProfiles() {
        JsonObject root = read();
        return root != null ? ConfigJsonUtils.getJsonObject(root, "profiles") : null;
    }

    public static synchronized JsonObject loadGlobal() {
        JsonObject root = read();
        return root != null ? ConfigJsonUtils.getJsonObject(root, "global") : null;
    }

    public static synchronized String loadLastActiveProfileId() {
        JsonObject root = read();
        return root != null ? ConfigJsonUtils.getString(root, "lastActiveProfile") : null;
    }

    public static synchronized JsonObject loadPendingProfileSync() {
        JsonObject root = read();
        return root != null ? ConfigJsonUtils.getJsonObject(root, "pendingProfileSync") : null;
    }
}
