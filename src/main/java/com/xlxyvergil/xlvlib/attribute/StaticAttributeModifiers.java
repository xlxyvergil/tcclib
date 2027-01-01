package com.xlxyvergil.xlvlib.attribute;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.fusion.FusionData;
import com.xlxyvergil.xlvlib.util.AttributeHelper;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import com.xlxyvergil.xlvlib.weapon.api.ModifierSink;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Opt-in parser and emitter for independent, permanent attribute modifiers. */
public final class StaticAttributeModifiers {
    public static final String FIELD = "xlvlib_attribute_modifiers";
    public enum Status { ABSENT, VALID, INVALID }
    public enum Operation { ADD_VALUE, ADD_MULTIPLIED_BASE, ADD_MULTIPLIED_TOTAL }
    public enum Scaling { FLAT, FUSION_RANK, PER_RANK }
    /** 显示颜色白名单（GENERIC_STATIC_PLAN §2.2），宿主侧再映射到具体样式。 */
    public enum Color { GOLD, WHITE, GRAY, BLUE, AQUA, LIGHT_PURPLE, DARK_PURPLE }
    /** 可选 tooltip 呈现元数据：format/color 走白名单、scale 有限且 >0、absolute/hidden 布尔。 */
    public record Display(@Nullable String format, double scale, @Nullable Color color, boolean absolute, boolean hidden) { }
    public record Declaration(ResourceLocation id, String key, ResourceLocation attributeId,
                              Operation operation, double base, Scaling scaling, List<Double> perRank, @Nullable Display display) {
        public Declaration { perRank = List.copyOf(perRank); }
    }
    public record Resolved(Declaration declaration, double amount) { }
    public record Result(Status status, List<Resolved> modifiers, @Nullable String error) {
        public Result { modifiers = List.copyOf(modifiers); }
        public boolean isValid() { return status == Status.VALID; }
        public boolean isAbsent() { return status == Status.ABSENT; }
        @Nullable public Resolved find(String key) {
            if (!isValid()) return null;
            for (Resolved modifier : modifiers) if (modifier.declaration().key().equals(key)) return modifier;
            return null;
        }
    }
    record Parsed(Status status, List<Declaration> declarations, String error) { }
    private record CacheEntry(WeakReference<JsonObject> raw, Map<ResourceLocation, Parsed> variants) { }
    private static final List<CacheEntry> CACHE = new ArrayList<>();
    private static final Map<String, Boolean> WARNED = new LinkedHashMap<>(128, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) { return size() > 1024; }
    };
    // GENERIC_STATIC_PLAN §3 — 条目 7 字段（6 必需 + 可选 "display"）；display 对象只允许
    //   DISPLAY_FIELDS，format/color 走白名单、scale 有限且 >0、absolute/hidden 布尔、未知键 INVALID。
    private static final Set<String> FIELDS = Set.of("id", "key", "attribute", "operation", "base", "scaling", "display", "per_rank");
    private static final Set<String> DISPLAY_FIELDS = Set.of("format", "scale", "color", "absolute", "hidden");
    // 格式白名单：%.0f%% 整数百分比、%.1f%% 一位小数百分比（Warframe 数据使用）、%.1f 平值。
    private static final Set<String> FORMATS = Set.of("%.0f%%", "%.1f%%", "%.1f");
    private StaticAttributeModifiers() { }

    public static Result resolve(@Nullable ResourceLocation variantId, @Nullable FusionData fusion) {
        if (variantId == null) return invalid(null, "variant id is null");
        JsonObject raw = ItemVariantDatapackSource.findRawJson(variantId);
        return resolveFromJson(variantId, raw, fusion);
    }

    /** Resolve a definition from a caller-verified source without cross-source ID lookup.
     * The caller must ensure that raw belongs to variantId and the expected source.
     */
    public static Result resolveFromJson(@Nullable ResourceLocation variantId, @Nullable JsonObject raw,
                                         @Nullable FusionData fusion) {
        if (variantId == null) return invalid(null, "variant id is null");
        if (raw == null) return new Result(Status.ABSENT, List.of(), null);
        Parsed parsed = cached(raw, variantId);
        if (parsed.status() == Status.INVALID) return invalid(variantId, parsed.error());
        if (parsed.status() == Status.ABSENT) return new Result(Status.ABSENT, List.of(), null);
        List<Resolved> values = new ArrayList<>();
        for (Declaration declaration : parsed.declarations()) {
            if (declaration.scaling() != Scaling.FLAT && fusion == null)
                return invalid(variantId, "scaling requires fusion data");
            double amount;
            if (declaration.scaling() == Scaling.PER_RANK) {
                if (fusion.level() < 0 || fusion.level() > fusion.maxLevel()
                        || declaration.perRank().size() != (long) fusion.maxLevel() + 1)
                    return invalid(variantId, "per_rank does not match fusion level or maxLevel");
                amount = declaration.perRank().get(fusion.level());
            } else {
                amount = declaration.scaling() == Scaling.FLAT ? declaration.base() : fusion.getActualValue(declaration.base());
            }
            if (!Double.isFinite(amount)) return invalid(variantId, "non-finite resolved amount for " + declaration.key());
            values.add(new Resolved(declaration, amount));
        }
        return new Result(Status.VALID, values, null);
    }
    public static Result require(@Nullable ResourceLocation variantId, @Nullable FusionData fusion) {
        Result result = resolve(variantId, fusion);
        return result.isAbsent() ? invalid(variantId, "missing required " + FIELD) : result;
    }
    public static int emit(@Nullable Result result, @Nullable ModifierSink sink) {
        if (result == null || sink == null || !result.isValid()) return 0;
        int count = 0;
        for (Resolved value : result.modifiers()) {
            Declaration declaration = value.declaration();
            var attribute = AttributeHelper.resolveAttribute(declaration.attributeId().toString());
            if (attribute == null) {
                warn("missing attribute " + declaration.attributeId(), "Missing attribute {} for declaration {}", declaration.attributeId(), declaration.id());
                continue;
            }
            AttributeModifier.Operation operation = switch (declaration.operation()) {
                case ADD_VALUE -> AttributeModifier.Operation.ADDITION;
                case ADD_MULTIPLIED_BASE -> AttributeModifier.Operation.MULTIPLY_BASE;
                case ADD_MULTIPLIED_TOTAL -> AttributeModifier.Operation.MULTIPLY_TOTAL;
            };
            sink.add(attribute, operation, value.amount(), declaration.key());
            count++;
        }
        return count;
    }
    private static synchronized Parsed cached(JsonObject raw, ResourceLocation variant) {
        CacheEntry found = null;
        for (Iterator<CacheEntry> it = CACHE.iterator(); it.hasNext();) {
            CacheEntry entry = it.next();
            JsonObject existing = entry.raw().get();
            if (existing == null) it.remove();
            else if (existing == raw) found = entry;
        }
        if (found == null) { found = new CacheEntry(new WeakReference<>(raw), new HashMap<>()); CACHE.add(found); }
        return found.variants().computeIfAbsent(variant, id -> parse(raw, id));
    }
    static Parsed parse(JsonObject raw, ResourceLocation variant) {
        if (!raw.has(FIELD)) return new Parsed(Status.ABSENT, List.of(), null);
        try {
            JsonElement field = raw.get(FIELD);
            if (!field.isJsonArray()) throw new IllegalArgumentException("expected array");
            JsonArray array = field.getAsJsonArray();
            List<Declaration> declarations = new ArrayList<>();
            Set<String> keys = new HashSet<>();
            Set<ResourceLocation> ids = new HashSet<>();
            for (int i = 0; i < array.size(); i++) {
                JsonElement entry = array.get(i);
                if (!entry.isJsonObject()) throw new IllegalArgumentException("entry " + i + " must be an object");
                JsonObject obj = entry.getAsJsonObject();
                if (!FIELDS.containsAll(obj.keySet())) throw new IllegalArgumentException("entry " + i + " has unknown fields");
                String key = string(obj, "key");
                if (!key.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("entry " + i + " invalid key");
                ResourceLocation id = location(string(obj, "id"));
                ResourceLocation attr = location(string(obj, "attribute"));
                if (!id.toString().equals(variant + "/" + key)) throw new IllegalArgumentException("entry " + i + " id does not match variant/key");
                if (!keys.add(key) || !ids.add(id)) throw new IllegalArgumentException("entry " + i + " duplicate key or id");
                Operation operation = switch (string(obj, "operation")) {
                    case "add_value" -> Operation.ADD_VALUE;
                    case "add_multiplied_base" -> Operation.ADD_MULTIPLIED_BASE;
                    case "add_multiplied_total" -> Operation.ADD_MULTIPLIED_TOTAL;
                    default -> throw new IllegalArgumentException("entry " + i + " invalid operation");
                };
                Scaling scaling = switch (string(obj, "scaling")) {
                    case "flat" -> Scaling.FLAT;
                    case "fusion_rank" -> Scaling.FUSION_RANK;
                    case "per_rank" -> Scaling.PER_RANK;
                    default -> throw new IllegalArgumentException("entry " + i + " invalid scaling");
                };
                double base = 0;
                List<Double> perRank = new ArrayList<>();
                if (scaling == Scaling.PER_RANK) {
                    if (obj.has("base") || !obj.has("per_rank") || !obj.get("per_rank").isJsonArray())
                        throw new IllegalArgumentException("entry " + i + " requires per_rank array and no base");
                    JsonArray ranks = obj.getAsJsonArray("per_rank");
                    if (ranks.isEmpty()) throw new IllegalArgumentException("entry " + i + " empty per_rank");
                    for (JsonElement value : ranks) {
                        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber() || !Double.isFinite(value.getAsDouble()))
                            throw new IllegalArgumentException("entry " + i + " per_rank must contain finite numbers");
                        perRank.add(value.getAsDouble());
                    }
                } else {
                    if (obj.has("per_rank")) throw new IllegalArgumentException("entry " + i + " unexpected per_rank");
                    JsonElement baseElement = obj.get("base");
                    if (baseElement == null || !baseElement.isJsonPrimitive() || !baseElement.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("entry " + i + " base must be a number");
                    base = baseElement.getAsDouble();
                    if (!Double.isFinite(base)) throw new IllegalArgumentException("entry " + i + " base must be finite");
                }
                declarations.add(new Declaration(id, key, attr, operation, base, scaling, perRank, parseDisplay(obj, i)));
            }
            return new Parsed(Status.VALID, List.copyOf(declarations), null);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return new Parsed(Status.INVALID, List.of(), ex.getMessage());
        }
    }
    private static String string(JsonObject obj, String name) {
        JsonElement value = obj.get(name);
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isString()) throw new IllegalArgumentException(name + " must be a string");
        return primitive.getAsString();
    }
    private static Display parseDisplay(JsonObject obj, int i) {
        JsonElement element = obj.get("display");
        if (element == null) return null;
        if (!element.isJsonObject()) throw new IllegalArgumentException("entry " + i + " display must be an object");
        JsonObject display = element.getAsJsonObject();
        for (String field : display.keySet()) {
            if (!DISPLAY_FIELDS.contains(field)) throw new IllegalArgumentException("entry " + i + " display has unknown field " + field);
        }
        String format = null;
        if (display.has("format")) {
            format = string(display, "format");
            if (!FORMATS.contains(format)) throw new IllegalArgumentException("entry " + i + " invalid display format: " + format);
        }
        Color color = null;
        if (display.has("color")) {
            String colorName = string(display, "color");
            color = switch (colorName) {
                case "gold" -> Color.GOLD;
                case "white" -> Color.WHITE;
                case "gray" -> Color.GRAY;
                case "blue" -> Color.BLUE;
                case "aqua" -> Color.AQUA;
                case "light_purple" -> Color.LIGHT_PURPLE;
                case "dark_purple" -> Color.DARK_PURPLE;
                default -> throw new IllegalArgumentException("entry " + i + " invalid display color: " + colorName);
            };
        }
        double scale = 1.0;
        if (display.has("scale")) {
            JsonElement scaleElement = display.get("scale");
            if (!scaleElement.isJsonPrimitive() || !scaleElement.getAsJsonPrimitive().isNumber())
                throw new IllegalArgumentException("entry " + i + " display scale must be a number");
            scale = scaleElement.getAsDouble();
            if (!Double.isFinite(scale) || scale <= 0)
                throw new IllegalArgumentException("entry " + i + " display scale must be finite and positive");
        }
        boolean absolute = bool(display, "absolute", false, i);
        boolean hidden = bool(display, "hidden", false, i);
        if (!hidden) {
            if (format == null) throw new IllegalArgumentException("entry " + i + " display format is required when visible");
            if (color == null) throw new IllegalArgumentException("entry " + i + " display color is required when visible");
        }
        return new Display(format, scale, color, absolute, hidden);
    }
    private static boolean bool(JsonObject obj, String name, boolean fallback, int i) {
        JsonElement value = obj.get(name);
        if (value == null) return fallback;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("entry " + i + " display " + name + " must be a boolean");
        return value.getAsBoolean();
    }
    private static ResourceLocation location(String value) {
        if (value.indexOf(':') <= 0 || value.indexOf(':') != value.lastIndexOf(':')) throw new IllegalArgumentException("expected namespaced resource location: " + value);
        ResourceLocation location = ResourceLocation.tryParse(value);
        if (location == null || !location.toString().equals(value)) throw new IllegalArgumentException("invalid resource location: " + value);
        return location;
    }
    private static Result invalid(@Nullable ResourceLocation variant, String reason) {
        warn("invalid " + variant + " " + reason, "Invalid {} for variant {}: {}", FIELD, variant, reason);
        return new Result(Status.INVALID, List.of(), reason);
    }
    private static synchronized void warn(String key, String message, Object... args) {
        if (WARNED.putIfAbsent(key, Boolean.TRUE) == null) Xlvlib.LOGGER.warn(message, args);
    }
}
