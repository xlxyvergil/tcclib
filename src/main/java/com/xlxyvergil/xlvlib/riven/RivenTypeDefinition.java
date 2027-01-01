package com.xlxyvergil.xlvlib.riven;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Parsed data identity and restrictions for a Lib-owned riven type, not the legacy enum. */
public record RivenTypeDefinition(ResourceLocation id, boolean unrestricted,
                                  List<ResourceLocation> weaponKinds, Set<String> fireModes,
                                  String translationKey, ResourceLocation icon) {
    public RivenTypeDefinition(ResourceLocation id, boolean unrestricted, List<ResourceLocation> weaponKinds, Set<String> fireModes) {
        this(id, unrestricted, weaponKinds, fireModes, null, null);
    }
    public static final String DIRECTORY = "riven_types";

    public RivenTypeDefinition {
        Objects.requireNonNull(id, "id");
        if (!id.getNamespace().equals("xlvlib")) throw new IllegalArgumentException("Riven type must be in xlvlib");
        weaponKinds = List.copyOf(weaponKinds);
        fireModes = Set.copyOf(fireModes);
        if (unrestricted && (!weaponKinds.isEmpty() || !fireModes.isEmpty())) {
            throw new IllegalArgumentException("Unrestricted type cannot have restrictions");
        }
        if (!unrestricted && weaponKinds.isEmpty()) throw new IllegalArgumentException("Missing weapon kinds");
        if (!Set.of("auto", "semi", "burst").containsAll(fireModes)) {
            throw new IllegalArgumentException("Invalid fire mode");
        }
    }

    /** Parsing checks syntax only; the reload pipeline must resolve all referenced weapon types. */
    public static RivenTypeDefinition parse(ResourceLocation id, JsonObject json) {
        Objects.requireNonNull(json, "json");
        if (json.has("host") || json.has("owner") || json.has("group") || json.has("slotGroup")) {
            throw new IllegalArgumentException("Riven type cannot override host, owner, group or slot");
        }
        String translationKey = optionalString(json, "translationKey");
        String iconText = optionalString(json, "icon");
        ResourceLocation icon = iconText == null ? null : ResourceLocation.tryParse(iconText);
        if (iconText != null && (iconText.indexOf(':') <= 0 || icon == null)) throw new IllegalArgumentException("Invalid icon ID");
        if (!json.has("weapon_types")) return new RivenTypeDefinition(id, true, List.of(), Set.of(), translationKey, icon);
        JsonElement element = json.get("weapon_types");
        if (element == null || !element.isJsonObject()) throw new IllegalArgumentException("weapon_types must be an object");
        JsonObject restriction = element.getAsJsonObject();
        LinkedHashSet<String> kinds = strings(restriction, "kinds");
        LinkedHashSet<ResourceLocation> ids = new LinkedHashSet<>();
        for (String kind : kinds) {
            if (kind.indexOf(':') <= 0) throw new IllegalArgumentException("Weapon kind must be a complete ID");
            ResourceLocation parsed = ResourceLocation.tryParse(kind);
            if (parsed == null) throw new IllegalArgumentException("Invalid weapon kind: " + kind);
            ids.add(parsed);
        }
        Set<String> modes = restriction.has("fire_modes") ? strings(restriction, "fire_modes") : Set.of();
        return new RivenTypeDefinition(id, false, List.copyOf(ids), modes, translationKey, icon);
    }

    /** Canonical JSON used by the synchronization layer; contains no pool or instance data. */
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        if (translationKey != null) json.addProperty("translationKey", translationKey);
        if (icon != null) json.addProperty("icon", icon.toString());
        if (!unrestricted) {
            JsonObject restriction = new JsonObject();
            com.google.gson.JsonArray kinds = new com.google.gson.JsonArray();
            for (ResourceLocation kind : weaponKinds) kinds.add(kind.toString());
            restriction.add("kinds", kinds);
            if (!fireModes.isEmpty()) {
                com.google.gson.JsonArray modes = new com.google.gson.JsonArray();
                fireModes.stream().sorted().forEach(modes::add);
                restriction.add("fire_modes", modes);
            }
            json.add("weapon_types", restriction);
        }
        return json;
    }

    private static String optionalString(JsonObject json, String key) {
        if (!json.has(key)) return null;
        JsonElement value = json.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) throw new IllegalArgumentException(key + " must be a string");
        String text = value.getAsString();
        if (text.isBlank() || !text.equals(text.trim())) throw new IllegalArgumentException("Invalid " + key);
        return text;
    }

    private static LinkedHashSet<String> strings(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().isEmpty()) {
            throw new IllegalArgumentException(key + " must be a nonempty array");
        }
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (JsonElement entry : value.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(key + " must contain strings");
            }
            String text = entry.getAsString();
            if (text.isEmpty() || !text.equals(text.trim())) throw new IllegalArgumentException("Invalid " + key);
            result.add(text);
        }
        return result;
    }
}
