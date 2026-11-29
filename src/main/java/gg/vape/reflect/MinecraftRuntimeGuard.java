package gg.vape.reflect;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Conservative startup checks for incompatible or pre-release Minecraft clients.
 * An absent version resource is not itself proof of a particular version: some
 * launchers repackage it. Never alias a new renderer to an old mapping profile.
 */
public final class MinecraftRuntimeGuard {
    private static final String[] GAME_CLASSES = {
            "net.minecraft.client.Minecraft", "net.minecraft.class_310", "gfj"
    };
    private static final String SDL_HANDLER = "com.mojang.blaze3d.platform.SDLEventHandler";

    private MinecraftRuntimeGuard() {}

    /** Each candidate must be tried independently: a missing gfj is normal on Fabric and named runtimes. */
    public static boolean isGameClassVisible(ClassLoader loader) {
        return findGameClass(loader) != null;
    }

    private static Class<?> findGameClass(ClassLoader loader) {
        if (loader == null) return null;
        Class<?> delegated = null;
        for (String name : GAME_CLASSES) {
            Class<?> candidate = loadClass(name, loader);
            if (candidate == null) continue;
            // Prefer a class defined by the actual game thread's loader to a
            // stale obfuscated copy visible through its parent.
            if (candidate.getClassLoader() == loader) return candidate;
            if (delegated == null) delegated = candidate;
        }
        return delegated;
    }

    private static Class<?> loadClass(String name, ClassLoader loader) {
        try {
            return Class.forName(name, false, loader);
        } catch (ClassNotFoundException ignored) {
            return null;
        } catch (LinkageError ignored) {
            return null;
        } catch (SecurityException ignored) {
            return null;
        }
    }

