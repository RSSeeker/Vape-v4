package gg.vape.friend;

import com.google.gson.JsonObject;
import gg.vape.Vape;
import gg.vape.config.ConfigJsonUtils;
import gg.vape.friend.FriendEntry;
import gg.vape.utils.Base64Util;

public class Friend
extends FriendEntry {
    private volatile String name;
    private volatile String alias;

    @Override
    public String getName() {
        return this.name;
    }

    public Friend(String name, String alias) {
        this.name = name;
        this.alias = alias;
    }


    @Override
    public Friend loadJson(JsonObject jsonObject) {
        this.name = ConfigJsonUtils.getDecodedBase64String(jsonObject, "name_2");
        this.alias = ConfigJsonUtils.getDecodedBase64String(jsonObject, "alias_2");
        Boolean target = ConfigJsonUtils.getBoolean(jsonObject, "target");
        if (target != null) this.setTargeted(target.booleanValue());
        this.loadLegacyFields(jsonObject);
        if (this.name != null) this.name = this.name.trim();
        if ((this.alias == null || this.alias.trim().isEmpty()) && this.name != null) this.alias = this.name;
        return this;
    }

    @Override
    public String getAlias() {
        return this.alias;
    }

    private void loadLegacyFields(JsonObject jsonObject) {
        if (jsonObject.get("name") != null && !jsonObject.get("name").isJsonNull()) {
            this.name = jsonObject.get("name").getAsString();
        }
        if (jsonObject.get("alias") != null && !jsonObject.get("alias").isJsonNull()) {
            this.alias = jsonObject.get("alias").getAsString();
        }
    }

    @Override
    public String getDisplayName() {
        if (Vape.INSTANCE.getFriendManager().useAlias.getEffectiveValue().booleanValue()) {
            return this.getAlias();
        }
        return this.name;
    }

    @Override
    public JsonObject toJson() {
        JsonObject jsonObject = new JsonObject();
        jsonObject.addProperty("name_2", Base64Util.encodeUtf8Base64(this.name));
        jsonObject.addProperty("alias_2", Base64Util.encodeUtf8Base64(this.alias));
        jsonObject.addProperty("target", Boolean.valueOf(this.isTargeted()));
        return jsonObject;
    }

    public void setAlias(String alias) {
        String normalized = alias == null || alias.trim().isEmpty() ? this.name : alias.trim();
        if (normalized != null && normalized.equals(this.alias)) return;
        this.alias = normalized;
        if (Vape.INSTANCE.getFriendManager() != null) Vape.INSTANCE.getFriendManager().friendChanged(this);
    }
}

