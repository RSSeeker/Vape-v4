package gg.vape.sync;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import gg.vape.Vape;
import gg.vape.config.LocalConfigStore;
import gg.vape.config.Profile;
import gg.vape.manager.client.ProfilesManager;
import gg.vape.module.Mod;
import gg.vape.value.StringValue;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Cross-process snapshots, real profile application, reload locking and recovery. */
public final class ConfigRestoreIntegrationTest {
    private static int checks;
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); checks++; }
    private static JsonObject data(String value) {
        return new JsonParser().parse("{\"modules\":[{\"name\":\"Module\",\"values\":[{\"id\":\"Text\",\"value\":\""+value+"\"}]}],\"enabled\":{},\"legit_enabled\":{}}").getAsJsonObject();
    }
    private static StringValue setup(Vape vape) {
        vape.sync = new SyncThread(vape);
        Mod module = new Mod("Module");
        StringValue text = StringValue.create(null, "Text", "default");
        module.addValue(text);
        vape.mods.top.add(module);
        return text;
    }
    private static String storedText(String id) {
        JsonObject profiles = LocalConfigStore.loadProfiles();
        if (profiles == null || !profiles.has(id)) return null;
        JsonArray modules = profiles.getAsJsonObject(id).getAsJsonObject("data").getAsJsonArray("modules");
        if (modules == null) return null;
        for (JsonElement e : modules) {
            JsonObject module = e.getAsJsonObject();
            if (!"Module".equals(module.get("name").getAsString()) || !module.has("values")) continue;
            for (JsonElement v : module.getAsJsonArray("values")) {
                JsonObject value = v.getAsJsonObject();
                if ("Text".equals(value.get("id").getAsString())) return value.get("value").getAsString();
            }
        }
        return null;
    }
    private static void boot(Vape vape) {
        vape.sync.loadConfig();
        vape.applyLoadedProfileSelection();
    }
    private static void write(Vape vape, StringValue text) throws Exception {
        ProfilesManager manager = vape.getProfilesManager();
        Profile first = new Profile("Alpha", "4.21"), second = new Profile("Beta", "4.21");
        first.updateData(data("alpha original")); second.updateData(data("beta original"));
        manager.getProfiles().add(first); manager.getProfiles().add(second);
        manager.setActiveProfile(first);
        text.setValue("alpha edited");
        manager.switchProfile(second);
        text.setValue("beta edited");
        JsonObject independent = new JsonObject(); independent.addProperty("independent", "kept");
        vape.independent.contents.add(independent);
        JsonObject friend = new JsonObject(); friend.addProperty("name", "Steve");
        vape.friends.contents.add(friend);
        vape.sync.markDirty();
        check(!vape.getPublicProfileSettings().autoSave.getEffectiveValue(), "cloud autosave disabled in fixture");
        check(!gg.vape.module.none.ClientSettings.INSTANCE.isMainGuiStack() && !gg.vape.module.none.ClientSettings.INSTANCE.inputEnabled, "GUI closed in fixture");
        vape.sync.start();
        long deadline = System.currentTimeMillis() + 6000L;
        while (System.currentTimeMillis() < deadline && (!second.getLocalId().toString().equals(LocalConfigStore.loadLastActiveProfileId())
                || !"beta edited".equals(storedText(second.getLocalId().toString())))) Thread.sleep(40L);
        check(second.getLocalId().toString().equals(LocalConfigStore.loadLastActiveProfileId()), "worker saves last profile without cloud autosave");
        check("beta edited".equals(storedText(second.getLocalId().toString())), "worker saves latest active edits");
        check("alpha edited".equals(storedText(first.getLocalId().toString())), "profile switch captured previous edits");
    }
    private static void read(Vape vape, StringValue text) throws Exception {
        boot(vape);
        ProfilesManager manager = vape.getProfilesManager();
        check(manager.getProfiles().size() == 2, "startup restores both profiles");
        check("Beta".equals(manager.getActiveProfile().getName()), "startup selects last active local profile");
        check("beta edited".equals(text.getValue()), "startup applies edited setting");
        check(vape.friends.contents.size() == 1 && vape.independent.contents.size() == 1, "startup restores friends and independent settings");

        text.setValue("discard on reload");
        vape.mods.blockedLoad = "beta edited";
        vape.mods.loadEntered = new CountDownLatch(1); vape.mods.loadRelease = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        Thread reload = new Thread(() -> { try { vape.sync.reloadConfig(); } catch (Throwable t) { failure.set(t); } });
        reload.start();
        check(vape.mods.loadEntered.await(4, TimeUnit.SECONDS), "reload reached profile application");
        CountDownLatch snapshotDone = new CountDownLatch(1);
        Thread snapshot = new Thread(() -> { try { vape.sync.saveLocalSnapshot(); } catch (Throwable t) { failure.set(t); } finally { snapshotDone.countDown(); } });
        snapshot.start();
        check(!snapshotDone.await(200, TimeUnit.MILLISECONDS), "snapshot waits until reloaded selection is applied");
        vape.mods.loadRelease.countDown(); reload.join(4000L); snapshot.join(4000L);
        check(!reload.isAlive() && !snapshot.isAlive() && failure.get() == null, "reload and snapshot finish without deadlock");
        check("Beta".equals(manager.getActiveProfile().getName()) && "beta edited".equals(text.getValue()), "reload discards transient edits");
        check(manager.getActiveProfile().getLocalId().toString().equals(LocalConfigStore.loadLastActiveProfileId()), "interleaved snapshot preserves selected profile");

        JsonObject profiles = LocalConfigStore.loadProfiles();
        profiles.add("invalid-shape", new JsonPrimitive("bad"));
        JsonObject bad = new JsonObject(); bad.addProperty("uuid", "bad-uuid"); profiles.add("invalid-id", bad);
        String betaId = manager.getActiveProfile().getLocalId().toString();
        check(LocalConfigStore.saveSettingsAndProfiles(LocalConfigStore.loadSettings(), profiles, LocalConfigStore.loadPendingProfileSync(), betaId), "write malformed profile fixture");
        vape.sync.reloadConfig();
        check(manager.getProfiles().size() == 2 && "Beta".equals(manager.getActiveProfile().getName()), "bad entries skipped without duplicates");
        check("beta edited".equals(text.getValue()), "valid profile survives malformed neighbors");
        check(LocalConfigStore.saveSettingsAndProfiles(LocalConfigStore.loadSettings(), LocalConfigStore.loadProfiles(), LocalConfigStore.loadPendingProfileSync(), "not-a-uuid"), "write invalid selection fixture");
        vape.sync.reloadConfig();
        check(manager.getActiveProfile() != null && manager.getProfiles().contains(manager.getActiveProfile()), "invalid selection falls back to a valid profile");
        Profile alpha = manager.getProfileByName("Alpha");
        manager.switchProfile(alpha); text.setValue("alpha final"); vape.sync.saveLocalSnapshot();
        check(alpha.getLocalId().toString().equals(LocalConfigStore.loadLastActiveProfileId()), "subsequent selection is saved");
    }
    private static void readAgain(Vape vape, StringValue text) {
        boot(vape);
        check("Alpha".equals(vape.getProfilesManager().getActiveProfile().getName()), "later process restores switched profile");
        check("alpha final".equals(text.getValue()), "later process restores latest edits");
    }
    private static void corrupt(Vape vape, StringValue text) throws Exception {
        boot(vape);
        byte[] broken = "{not valid JSON".getBytes(StandardCharsets.UTF_8);
        Files.write(LocalConfigStore.configFile().toPath(), broken);
        check(LocalConfigStore.loadSettings() == null, "malformed JSON is not valid settings");
        vape.sync.saveLocalSnapshot();
        File[] backups = LocalConfigStore.directory().listFiles((dir, name) -> name.startsWith("config.corrupt-") && name.endsWith(".json"));
        check(backups != null && backups.length == 1, "corrupt file retained before replacement");
        check(Arrays.equals(broken, Files.readAllBytes(backups[0].toPath())), "recovery copy has original bytes");
        check(LocalConfigStore.loadSettings() != null, "new snapshot readable after preserving corruption");
        check(LocalConfigStore.saveSettingsAndProfiles(LocalConfigStore.loadSettings(), LocalConfigStore.loadProfiles(), null, null), "write without active selection");
        check(LocalConfigStore.loadLastActiveProfileId() == null, "missing selection clears stale ID");
    }
    public static void main(String[] args) throws Exception {
        Vape vape = Vape.INSTANCE; StringValue text = setup(vape);
        try {
            if ("write".equals(args[0])) write(vape, text);
            else if ("read".equals(args[0])) read(vape, text);
            else if ("read-again".equals(args[0])) readAgain(vape, text);
            else if ("corrupt".equals(args[0])) corrupt(vape, text);
            else throw new IllegalArgumentException(args[0]);
            System.out.println("Config " + args[0] + ": " + checks + " cross-process/headless assertions passed");
        } finally { vape.stopped = true; }
    }
}