    private static boolean hasClassResource(ClassLoader loader, String binaryName) {
        try {
            return loader.getResource(binaryName.replace('.', '/') + ".class") != null;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static boolean hasGameResource(ClassLoader loader) {
        for (String name : GAME_CLASSES) if (hasClassResource(loader, name)) return true;
        return false;
    }

    /**
     * Null means no incompatibility was established, not that the runtime was
     * verified. Readable 26.x metadata must match a known stable mapping family.
     */
    public static String unsupportedReason(ClassLoader gameLoader) {
        if (gameLoader == null) return null;
        Class<?> minecraft = findGameClass(gameLoader);
        if (minecraft == null && !hasGameResource(gameLoader)) return null;
        if (hasClassResource(gameLoader, SDL_HANDLER) || loadClass(SDL_HANDLER, gameLoader) != null) {
            return "Minecraft 26.3+ SDL3/rendering is not ported";
        }
        Version metadata = readVersionMetadata(minecraft, gameLoader);
        if (metadata == null) metadata = readWorldVersion(gameLoader);
        if (metadata == null) return null;
        if (Boolean.FALSE.equals(metadata.stable) || looksLikeSnapshot(metadata.id)) {
            return "Minecraft snapshot or pre-release " + displayName(metadata) + " is not supported";
        }
        if (isModern(metadata)) {
            if (modernProtocol(metadata) == 0) {
                return "Minecraft " + displayName(metadata) + " is not a verified stable 26.1/26.2 runtime";
            }
        }
        return null;
    }

    /** Used by the modern mapping detector, after checking the runtime structure. */
    static int modernProtocol(Class<?> minecraft) {
        if (minecraft == null || minecraft.getClassLoader() == null) return 0;
        ClassLoader loader = minecraft.getClassLoader();
        if (hasClassResource(loader, SDL_HANDLER) || loadClass(SDL_HANDLER, loader) != null) return 0;
        Version metadata = readVersionMetadata(minecraft, loader);
        if (metadata == null) metadata = readWorldVersion(loader);
        return modernProtocol(metadata);
    }

    private static int modernProtocol(Version version) {
        if (version == null || !Boolean.TRUE.equals(version.stable) || version.id == null
                || !version.id.equals(version.name)
                || version.fromJson && !Integer.valueOf(25).equals(version.javaVersion)) return 0;
        if ("26.1".equals(version.id) || "26.1.1".equals(version.id) || "26.1.2".equals(version.id)) return 100;
        return "26.2".equals(version.id) ? 110 : 0;
    }

    private static boolean isModern(Version version) {
        if (version.javaVersion != null && version.javaVersion >= 25) return true;
        if (version.id == null) return false;
        int dot = version.id.indexOf('.');
        if (dot < 1) return false;
        try {
            return Integer.parseInt(version.id.substring(0, dot)) >= 26;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private static boolean looksLikeSnapshot(String id) {
        if (id == null) return false;
        String lower = id.toLowerCase(Locale.ROOT);
        return lower.matches("[0-9]{2}w[0-9]{2}[a-z].*")
                || lower.matches(".*[-._](pre|rc|snapshot)([-._0-9].*)?");
    }

    private static String displayName(Version version) {
        if (version.id != null && !version.id.isEmpty()) return version.id;
        if (version.name != null && !version.name.isEmpty()) return version.name;
        return "(unknown version)";
    }

    private static Version readVersionMetadata(Class<?> minecraft, ClassLoader loader) {
        try (InputStream stream = minecraft != null
                ? minecraft.getResourceAsStream("/version.json")
                : loader.getResourceAsStream("version.json")) {
            if (stream == null) return null;
            JsonElement element = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
            if (!element.isJsonObject()) return null;
            JsonObject object = element.getAsJsonObject();
            return new Version(string(object, "id"), string(object, "name"),
                    bool(object, "stable"), integer(object, "java_version"), true);
        } catch (Exception ignored) {
            return null;
        } catch (LinkageError ignored) {
            return null;
        }
    }

    /** Launcher fallback when version.json was removed but SharedConstants is readable. */
    private static Version readWorldVersion(ClassLoader loader) {
        try {
            Class<?> constants = Class.forName("net.minecraft.SharedConstants", false, loader);
            Object value = constants.getMethod("getCurrentVersion").invoke(null);
            if (value == null) return null;
            String id = invokeString(value, "id", "getId");
            String name = invokeString(value, "name", "getName");
            Boolean stable = invokeBoolean(value, "stable", "isStable");
            return new Version(id, name, stable, null, false);
        } catch (ReflectiveOperationException ignored) {
            return null;
        } catch (RuntimeException ignored) {
            return null;
        } catch (LinkageError ignored) {
            return null;
        }
    }

    private static String invokeString(Object object, String... names) throws ReflectiveOperationException {
        for (String name : names) {
            try {
                Method method = object.getClass().getMethod(name);
                Object result = method.invoke(object);
                if (result instanceof String) return (String)result;
            } catch (NoSuchMethodException ignored) { }
        }
        return null;
    }

    private static Boolean invokeBoolean(Object object, String... names) throws ReflectiveOperationException {
        for (String name : names) {
            try {
                Method method = object.getClass().getMethod(name);
                Object result = method.invoke(object);
                if (result instanceof Boolean) return (Boolean)result;
            } catch (NoSuchMethodException ignored) { }
        }
        return null;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive()) return null;
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        return primitive.isString() ? primitive.getAsString() : null;
    }

    private static Boolean bool(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive()) return null;
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        return primitive.isBoolean() ? primitive.getAsBoolean() : null;
    }

    private static Integer integer(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonPrimitive()) return null;
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (!primitive.isNumber()) return null;
        String text = primitive.getAsString();
        if (!text.matches("[0-9]+")) return null;
        try { return Integer.valueOf(text); } catch (NumberFormatException ignored) { return null; }
    }

    /** Avoid interpreting an actual pre-release suffix as a stable version. */
    public static String stableVersionName(String raw) {
        if (raw == null) return null;
        String version = raw.trim();
        if (looksLikeSnapshot(version)) return null;
        int suffix = version.indexOf('-');
        if (suffix >= 0) {
            String loaderSuffix = version.substring(suffix + 1).toLowerCase(Locale.ROOT);
            if (!(loaderSuffix.matches("(fabric|forge|neoforge|quilt)([._+-].*)?"))) return null;
            version = version.substring(0, suffix);
        }
        return version.matches("[0-9]+(\\.[0-9]+){1,2}") ? version : null;
    }

    private static final class Version {
        private final String id, name;
        private final Boolean stable;
        private final Integer javaVersion;
        private final boolean fromJson;
        private Version(String id, String name, Boolean stable, Integer javaVersion, boolean fromJson) {
            this.id = id; this.name = name; this.stable = stable;
            this.javaVersion = javaVersion; this.fromJson = fromJson;
        }
    }
}
