package com.xlxyvergil.xlvlib.effect;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Strict decoder for the synchronized variant data, shared by execution and tooltips. */
public final class TriggeredEffects {
    public static final String KEY = "xlvlib_triggered_effects";
    private static final Logger LOGGER = LoggerFactory.getLogger(TriggeredEffects.class);
    private static final Set<String> DIAGNOSTICS = new HashSet<>();
    private static final int MAX_DIAGNOSTICS = 256;
    private TriggeredEffects() {}

    public enum Status { ABSENT, VALID, INVALID }
    public enum Type { ON_HEADSHOT, ON_GUN_KILL, ON_OWNER_KILL }
    public record Definition(ResourceLocation id, Type type, ResourceLocation effectId, MobEffect effect,
                             int baseLevel, int levelsPerRank, int durationSeconds) {}
    public record Parsed(Status status, List<Definition> definitions) {
        public Parsed { definitions = List.copyOf(definitions); }
    }

    public static Parsed resolve(ResourceLocation variantId) {
        return parse(ItemVariantDatapackSource.findRawJson(variantId), variantId);
    }

    public static Parsed parse(JsonObject raw, ResourceLocation variantId) {
        return parse(raw, variantId, id -> BuiltInRegistries.MOB_EFFECT.containsKey(id)
                ? BuiltInRegistries.MOB_EFFECT.get(id) : null);
    }

    static Parsed parse(JsonObject raw, ResourceLocation variantId, Function<ResourceLocation, MobEffect> resolver) {
        if (raw == null || !raw.has(KEY)) return new Parsed(Status.ABSENT, List.of());
        try {
            var specs = decode(raw.get(KEY));
            List<Definition> definitions = new ArrayList<>(specs.size());
            for (Spec spec : specs) {
                MobEffect effect = resolver.apply(spec.effectId());
                if (effect == null) throw new IllegalArgumentException("unknown effect " + spec.effectId() + " for " + spec.id());
                definitions.add(new Definition(spec.id(), spec.type(), spec.effectId(), effect,
                        spec.baseLevel(), spec.levelsPerRank(), spec.durationSeconds()));
            }
            return new Parsed(Status.VALID, definitions);
        } catch (IllegalArgumentException error) {
            diagnose(variantId, error.getMessage());
            return new Parsed(Status.INVALID, List.of());
        }
    }

    record Spec(ResourceLocation id, Type type, ResourceLocation effectId,
                int baseLevel, int levelsPerRank, int durationSeconds) {}

    /** Decode structure before touching the game registry. */
    static List<Spec> decode(JsonElement value) {
        if (!value.isJsonArray()) throw new IllegalArgumentException("expected array");
        List<Spec> definitions = new ArrayList<>();
        Set<ResourceLocation> ids = new HashSet<>();
        for (JsonElement element : value.getAsJsonArray()) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("expected object");
            JsonObject entry = element.getAsJsonObject();
            fields(entry, Set.of("id", "type", "effect", "baseLevel", "levelsPerRank", "params"));
            ResourceLocation id = id(entry, "id");
            if (!ids.add(id)) throw new IllegalArgumentException("duplicate id " + id);
            Type type = switch (string(entry, "type")) {
                case "on_headshot" -> Type.ON_HEADSHOT;
                case "on_gun_kill" -> Type.ON_GUN_KILL;
                case "on_owner_kill" -> Type.ON_OWNER_KILL;
                default -> throw new IllegalArgumentException("unknown type for " + id);
            };
            ResourceLocation effectId = id(entry, "effect");
            int base = integer(entry, "baseLevel", 1, 128);
            int increment = integer(entry, "levelsPerRank", 0, 127);
            JsonElement paramsValue = entry.get("params");
            if (paramsValue == null || !paramsValue.isJsonObject()) throw new IllegalArgumentException("invalid params for " + id);
            JsonObject params = paramsValue.getAsJsonObject();
            fields(params, Set.of("durationSeconds"));
            int duration = integer(params, "durationSeconds", 1, Integer.MAX_VALUE / 20);
            definitions.add(new Spec(id, type, effectId, base, increment, duration));
        }
        return List.copyOf(definitions);
    }

    public static void apply(net.minecraft.world.entity.LivingEntity owner, net.minecraft.world.item.ItemStack stack, Type type) {
        if (owner.level().isClientSide) return;
        ResourceLocation variantId = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
        if (variantId == null) return;
        List<Definition> definitions = resolve(variantId).definitions();
        if (definitions.isEmpty()) return;
        int rank = com.xlxyvergil.xlvlib.fusion.FusionData.from(stack).level();
        for (Definition definition : definitions) {
            if (definition.type() == type) owner.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    BuiltInRegistries.MOB_EFFECT.wrapAsHolder(definition.effect()), definition.durationSeconds() * 20,
                    displayLevel(definition, rank) - 1, false, false, true));
        }
    }

    public static int displayLevel(Definition definition, int rank) {
        return (int) Math.min(128L, (long) definition.baseLevel() + (long) Math.max(0, rank) * definition.levelsPerRank());
    }

    private static void fields(JsonObject object, Set<String> allowed) {
        if (!object.keySet().equals(allowed)) throw new IllegalArgumentException("missing or unknown fields: " + object.keySet());
    }
    private static String string(JsonObject object, String key) {
        JsonElement e = object.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("expected string: " + key);
        return e.getAsString();
    }
    private static ResourceLocation id(JsonObject object, String key) {
        String text = string(object, key);
        ResourceLocation id = text.indexOf(':') > 0 ? ResourceLocation.tryParse(text) : null;
        if (id == null) throw new IllegalArgumentException("invalid resource id: " + text);
        return id;
    }
    private static int integer(JsonObject object, String key, int min, int max) {
        JsonElement e = object.get(key);
        if (e == null || !e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("expected integer: " + key);
        try {
            int number = new BigDecimal(e.getAsString()).intValueExact();
            if (number < min || number > max) throw new IllegalArgumentException("out of range: " + key);
            return number;
        } catch (ArithmeticException | NumberFormatException ex) {
            throw new IllegalArgumentException("invalid integer: " + key);
        }
    }
    private static synchronized void diagnose(ResourceLocation variantId, String reason) {
        String message = String.valueOf(variantId) + ": " + reason;
        if (DIAGNOSTICS.size() < MAX_DIAGNOSTICS && DIAGNOSTICS.add(message)) LOGGER.warn("Invalid {} in {}", KEY, message);
    }
}
