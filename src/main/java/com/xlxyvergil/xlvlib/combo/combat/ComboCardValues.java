package com.xlxyvergil.xlvlib.combo.combat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.weapon.WeaponModNbt;
import com.xlxyvergil.xlvlib.weapon.WeaponMods;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Resolves the current weapon's installed cards, not the player's inventory. */
final class ComboCardValues {
    record Values(double extra, double crit) { }

    private ComboCardValues() { }

    static Values read(ItemStack weapon) {
        double extra = 0, crit = 0;
        for (var installed : WeaponMods.readInstalled(weapon)) {
            ItemStack card = installed.stack();
            ResourceLocation id = WeaponModNbt.readVariantId(card);
            if (id == null) continue;
            FusionData fusion = FusionData.from(card);
            int rank = fusion.level();
            if (rank < 0 || rank > fusion.maxLevel()) continue;
            JsonObject raw = ItemVariantDatapackSource.findRawJson(id);
            if (raw == null || !raw.has("xlvlib_combo") || !raw.get("xlvlib_combo").isJsonObject()) continue;
            JsonObject combo = raw.getAsJsonObject("xlvlib_combo");
            extra += number(combo.get("extra_combo_chance")) * (rank + 1.0);
            crit += at(combo.get("crit_chance_per_multiplier"), rank, fusion.maxLevel());
        }
        return new Values(finite(extra), finite(crit));
    }

    private static double at(JsonElement element, int rank, int maxLevel) {
        if (element == null || !element.isJsonArray()) return 0;
        JsonArray array = element.getAsJsonArray();
        if (maxLevel < 0 || array.size() != (long) maxLevel + 1 || rank >= array.size()) return 0;
        for (JsonElement value : array) if (!validNumber(value)) return 0;
        return number(array.get(rank));
    }

    private static boolean validNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && Double.isFinite(value.getAsDouble()) && value.getAsDouble() >= 0;
    }
    private static double number(JsonElement value) { return validNumber(value) ? value.getAsDouble() : 0; }
    private static double finite(double value) { return Double.isFinite(value) ? value : 0; }
}
