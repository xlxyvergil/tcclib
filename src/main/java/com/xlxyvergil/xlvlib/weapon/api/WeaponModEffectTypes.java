package com.xlxyvergil.xlvlib.weapon.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** Registry of reusable, stateless effect decoders keyed by complete effect type ID. */
public final class WeaponModEffectTypes {
    @FunctionalInterface
    public interface Decoder {
        WeaponModEffect decode(ResourceLocation definitionId, JsonObject parameters);
    }

    /** Implementations must keep mutable state in the supplied context, not in the effect. */
    @FunctionalInterface
    public interface WeaponModEffect {
        void apply(WeaponModContext context);
    }

    private static final Map<ResourceLocation, Decoder> TYPES = new LinkedHashMap<>();
    private static boolean frozen;

    private WeaponModEffectTypes() { }

    public static synchronized void register(ResourceLocation id, Decoder decoder) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(decoder, "decoder");
        if (frozen) throw new IllegalStateException("Effect registry is frozen");
        if (TYPES.putIfAbsent(id, decoder) != null) {
            throw new IllegalArgumentException("Duplicate effect type: " + id);
        }
    }

    public static synchronized void freeze() { frozen = true; }

    /** Optional array of {type: "namespace:id", parameters: {...}} entries. */
    public static List<WeaponModEffect> decodeDefinition(ResourceLocation definitionId, JsonObject definition) {
        JsonElement entries = definition.get("xlvlib_weapon_effects");
        if (entries == null) return List.of();
        if (!entries.isJsonArray()) throw new IllegalArgumentException("Invalid effects array in " + definitionId);
        List<WeaponModEffect> result = new ArrayList<>();
        for (JsonElement entry : entries.getAsJsonArray()) {
            if (!entry.isJsonObject()) throw new IllegalArgumentException("Invalid effect entry in " + definitionId);
            JsonObject object = entry.getAsJsonObject();
            JsonElement type = object.get("type");
            JsonElement parameters = object.get("parameters");
            if (type == null || !type.isJsonPrimitive() || !type.getAsJsonPrimitive().isString()
                    || !type.getAsString().contains(":")) {
                throw new IllegalArgumentException("Effect type must be a full ID in " + definitionId);
            }
            ResourceLocation typeId = ResourceLocation.tryParse(type.getAsString());
            if (typeId == null || parameters == null || !parameters.isJsonObject()) {
                throw new IllegalArgumentException("Invalid effect " + type.getAsString() + " in " + definitionId);
            }
            result.add(decode(definitionId, typeId, parameters.getAsJsonObject()));
        }
        return List.copyOf(result);
    }

    private static Map<ResourceLocation, com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition> cachedSnapshot;
    private static final Map<ResourceLocation, com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource.Field<List<WeaponModEffect>>> FIELDS = new LinkedHashMap<>();

    /** Each immutable source entry caches its own decoded effects; reload replaces the entry. */
    private static synchronized List<WeaponModEffect> effectsFor(ResourceLocation id) {
        var source = com.xlxyvergil.xlvlib.weapon.WeaponModDefinitions.source();
        var snapshot = source.variants();
        if (snapshot != cachedSnapshot) {
            cachedSnapshot = snapshot;
            FIELDS.clear();
        }
        if (!snapshot.containsKey(id)) return List.of();
        var field = FIELDS.computeIfAbsent(id, key -> (raw, maxLevel) -> decodeDefinition(key, raw));
        List<WeaponModEffect> result = source.fieldInSource(id, field);
        return result == null ? List.of() : result;
    }

    public static void apply(WeaponModContext context) {
        ResourceLocation id = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(context.modStack());
        if (id == null) return;
        for (WeaponModEffect effect : effectsFor(id)) effect.apply(context);
    }

    public static WeaponModEffect decode(ResourceLocation definitionId, ResourceLocation typeId, JsonObject parameters) {
        Objects.requireNonNull(definitionId, "definitionId");
        Objects.requireNonNull(typeId, "typeId");
        Objects.requireNonNull(parameters, "parameters");
        Decoder decoder;
        synchronized (WeaponModEffectTypes.class) { decoder = TYPES.get(typeId); }
        if (decoder == null) throw new IllegalArgumentException("Unknown effect " + typeId + " in " + definitionId);
        return Objects.requireNonNull(decoder.decode(definitionId, parameters.deepCopy()), "decoded effect");
    }
}
