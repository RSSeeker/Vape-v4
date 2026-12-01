package gg.vape.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.vape.Vape;
import gg.vape.api.ApiHttpClient;
import gg.vape.module.Mod;
import gg.vape.unmap.Bendable;
import gg.vape.utils.Base64Util;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class Profile
extends Bendable
implements Comparable<Profile> {
    private String clientVersion;
    private static boolean runtimeState;
    private JsonObject data;
    private JsonObject enabledModuleStates;
    private JsonObject publishedData;
    private int useCount;
    private UUID localId = UUID.randomUUID();
    @Nullable
    private Integer sortOrder;
    @Nullable
    private UUID onlineId;
    public static final int SERIALIZATION_MARKER;
    private boolean saveQueued;
    private JsonObject legitEnabledModuleStates;
    private boolean draft;
    @Nullable
    private ProfileRemoteMetadata remoteMetadata;
    private volatile long updatedAt;
    private boolean visible = true;
    private String name;
    private boolean dirty;
    private long dirtyRevision;
    @Nullable
    private PublicProfile publicProfile;
    private String originalUuid;
    @Deprecated
    private boolean publicProfileFlag;

    public boolean isDraft() {
        return this.draft;
    }

    public void captureCurrentState() {
        // Always take the manager lock before the profile lock. This keeps a
        // capture from observing a profile switch or active-profile reload
        // halfway through and establishes one lock order for both operations.
        Object manager = Vape.INSTANCE.getProfilesManager();
        synchronized (manager == null ? this : manager) {
            synchronized (this) {
                this.captureCurrentStateLocked();
            }
        }
    }

    private void captureCurrentStateLocked() {
        this.clientVersion = "4.21";
        this.updateTimestamp();
        JsonObject previousData = this.data;
        JsonObject previousPublished = this.publishedData;
        JsonObject captured = this.serializeCurrentData(false);
        JsonObject capturedPublished = this.serializeCurrentData(true);
        this.captureEnabledModuleStates();
        this.captureLegitEnabledModuleStates();
        captured.add("enabled", ConfigJsonUtils.deepCopy(this.enabledModuleStates));
        capturedPublished.add("enabled", ConfigJsonUtils.deepCopy(this.enabledModuleStates));
        captured.add("legit_enabled", ConfigJsonUtils.deepCopy(this.legitEnabledModuleStates));
        capturedPublished.add("legit_enabled", ConfigJsonUtils.deepCopy(this.legitEnabledModuleStates));
        ProfileDataRetention.preserveUnknown(previousData, captured, Vape.INSTANCE.getModManager().getTopLevelModules(),
                Vape.INSTANCE.getModManager().getAllModules(), Vape.INSTANCE.getValueManager().getValues());
        ProfileDataRetention.preserveUnknown(previousPublished, capturedPublished, Vape.INSTANCE.getModManager().getTopLevelModules(),
                Vape.INSTANCE.getModManager().getAllModules(), Vape.INSTANCE.getValueManager().getValues());
        this.data = captured;
        this.publishedData = capturedPublished;
        this.enabledModuleStates = captured.getAsJsonObject("enabled");
        this.legitEnabledModuleStates = captured.getAsJsonObject("legit_enabled");
    }

    public synchronized void setDirty(boolean dirty) {
        this.dirty = dirty;
        if (dirty) ++this.dirtyRevision;
    }

    public synchronized long getDirtyRevision() {
        return this.dirtyRevision;
    }

    /** An older network response must not clear a newer edit. */
    public synchronized void clearDirtyIfUnchanged(long revision) {
        if (this.dirtyRevision == revision) this.dirty = false;
    }

    public JsonObject serializeCurrentData(boolean forPublication) {
        JsonObject serializedData = new JsonObject();
        serializedData.add("modules", (JsonElement)Vape.INSTANCE.getModManager().toJson(forPublication));
        serializedData.add("favorites", (JsonElement)Vape.INSTANCE.getModuleProfileMetadataCodec().toJson());
        serializedData.add("values", (JsonElement)Vape.INSTANCE.getValueManager().toJson());
        serializedData.add("macros", (JsonElement)Vape.INSTANCE.getMacrosManager().toJson());
        serializedData.add("search", (JsonElement)Vape.INSTANCE.getSearch().toJson());
        serializedData.add("frames", (JsonElement)gg.vape.module.none.ClientSettings.INSTANCE.serializeFrameStates());
        return serializedData;
    }

    public synchronized JsonObject copyPublishedData() {
        if (this.publishedData == null) return null;
        JsonObject publishedDataCopy = ConfigJsonUtils.deepCopy(this.publishedData);
        publishedDataCopy.remove("sortOrder");
        return publishedDataCopy;
    }

    public Profile(String name, String clientVersion, boolean saveQueued) {
        this.enabledModuleStates = new JsonObject();
        this.legitEnabledModuleStates = new JsonObject();
        this.name = name;
        this.clientVersion = clientVersion;
        this.saveQueued = saveQueued;
        this.updateTimestamp();
    }

    public void setDraft(boolean draft) {
        this.draft = draft;
    }

    public void setOnlineId(@Nullable UUID onlineId) {
        this.onlineId = onlineId;
    }

    public static void setRuntimeState(boolean runtimeState) {
        Profile.runtimeState = runtimeState;
    }

    public String getClientVersion() {
        return this.clientVersion;
    }

    public synchronized JsonObject getPublishedData() {
        return this.publishedData;
    }

    public synchronized JsonObject toJson(boolean useRemoteFormat) {
        JsonObject object = new JsonObject();
        object.addProperty("uuid", this.localId.toString());
        if (this.onlineId != null) {
            object.addProperty("profileId", this.onlineId.toString());
        }
        if (useRemoteFormat && (this.clientVersion == null || this.clientVersion.isEmpty())) {
            this.clientVersion = "4.21";
        }
        object.addProperty("name", this.name.length() > 48 ? this.name.substring(0, 47) : this.name);
        object.addProperty(useRemoteFormat ? "vapeVersion" : "version", this.clientVersion);
        JsonObject serializedData = this.data == null ? new JsonObject() : ConfigJsonUtils.deepCopy(this.data);
        serializedData.add("keybinds", (JsonElement)this.serializeBoundInputs());
        serializedData.addProperty("sortOrder", (Number)this.getCurrentSortIndex());
        object.add("data", (JsonElement)serializedData);
        object.addProperty("is_public", Boolean.valueOf(this.publicProfileFlag));
        object.addProperty("updated", (Number)this.updatedAt);
        if (this.originalUuid != null) {
            object.addProperty("original_uuid", this.originalUuid);
        }
        // Downloaded profiles need their public link across local saves and
        // subsequent private syncs, not just in the initial download response.
        if (this.remoteMetadata != null) object.add("metadata", this.remoteMetadata.toJson());
        return object;
    }

    public List<Mod> getEnabledModules() {
        return Vape.INSTANCE.getModManager().getProfileModules(this.enabledModuleStates);
    }

    public void setUseCount(int useCount) {
        this.useCount = useCount;
    }

    @Nullable
    public UUID getOnlineId() {
        return this.onlineId;
    }

    @Override
    public boolean isActive() {
        return Vape.INSTANCE.getProfilesManager().getActiveProfile().equals(this);
    }

    private void updateTimestamp() {
        this.updatedAt = System.currentTimeMillis();
    }

    public synchronized void setPublishedData(JsonObject publishedData) {
        this.publishedData = publishedData == null ? null : ConfigJsonUtils.deepCopy(publishedData);
    }

    @Override
    public String getDisplayText() {
        return String.format(" %s7[%sr%s%s7]%sr %s", ClientSettings.FORMAT_CODE, ClientSettings.FORMAT_CODE, this.getBindText(), ClientSettings.FORMAT_CODE, ClientSettings.FORMAT_CODE, this.getName());
    }

    public void applyEnabledModuleStates() {
        Vape.INSTANCE.getModManager().applyProfileModuleStates(this);
    }

    public long getUpdatedAt() {
        return this.updatedAt;
    }

    public void setPublicProfile(PublicProfile publicProfile) {
        this.publicProfile = publicProfile;
    }

    public synchronized boolean isDirty() {
        return this.dirty;
    }

    public String getName() {
        return this.name;
    }

    public void loadData(boolean applyModuleStates) {
        JsonArray array;
        if (applyModuleStates && Vape.INSTANCE.getPublicProfileSettings().autoLoadModuleStates.getEffectiveValue().booleanValue()) {
            Vape.INSTANCE.getModManager().disableNonHudModules();
        }
        if (this.data.get("values") != null && !this.data.get("values").isJsonNull()) {
            Vape.INSTANCE.getValueManager().loadJson(this.data.get("values").getAsJsonArray());
        }
        if (this.data.get("modules") != null && !this.data.get("modules").isJsonNull()) {
            Vape.INSTANCE.getModManager().loadJson(this.data.get("modules").getAsJsonArray());
        }
        if (this.data.get("favorites") != null && !this.data.get("favorites").isJsonNull()) {
            Vape.INSTANCE.getModuleProfileMetadataCodec().loadJson(this.data.get("favorites").getAsJsonObject());
        }
        if (this.data.get("macros") != null && !this.data.get("macros").isJsonNull()) {
            Vape.INSTANCE.getMacrosManager().loadJson(this.data.get("macros").getAsJsonArray());
        }
        if (this.data.get("search") != null && !this.data.get("search").isJsonNull()) {
            array = this.data.get("search").getAsJsonArray();
            Vape.INSTANCE.getSearch().loadJson(array);
        }
        if (applyModuleStates && Vape.INSTANCE.getPublicProfileSettings().autoLoadModuleStates.getEffectiveValue().booleanValue()) {
            this.applyEnabledModuleStates();
            // HUD 模块（如 MotionBlur）不参与上面的 enabled 状态恢复：
            // ModManager.applyProfileModuleStates 对 HudModule 直接 continue，
            // 它们的开关只存在 legit_enabled 里。这里必须单独恢复，否则
            // Profile.apply()（启动、切换档案、重载档案都会走）只恢复非 HUD
            // 模块，HUD 模块的开关就永远不会随档案回来。
            this.applyLegitEnabledModuleStates();
        }
        for (Mod mod : Vape.INSTANCE.getModManager().collectMods()) {
            if (!mod.isEnabled()) continue;
            mod.syncSubModuleStates(true, true);
        }
        Vape.INSTANCE.getModManager().disableHiddenModules();
        gg.vape.module.none.ClientSettings.refreshModuleCategoryHeaders();
        gg.vape.module.none.ClientSettings.closeListDropdowns();
        if (this.data.get("frames") != null && !this.data.get("frames").isJsonNull() && Vape.INSTANCE.getPublicProfileSettings().framePositionsPerProfile.getEffectiveValue().booleanValue()) {
            array = this.data.get("frames").getAsJsonArray();
            JsonArray frameGroups = new JsonArray();
            frameGroups.add((JsonElement)array);
            gg.vape.module.none.ClientSettings.INSTANCE.loadFrameStates(frameGroups);
        }
        if (this.data.get("original_uuid") != null && !this.data.get("original_uuid").isJsonNull()) {
            this.originalUuid = this.data.get("original_uuid").getAsString();
        }
    }

    public synchronized void updateData(JsonObject data) {
        this.updateTimestamp();
        this.parseData(ConfigJsonUtils.deepCopy(data));
    }

    public String getFormattedUpdateDate() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM/dd/yy");
        LocalDateTime updatedDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this.updatedAt), ZoneId.systemDefault());
        return formatter.format(updatedDateTime);
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    @Nullable
    public Integer getSortOrder() {
        return this.sortOrder;
    }

    public synchronized void setName(String name) {
        this.name = name;
        this.setDirty(true);
    }

    @Override
    public void onBindActivated() {
        Vape.INSTANCE.getProfilesManager().switchProfile(this);
    }

    public int compareSortOrder(@NotNull Profile profile) {
        return Integer.compare(this.getCurrentSortIndex(), profile.getCurrentSortIndex());
    }

    @Override
    public int compareTo(Profile profile) {
        return this.compareSortOrder(profile);
    }

    public void setPublicProfileFlag(boolean publicProfileFlag) {
        this.publicProfileFlag = publicProfileFlag;
    }

    public boolean isVisible() {
        return this.visible;
    }

    public static boolean isRuntimeCheckEnabled() {
        boolean currentState = Profile.getRuntimeState();
        return true;
    }

    public void apply() {
        this.loadData(true);
    }

    @Deprecated
    public boolean isPublicProfileFlag() {
        return this.publicProfileFlag;
    }

    public static boolean getRuntimeState() {
        return runtimeState;
    }

    public int getCurrentSortIndex() {
        return Vape.INSTANCE.getProfilesManager().getProfiles().indexOf(this);
    }

    public JsonObject getEnabledModuleStates() {
        return this.enabledModuleStates;
    }

    public void applyLegitEnabledModuleStates() {
        Vape.INSTANCE.getModManager().applyHudModuleStates(this.legitEnabledModuleStates);
    }

    private void parseData(JsonObject data) {
        Integer parsedSortOrder;
        JsonObject parsedLegitEnabledStates;
        JsonObject parsedEnabledStates;
        JsonArray keybinds;
        this.data = data;
        JsonArray values = ConfigJsonUtils.getJsonArray(data, "values");
        if (values != null) {
            this.data.add("values", (JsonElement)values);
        }
        if ((keybinds = ConfigJsonUtils.getJsonArray(data, "keybinds")) != null) {
            this.loadBoundInputs(keybinds, false);
        }
        if ((parsedEnabledStates = ConfigJsonUtils.getJsonObject(data, "enabled")) != null) {
            this.enabledModuleStates = parsedEnabledStates;
        }
        if ((parsedLegitEnabledStates = ConfigJsonUtils.getJsonObject(data, "legit_enabled")) != null) {
            this.legitEnabledModuleStates = parsedLegitEnabledStates;
        }
        if ((parsedSortOrder = ConfigJsonUtils.getInteger(data, "sortOrder")) != null) {
            this.sortOrder = parsedSortOrder;
        }
    }

    public void setSaveQueued(boolean saveQueued) {
        this.saveQueued = saveQueued;
    }

    public void setLocalId(UUID localId) {
        this.localId = localId;
    }

    private void captureLegitEnabledModuleStates() {
        this.legitEnabledModuleStates = Vape.INSTANCE.getModManager().getEnabledHudModuleStates();
    }

    public UUID getLocalId() {
        return this.localId;
    }

    @Nullable
    public PublicProfile getPublicProfile() {
        return this.publicProfile;
    }

    public void captureEnabledModuleStates() {
        this.enabledModuleStates = Vape.INSTANCE.getModManager().getEnabledNonHudModuleStates();
    }

    public Profile(String name, String clientVersion) {
        this(name, clientVersion, false);
    }

    static {
        Profile.setRuntimeState(false);
        long marker = 2432912498588909616L;
        SERIALIZATION_MARKER = (int)marker;
    }

    @Nullable
    public ProfileRemoteMetadata getRemoteMetadata() {
        return this.remoteMetadata;
    }

    @Override
    public void setBoundInputs(List<Integer> inputCodes) {
        ArrayList<Integer> validInputCodes = new ArrayList<Integer>();
        for (Integer inputCode : inputCodes) {
            int mouseButton;
            if (inputCode < 0 && (mouseButton = inputCode + 100) <= 1) continue;
            validInputCodes.add(inputCode);
        }
        super.setBoundInputs(validInputCodes);
    }

    public int getUseCount() {
        return this.useCount;
    }

    public void setVisible(boolean visible) {
        this.visible = visible;
    }

    @Nullable
    public ProfileSnapshot createSnapshot(boolean usePublishedData) {
        Object manager = Vape.INSTANCE.getProfilesManager();
        synchronized (manager == null ? this : manager) {
            JsonObject snapshotData;
            synchronized (this) {
                JsonObject source = usePublishedData && this.publishedData != null ? this.publishedData : this.data;
                snapshotData = source == null ? null : ConfigJsonUtils.deepCopy(source);
            }
            JsonArray modules = snapshotData == null ? null : ConfigJsonUtils.getJsonArray(snapshotData, "modules");
            return modules == null ? null : new ProfileSnapshot(this, modules, snapshotData);
        }
    }

    public boolean isSaveQueued() {
        return this.saveQueued;
    }

    public void setSortOrder(@NotNull Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public synchronized JsonObject getData() {
        return this.data;
    }

    public Profile loadJson(JsonObject object) {
        String parsedOriginalUuid;
        Long parsedUpdatedAt;
        JsonObject parsedData;
        Boolean legacyPublicFlag;
        String vapeVersion;
        String profileId;
        String parsedName;
        String uuid = ConfigJsonUtils.getString(object, "uuid");
        if (uuid != null) {
            this.localId = UUID.fromString(uuid);
        }
        if ((parsedName = ConfigJsonUtils.getString(object, "name")) != null) {
            this.name = parsedName;
            if (this.name.startsWith("b64:")) {
                this.name = Base64Util.decodeUtf8Base64(this.name.substring(4));
            }
        } else {
            this.name = "Unknown";
        }
        if ((profileId = ConfigJsonUtils.getString(object, "profileId")) != null) {
            this.onlineId = UUID.fromString(profileId);
        } else {
            this.setDirty(true);
        }
        String version = ConfigJsonUtils.getString(object, "version");
        if (version != null) {
            this.clientVersion = version;
        }
        if ((vapeVersion = ConfigJsonUtils.getString(object, "vapeVersion")) != null) {
            this.clientVersion = vapeVersion;
        }
        if ((legacyPublicFlag = ConfigJsonUtils.getBoolean(object, "version")) != null) {
            this.publicProfileFlag = legacyPublicFlag;
        }
        if ((parsedData = ConfigJsonUtils.getJsonObject(object, "data")) != null) {
            this.parseData(parsedData);
        } else {
            this.parseData(new JsonObject());
        }
        if ((parsedUpdatedAt = ConfigJsonUtils.getLong(object, "updated")) != null) {
            this.setUpdatedAt(parsedUpdatedAt);
        }
        if ((parsedOriginalUuid = ConfigJsonUtils.getString(object, "original_uuid")) != null) {
            this.originalUuid = parsedOriginalUuid;
        }
        this.remoteMetadata = ProfileRemoteMetadata.fromJson(object.get("metadata"));
        return this;
    }

}
