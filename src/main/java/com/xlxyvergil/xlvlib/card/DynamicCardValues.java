package com.xlxyvergil.xlvlib.card;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import net.minecraft.resources.ResourceLocation;
import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generic parser for non-attribute card values in variant JSON under {@link #FIELD}.
 *
 * <p>Each entry is either a constant number or a linear formula
 * {@code {"base": <number>, "per_rank": <number>}} resolved as {@code base + per_rank × level}
 * (per_rank optional, default 0). Keys are interpreted by content mods (for example XLCustom's
 * bow effects); the library only parses and scales them, so a data pack overriding a card JSON
 * changes the numbers without any Java change.</p>
 *
 * <p>Malformed values fail closed with a one-time warning per reason; absent fields are valid and
 * simply expose no keys.</p>
 */
public final class DynamicCardValues {
    public static final String FIELD = "xlvlib_dynamic_values";
    public enum Status { ABSENT, VALID, INVALID }

    public record Formula(double base, double perRank) {
        public double at(int rank) {
            return base + perRank * Math.max(0, rank);
        }
    }

    public record Result(Status status, Map<String, Formula> values, @Nullable String error) {
        public Result {
            values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
        }
        public boolean isValid() { return status == Status.VALID; }
        public boolean isAbsent() { return status == Status.ABSENT; }
        @Nullable public Formula find(String key) { return values.get(key); }
        public double value(String key, @Nullable FusionData fusion, double fallback) {
            if (!isValid() || fusion == null) return fallback;
            Formula formula = values.get(key);
            if (formula == null) return fallback;
            double resolved = formula.at(fusion.level());
            return Double.isFinite(resolved) ? resolved : fallback;
        }
    }

    record Parsed(Status status, Map<String, Formula> values, String error) { }
    private record CacheEntry(WeakReference<JsonObject> raw, Map<ResourceLocation, Parsed> variants) { }
    private static final List<CacheEntry> CACHE = new ArrayList<>();
    private static final Map<String, Boolean> WARNED = new LinkedHashMap<>(128, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) { return size() > 1024; }
    };
    private static final Set<String> FORMULA_FIELDS = Set.of("base", "per_rank");

    private DynamicCardValues() { }

    public static Result resolve(@Nullable ResourceLocation variantId) {
        if (variantId == null) return new Result(Status.ABSENT, Map.of(), null);
        JsonObject raw = ItemVariantDatapackSource.findRawJson(variantId);
        return resolveFromJson(variantId, raw);
    }

    /** Resolve only against the caller-verified source. */
    public static Result resolveFromJson(@Nullable ResourceLocation variantId, @Nullable JsonObject raw) {
        if (variantId == null || raw == null) return new Result(Status.ABSENT, Map.of(), null);
        Parsed parsed = cached(raw, variantId);
        if (parsed.status == Status.INVALID) return invalid(variantId, parsed.error);
        if (parsed.status == Status.ABSENT) return new Result(Status.ABSENT, Map.of(), null);
        return new Result(Status.VALID, parsed.values, null);
    }

    private static synchronized Parsed cached(JsonObject raw, ResourceLocation variant) {
        CacheEntry found = null;
        for (Iterator<CacheEntry> it = CACHE.iterator(); it.hasNext();) {
            CacheEntry entry = it.next();
            JsonObject existing = entry.raw().get();
            if (existing == null) it.remove();
            else if (existing == raw) found = entry;
        }
        if (found == null) {
            found = new CacheEntry(new WeakReference<>(raw), new HashMap<>());
            CACHE.add(found);
        }
        return found.variants().computeIfAbsent(variant, id -> parse(raw, id));
    }

    static Parsed parse(JsonObject raw, ResourceLocation variant) {
        if (!raw.has(FIELD)) return new Parsed(Status.ABSENT, Map.of(), null);
        try {
            JsonElement field = raw.get(FIELD);
            if (!field.isJsonObject()) throw new IllegalArgumentException(FIELD + " must be an object");
            JsonObject obj = field.getAsJsonObject();
            Map<String, Formula> values = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : obj.entrySet()) {
                String key = entry.getKey();
                if (key == null || key.isEmpty() || key.length() > 128) {
                    throw new IllegalArgumentException("invalid key in " + FIELD);
                }
                values.put(key, parseFormula(entry.getValue(), key));
            }
            return new Parsed(Status.VALID, Collections.unmodifiableMap(values), null);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return new Parsed(Status.INVALID, Map.of(), ex.getMessage());
        }
    }

    private static Formula parseFormula(JsonElement element, String key) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            double base = element.getAsDouble();
            if (!Double.isFinite(base)) throw new IllegalArgumentException(FIELD + "." + key + " must be finite");
            return new Formula(base, 0.0D);
        }
        if (!element.isJsonObject()) {
            throw new IllegalArgumentException(FIELD + "." + key + " must be a number or formula object");
        }
        JsonObject obj = element.getAsJsonObject();
        for (String name : obj.keySet()) {
            if (!FORMULA_FIELDS.contains(name)) {
                throw new IllegalArgumentException(FIELD + "." + key + " has unknown field " + name);
            }
        }
        JsonElement baseElement = obj.get("base");
        if (baseElement == null || !baseElement.isJsonPrimitive() || !baseElement.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(FIELD + "." + key + " base must be a number");
        }
        double base = baseElement.getAsDouble();
        if (!Double.isFinite(base)) throw new IllegalArgumentException(FIELD + "." + key + " base must be finite");
        double perRank = 0.0D;
        if (obj.has("per_rank")) {
            JsonElement perRankElement = obj.get("per_rank");
            if (!perRankElement.isJsonPrimitive() || !perRankElement.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException(FIELD + "." + key + " per_rank must be a number");
            }
            perRank = perRankElement.getAsDouble();
            if (!Double.isFinite(perRank)) throw new IllegalArgumentException(FIELD + "." + key + " per_rank must be finite");
        }
        return new Formula(base, perRank);
    }

    private static Result invalid(@Nullable ResourceLocation variant, String reason) {
        warn("invalid " + variant + " " + reason, "Invalid {} for variant {}: {}", FIELD, variant, reason);
        return new Result(Status.INVALID, Map.of(), reason);
    }

    private static synchronized void warn(String key, String message, Object... args) {
        if (WARNED.putIfAbsent(key, Boolean.TRUE) == null) Xlvlib.LOGGER.warn(message, args);
    }
}
