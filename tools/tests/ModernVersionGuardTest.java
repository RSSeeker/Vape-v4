import gg.vape.reflect.MinecraftRuntimeGuard;
import gg.vape.reflect.Vanilla262Mappings;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Tests the real detector with isolated class loaders, not a running client. */
public final class ModernVersionGuardTest {
    private static int checks;
    private static int fixtureNumber;
    private static Path base, game, sdl, intermediary, broken, empty;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    private static URLClassLoader loader(Path... paths) throws Exception {
        URL[] urls = new URL[paths.length];
        for (int i=0; i<paths.length; i++) urls[i] = paths[i].toUri().toURL();
        return new URLClassLoader(urls, null);
    }
    private static URLClassLoader gameWith(String metadata, boolean withSdl) throws Exception {
        Path version = base.resolve("metadata-" + fixtureNumber++);
        Files.createDirectories(version);
        if (metadata != null) Files.write(version.resolve("version.json"), metadata.getBytes(StandardCharsets.UTF_8));
        return withSdl ? loader(version, game, sdl) : loader(version, game);
    }
    private static String json(String id, String name, String stable, String java) {
        return "{\"id\":\"" + id + "\",\"name\":\"" + name
                + "\",\"stable\":" + stable + ",\"java_version\":" + java + "}";
    }
    private static void testAccepted(String id, int expected) throws Exception {
        try (URLClassLoader loader=gameWith(json(id,id,"true","25"),false)) {
            check(MinecraftRuntimeGuard.unsupportedReason(loader)==null, id + " should not be rejected");
            check(Vanilla262Mappings.protocolVersion(loader)==expected, id + " correct mapping family");
        }
    }
    private static void testRejected(String metadata, String contains) throws Exception {
        try (URLClassLoader loader=gameWith(metadata,false)) {
            String reason=MinecraftRuntimeGuard.unsupportedReason(loader);
            check(reason!=null && reason.contains(contains), "reject " + metadata + " (reason=" + reason + ")");
            check(Vanilla262Mappings.protocolVersion(loader)==0, "incompatible metadata never selects modern mappings");
        }
    }
    private static void property(String id, String name, String stable) {
        System.setProperty("test.world.id",id); System.setProperty("test.world.name",name);
        System.setProperty("test.world.stable",stable);
    }
    public static void main(String[] args) throws Exception {
        base=Paths.get(args[0]); game=Paths.get(args[1]); sdl=Paths.get(args[2]);
        intermediary=Paths.get(args[3]); broken=Paths.get(args[4]); empty=Paths.get(args[5]);
        testAccepted("26.1",100); testAccepted("26.1.1",100);
        testAccepted("26.1.2",100); testAccepted("26.2",110);
        testRejected(json("26.3","26.3","true","25"),"26.3");
        testRejected(json("26.4","26.4","true","25"),"26.4");
        testRejected(json("26.1.3","26.1.3","true","25"),"26.1.3");
        testRejected(json("26.2-pre-1","26.2-pre-1","false","25"),"snapshot");
        testRejected(json("26.2","26.2","false","25"),"snapshot");
        testRejected(json("25w41a","25w41a","false","21"),"snapshot");
        testRejected(json("1.21.11-pre1","1.21.11-pre1","true","21"),"snapshot");
        testRejected(json("26.2","26.1.2","true","25"),"26.2");
        testRejected(json("26.2","26.2","true","24"),"26.2");
        testRejected(json("26.2","26.2","null","25"),"26.2");
        testRejected(json("26.2","26.2","true","\"25\""),"26.2");
        testRejected(json("26.2","26.2","true","25.5"),"26.2");
        try (URLClassLoader loader=gameWith(json("1.21.11","1.21.11","true","21"),false)) {
            check(MinecraftRuntimeGuard.unsupportedReason(loader)==null,"legacy stable version is left to legacy detector");
            check(Vanilla262Mappings.protocolVersion(loader)==0,"legacy metadata does not select modern mappings");
        }
        try (URLClassLoader loader=gameWith(json("26.2","26.2","true","25"),true)) {
            check(MinecraftRuntimeGuard.unsupportedReason(loader).contains("SDL3"),"SDL marker overrides stale 26.2 metadata");
            check(Vanilla262Mappings.protocolVersion(loader)==0,"SDL runtime cannot select 26.2 mappings");
        }
        property("26.2","26.2","true");
        try (URLClassLoader loader=gameWith(null,false)) {
            check(MinecraftRuntimeGuard.unsupportedReason(loader)==null,"missing resource uses readable world version");
            check(Vanilla262Mappings.protocolVersion(loader)==110,"world-version fallback resolves 26.2");
        }
        property("26.3","26.3","true");
        try (URLClassLoader loader=gameWith(null,false)) {
            check(MinecraftRuntimeGuard.unsupportedReason(loader).contains("26.3"),"unknown world version rejected without metadata");
            check(Vanilla262Mappings.protocolVersion(loader)==0,"unknown world version does not map to 26.2");
        }
        property("26.2-pre-1","26.2-pre-1","false");
        try (URLClassLoader loader=gameWith(null,false)) {
            check(MinecraftRuntimeGuard.unsupportedReason(loader).contains("snapshot"),"world-version snapshot rejected");
            check(Vanilla262Mappings.protocolVersion(loader)==0,"world-version snapshot never selects stable mapping");
        }
        property("26.2","26.2","true");
        try (URLClassLoader loader=gameWith("not valid JSON",false)) {
            check(Vanilla262Mappings.protocolVersion(loader)==110,"malformed resource uses readable world version");
        }
        try (URLClassLoader loader=loader(game,broken)) {
            check(MinecraftRuntimeGuard.isGameClassVisible(loader),"named Minecraft is found despite broken gfj");
        }
        try (URLClassLoader loader=loader(intermediary)) {
            check(MinecraftRuntimeGuard.isGameClassVisible(loader),"Fabric intermediary Minecraft is found");
        }
        try (URLClassLoader loader=loader(empty)) {
            check(!MinecraftRuntimeGuard.isGameClassVisible(loader),"no game anchor is not a game loader");
            check(MinecraftRuntimeGuard.unsupportedReason(loader)==null,"unrelated loader is not treated as a game");
        }
        check("1.21.11".equals(MinecraftRuntimeGuard.stableVersionName(" 1.21.11 ")),"stable version parsing");
        check("26.2".equals(MinecraftRuntimeGuard.stableVersionName("26.2-fabric")),"known loader suffix");
        check("26.1.2".equals(MinecraftRuntimeGuard.stableVersionName("26.1.2-neoforge-1.0")),"versioned loader suffix");
        for (String snapshot : new String[]{"26.2-pre-1", "26.2-rc1", "1.21.11-pre1", "25w45a", "26.3-snapshot-1", "26.2-fabric-pre-1"}) {
            check(MinecraftRuntimeGuard.stableVersionName(snapshot)==null,"pre-release is not normalized to a release: " + snapshot);
        }
        check(MinecraftRuntimeGuard.stableVersionName(null)==null,"null version");
        if (!args[6].isEmpty() && !args[7].isEmpty()) {
            // Loading individual client classes may fail without their game
            // dependencies; the resource-level guard must still work.
            try (URLClassLoader loader=loader(Paths.get(args[6]))) {
                check(MinecraftRuntimeGuard.unsupportedReason(loader)==null,"real 26.2 JAR metadata is not rejected");
            }
            try (URLClassLoader loader=loader(Paths.get(args[7]))) {
                String reason=MinecraftRuntimeGuard.unsupportedReason(loader);
                check(reason!=null && reason.contains("SDL3"),"real 26.3 JAR is rejected by its SDL class resource");
            }
            System.out.println("Also probed 26.2/26.3 client JAR resources (not a gameplay test)");
        }
        System.out.println("Modern version guard: " + checks + " isolated assertions passed");
    }
}
