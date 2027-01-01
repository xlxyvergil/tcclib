package com.xlxyvergil.xlvlib.weapon.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** Strict identity and exclusive-group fields for weapon_mods, not generic variant sources. */
public record WeaponModDefinitionHeader(WeaponModIdentity identity, ResourceLocation groupKey) {
    public WeaponModDefinitionHeader {
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(groupKey, "groupKey");
        if (!identity.definitionId().getNamespace().equals(groupKey.getNamespace())) {
            throw new IllegalArgumentException("Group namespace must match definition namespace");
        }
    }

    /** Parse only the weapon-specific header. The caller must report and reject invalid definitions. */
    public static WeaponModDefinitionHeader parse(ResourceLocation definitionId, JsonObject json) {
        Objects.requireNonNull(definitionId, "definitionId");
        Objects.requireNonNull(json, "json");
        if (json.has("slotGroups")) {
            throw new IllegalArgumentException("slotGroups is not supported");
        }
        String slotGroup = stringField(json, "slotGroup");
        if (slotGroup.indexOf(':') <= 0) {
            throw new IllegalArgumentException("slotGroup must be a complete ID");
        }
        ResourceLocation slotId = ResourceLocation.tryParse(slotGroup);
        String group = stringField(json, "group");
        if (group.indexOf(':') >= 0) {
            throw new IllegalArgumentException("group must be a local path");
        }
        ResourceLocation groupId = ResourceLocation.tryParse(definitionId.getNamespace() + ":" + group);
        if (slotId == null || groupId == null) {
            throw new IllegalArgumentException("Invalid slotGroup or group");
        }
        return new WeaponModDefinitionHeader(new WeaponModIdentity(definitionId, slotId), groupId);
    }

    private static String stringField(JsonObject json, String name) {
        JsonElement value = json.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(name + " must be a string");
        }
        String result = value.getAsString();
        if (result.isEmpty() || !result.equals(result.trim())) {
            throw new IllegalArgumentException(name + " must be nonempty and unpadded");
        }
        return result;
    }
}
