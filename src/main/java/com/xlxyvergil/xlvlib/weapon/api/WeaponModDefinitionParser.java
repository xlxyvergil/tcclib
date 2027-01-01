package com.xlxyvergil.xlvlib.weapon.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import net.minecraft.resources.ResourceLocation;

/** Weapon-only parser; generic variant schemas are intentionally unchanged. */
public final class WeaponModDefinitionParser {
    private WeaponModDefinitionParser() { }

    public static ItemVariantDefinition parse(ResourceLocation id, JsonElement element) {
        if (element == null || !element.isJsonObject()) return null;
        JsonObject raw = element.getAsJsonObject();
        WeaponModDefinitionHeader header = WeaponModDefinitionHeader.parse(id, raw);
        WeaponModEffectTypes.decodeDefinition(id, raw);
        if (raw.has("host") || raw.has("owner")) {
            throw new IllegalArgumentException("Host overrides are not supported");
        }
        if (header.groupKey().toString().equals("xlvlib:riven")) {
            throw new IllegalArgumentException("xlvlib:riven is reserved");
        }
        // The existing view remains usable while weapon consumers migrate. These compatibility
        // fields are synthetic only: stored and synchronized JSON is always the original data.
        JsonObject view = raw.deepCopy();
        if (!view.has("series")) view.addProperty("series", header.groupKey().getPath());
        view.addProperty("modelPredicateValue", 0);
        JsonArray groups = new JsonArray();
        groups.add(header.identity().slotGroupId().toString());
        view.add("slotGroups", groups);
        return ItemVariantDefinition.fromJson(id, view);
    }
}
