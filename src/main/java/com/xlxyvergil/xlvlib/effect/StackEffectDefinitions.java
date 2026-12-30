package com.xlxyvergil.xlvlib.effect;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Platform-neutral synchronized stack JSON contract. */
public final class StackEffectDefinitions {
    public static final String KEY = "xlvlib_stack_effects";
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Set<String> FIELDS = Set.of("trigger", "effects_by_rank", "max_stacks", "duration_seconds", "hidden", "legacy_effects");
    private StackEffectDefinitions() {}

    public record Definition(String trigger, Map<Integer, String> effectsByRank,
                             int maxStacks, int durationTicks, boolean hidden,
                             List<String> legacyEffects) {
        public Definition {
            effectsByRank = Map.copyOf(effectsByRank);
            legacyEffects = List.copyOf(legacyEffects);
        }
    }

    public static List<Definition> parse(JsonObject raw, int maxRank, Predicate<String> validTrigger) {
        if (raw == null || !raw.has(KEY)) return List.of();
        if (maxRank < 0 || validTrigger == null) throw invalid("invalid max rank or trigger validator");
        JsonElement value = raw.get(KEY);
        if (!value.isJsonArray()) throw invalid("expected array");
        List<Definition> result = new ArrayList<>();
        for (JsonElement item : value.getAsJsonArray()) {
            result.add(parseEntry(item, maxRank, validTrigger));
        }
        return List.copyOf(result);
    }

    public record Entry(int index, Definition definition) { }

    /** Runtime decoding preserves original indices. Index -1 denotes the field itself. */
    public static List<Entry> parseEntries(JsonObject raw, int maxRank, Predicate<String> validTrigger,
                                           java.util.function.BiConsumer<Integer, String> onError) {
        if (raw == null || !raw.has(KEY)) return List.of();
        if (maxRank < 0 || validTrigger == null) throw invalid("invalid max rank or trigger validator");
        JsonElement value = raw.get(KEY);
        if (!value.isJsonArray()) {
            onError.accept(-1, "expected array");
            return List.of();
        }
        JsonArray entries = value.getAsJsonArray();
        List<Entry> result = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            try {
                result.add(new Entry(i, parseEntry(entries.get(i), maxRank, validTrigger)));
            } catch (IllegalArgumentException ex) {
                onError.accept(i, ex.getMessage());
            }
        }
        return List.copyOf(result);
    }

    private static Definition parseEntry(JsonElement item, int maxRank, Predicate<String> validTrigger) {
        if (!item.isJsonObject()) throw invalid("expected entry object");
        JsonObject o = item.getAsJsonObject();
        for (String field : o.keySet()) if (!FIELDS.contains(field)) throw invalid("unknown field " + bounded(field));
        String trigger = string(o.get("trigger"), "trigger");
        if (!validTrigger.test(trigger)) throw invalid("unknown trigger " + bounded(trigger));
        JsonElement mapping = o.get("effects_by_rank");
        if (mapping == null || !mapping.isJsonObject()) throw invalid("expected effects_by_rank object");
        JsonObject ranks = mapping.getAsJsonObject();
        if ((long) ranks.size() != (long) maxRank + 1) throw invalid("effects_by_rank must contain exactly 0..maxLevel");
        Map<Integer, String> effects = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < ranks.size(); i++) {
            String id = resourceId(ranks.get(Integer.toString(i)), "rank " + i);
            if (!seen.add(id)) throw invalid("duplicate mapped effect " + bounded(id));
            effects.put(i, id);
        }
        int cap = integer(o.get("max_stacks"), "max_stacks", 1, 256);
        JsonElement secondsElement = o.get("duration_seconds");
        if (secondsElement == null || !secondsElement.isJsonPrimitive() || !secondsElement.getAsJsonPrimitive().isNumber()) throw invalid("expected numeric duration_seconds");
        double seconds = secondsElement.getAsDouble();
        double ticks = Math.ceil(seconds * 20.0);
        if (!Double.isFinite(seconds) || seconds <= 0 || !Double.isFinite(ticks) || ticks < 1 || ticks > Integer.MAX_VALUE) throw invalid("duration_seconds outside tick range");
        boolean hidden = false;
        if (o.has("hidden")) {
            JsonElement h = o.get("hidden");
            if (!h.isJsonPrimitive() || !h.getAsJsonPrimitive().isBoolean()) throw invalid("expected boolean hidden");
            hidden = h.getAsBoolean();
        }
        List<String> legacy = new ArrayList<>();
        if (o.has("legacy_effects")) {
            JsonElement old = o.get("legacy_effects");
            if (!old.isJsonArray()) throw invalid("expected legacy_effects array");
            for (JsonElement e : old.getAsJsonArray()) {
                String id = resourceId(e, "legacy effect");
                if (!seen.add(id)) throw invalid("duplicate or overlapping effect " + bounded(id));
                legacy.add(id);
            }
        }
        return new Definition(trigger, effects, cap, (int) ticks, hidden, legacy);
    }

    private static int integer(JsonElement e, String field, int min, int max) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw invalid("expected integer " + field);
        try {
            int n = new BigDecimal(e.getAsString()).intValueExact();
            if (n < min || n > max) throw invalid(field + " out of range");
            return n;
        } catch (ArithmeticException | NumberFormatException ex) { throw invalid("invalid integer " + field); }
    }
    private static String string(JsonElement e, String field) {
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw invalid("expected string " + field);
        return e.getAsString();
    }
    private static String resourceId(JsonElement e, String field) {
        String id = string(e, field);
        if (id.length() > 256 || !ID.matcher(id).matches()) throw invalid("invalid resource id in " + field);
        return id;
    }
    private static String bounded(String s) { return s.length() <= 128 ? s : s.substring(0, 128); }
    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(KEY + ": " + message); }
}
