package com.xlxyvergil.xlvlib.combo.combat;

import java.util.ArrayList;
import java.util.List;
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

    private record Schema(double extraPerRank, List<Double> critByRank) { }
    private static final Schema EMPTY = new Schema(0, List.of());
    private static final ItemVariantDatapackSource.Field<Schema> FIELD = (raw, maxLevel) -> {
        JsonElement field = raw.get("xlvlib_combo");
        if (field == null || !field.isJsonObject()) return EMPTY;
        JsonObject combo = field.getAsJsonObject();
        return new Schema(number(combo.get("extra_combo_chance")),
                ranks(combo.get("crit_chance_per_multiplier"), maxLevel));
    };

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
            Schema schema = ItemVariantDatapackSource.field(id, FIELD);
            if (schema == null) continue;
            extra += schema.extraPerRank() * (rank + 1.0);
            if (rank < schema.critByRank().size()) crit += schema.critByRank().get(rank);
        }
        return new Values(finite(extra), finite(crit));
    }

    private static List<Double> ranks(JsonElement element, int maxLevel) {
        if (element == null || !element.isJsonArray() || element.getAsJsonArray().size() != (long) maxLevel + 1) return List.of();
        List<Double> result = new ArrayList<>();
        for (JsonElement value : element.getAsJsonArray()) {
            if (!validNumber(value)) return List.of();
            result.add(value.getAsDouble());
        }
        return List.copyOf(result);
    }

    private static boolean validNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && Double.isFinite(value.getAsDouble()) && value.getAsDouble() >= 0;
    }
    private static double number(JsonElement value) { return validNumber(value) ? value.getAsDouble() : 0; }
    private static double finite(double value) { return Double.isFinite(value) ? value : 0; }
}
