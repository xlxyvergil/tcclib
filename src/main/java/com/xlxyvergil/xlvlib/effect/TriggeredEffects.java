package com.xlxyvergil.xlvlib.effect;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDatapackSource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Strict decoder for the synchronized variant data, shared by execution and tooltips. */
public final class TriggeredEffects {
    public static final String KEY = "xlvlib_triggered_effects";

    /** Built-in trigger types dispatched by the library itself. */
    public static final String ON_OWNER_KILL = "on_owner_kill";
    public static final String ON_OWNER_HURT = "on_owner_hurt";
    public static final String ON_HEADSHOT = "on_headshot";
    public static final String ON_HEADSHOT_KILL = "on_headshot_kill";
    public static final String ON_GUN_KILL = "on_gun_kill";
    public static final String ON_EQUIP = "on_equip";

    private static final Logger LOGGER = LoggerFactory.getLogger(TriggeredEffects.class);
    private static final Set<String> DIAGNOSTICS = new HashSet<>();
    private static final int MAX_DIAGNOSTICS = 256;
    private static final int MAX_TYPE_ID_LENGTH = 128;
    private static final Pattern TYPE_ID = Pattern.compile("[a-z0-9_.-]+(:[a-z0-9_./-]+)?");
    private static final ConcurrentHashMap<String, Component> TYPES = new ConcurrentHashMap<>();

    static {
        registerBuiltin(ON_OWNER_KILL, "xlvlib.triggered_effect.on_owner_kill");
        registerBuiltin(ON_OWNER_HURT, "xlvlib.triggered_effect.on_owner_hurt");
        registerBuiltin(ON_HEADSHOT, "xlvlib.triggered_effect.on_headshot");
        registerBuiltin(ON_HEADSHOT_KILL, "xlvlib.triggered_effect.on_headshot_kill");
        registerBuiltin(ON_GUN_KILL, "xlvlib.triggered_effect.on_gun_kill");
        registerBuiltin(ON_EQUIP, "xlvlib.triggered_effect.on_equip");
    }

    private TriggeredEffects() {}

    public enum Status { ABSENT, VALID, INVALID }
    public record Definition(ResourceLocation id, String typeId, ResourceLocation effectId, MobEffect effect,
                             int baseLevel, int levelsPerRank, int durationSeconds) {}
    public record Parsed(Status status, List<Definition> definitions) {
        public Parsed { definitions = List.copyOf(definitions); }
    }

    /**
     * Registers a trigger type id usable in JSON {@code type} fields. Built-in types are registered
     * automatically. Thread-safe; repeating the same registration with an equal display name is a no-op,
     * while a conflicting duplicate is rejected.
     */
    public static void registerType(String typeId, Component displayName) {
        if (typeId == null || typeId.length() > MAX_TYPE_ID_LENGTH || !TYPE_ID.matcher(typeId).matches()) {
            throw new IllegalArgumentException("invalid trigger type id: " + typeId);
        }
        if (displayName == null) {
            throw new IllegalArgumentException("trigger display name required: " + typeId);
        }
        Component previous = TYPES.putIfAbsent(typeId, displayName);
        if (previous != null && !previous.equals(displayName)) {
            throw new IllegalStateException("trigger type already registered: " + typeId);
        }
    }

    public static boolean isRegisteredType(String typeId) {
        return typeId != null && TYPES.containsKey(typeId);
    }

    public static Set<String> registeredTypeIds() {
        return Set.copyOf(TYPES.keySet());
    }

    public static Component typeDisplayName(String typeId) {
        Component name = typeId == null ? null : TYPES.get(typeId);
        return name != null ? name : Component.literal(String.valueOf(typeId));
    }

    private static void registerBuiltin(String typeId, String translationKey) {
        TYPES.put(typeId, Component.translatable(translationKey));
    }

    private record Structure(Status status, List<Spec> specs, String error) { }
    private static final Structure ABSENT = new Structure(Status.ABSENT, List.of(), null);
    private static final ItemVariantDatapackSource.Field<Structure> FIELD = (raw, max) -> structure(raw);

    private static Structure structure(JsonObject raw) {
        if (raw == null || !raw.has(KEY)) return ABSENT;
        try {
            return new Structure(Status.VALID, decodeStructure(raw.get(KEY)), null);
        } catch (IllegalArgumentException ex) {
            return new Structure(Status.INVALID, List.of(), ex.getMessage());
        }
    }

    private static MobEffect lookup(ResourceLocation id) {
        return BuiltInRegistries.MOB_EFFECT.containsKey(id) ? BuiltInRegistries.MOB_EFFECT.get(id) : null;
    }

    public static Parsed resolve(ResourceLocation variantId) {
        return resolve(variantId, TriggeredEffects::lookup);
    }

    static Parsed resolve(ResourceLocation variantId, Function<ResourceLocation, MobEffect> resolver) {
        return bind(ItemVariantDatapackSource.field(variantId, FIELD), variantId, resolver);
    }

    public static Parsed parse(JsonObject raw, ResourceLocation variantId) {
        return parse(raw, variantId, TriggeredEffects::lookup);
    }

    static Parsed parse(JsonObject raw, ResourceLocation variantId, Function<ResourceLocation, MobEffect> resolver) {
        return bind(structure(raw), variantId, resolver);
    }

    private static Parsed bind(Structure data, ResourceLocation variantId, Function<ResourceLocation, MobEffect> resolver) {
        if (data == null || data.status() == Status.ABSENT) return new Parsed(Status.ABSENT, List.of());
        if (data.status() == Status.INVALID) {
            diagnose(variantId, data.error());
            return new Parsed(Status.INVALID, List.of());
        }
        try {
            // Registration is live: an unknown type or effect must not poison this snapshot.
            List<Spec> specs = validateTypes(data.specs());
            List<Definition> definitions = new ArrayList<>(specs.size());
            for (Spec spec : specs) {
                MobEffect effect = resolver.apply(spec.effectId());
                if (effect == null) throw new IllegalArgumentException("unknown effect " + spec.effectId() + " for " + spec.id());
                definitions.add(new Definition(spec.id(), spec.typeId(), spec.effectId(), effect,
                        spec.baseLevel(), spec.levelsPerRank(), spec.durationSeconds()));
            }
            return new Parsed(Status.VALID, definitions);
        } catch (IllegalArgumentException error) {
            diagnose(variantId, error.getMessage());
            return new Parsed(Status.INVALID, List.of());
        }
    }

    record Spec(ResourceLocation id, String typeId, ResourceLocation effectId,
                int baseLevel, int levelsPerRank, int durationSeconds) {}

    /** Decode structure before touching the game registry. */
    static List<Spec> decode(JsonElement value) {
        return validateTypes(decodeStructure(value));
    }

    private static List<Spec> validateTypes(List<Spec> specs) {
        for (Spec spec : specs) {
            if (!TYPES.containsKey(spec.typeId())) throw new IllegalArgumentException("unknown type " + spec.typeId() + " for " + spec.id());
        }
        return specs;
    }

    private static List<Spec> decodeStructure(JsonElement value) {
        if (!value.isJsonArray()) throw new IllegalArgumentException("expected array");
        List<Spec> definitions = new ArrayList<>();
        Set<ResourceLocation> ids = new HashSet<>();
        for (JsonElement element : value.getAsJsonArray()) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("expected object");
            JsonObject entry = element.getAsJsonObject();
            fields(entry, Set.of("id", "type", "effect", "baseLevel", "levelsPerRank", "params"));
            ResourceLocation id = id(entry, "id");
            if (!ids.add(id)) throw new IllegalArgumentException("duplicate id " + id);
            String typeId = string(entry, "type");
            ResourceLocation effectId = id(entry, "effect");
            int base = integer(entry, "baseLevel", 1, 128);
            int increment = integer(entry, "levelsPerRank", 0, 127);
            JsonElement paramsValue = entry.get("params");
            if (paramsValue == null || !paramsValue.isJsonObject()) throw new IllegalArgumentException("invalid params for " + id);
            JsonObject params = paramsValue.getAsJsonObject();
            fields(params, Set.of("durationSeconds"));
            int duration = integer(params, "durationSeconds", 1, Integer.MAX_VALUE / 20);
            definitions.add(new Spec(id, typeId, effectId, base, increment, duration));
        }
        return List.copyOf(definitions);
    }

    /** Applies every definition of the given trigger type from a card stack to the owner (server-side). */
    public static void apply(LivingEntity owner, ItemStack stack, String typeId) {
        if (owner == null || stack == null || stack.isEmpty() || typeId == null || owner.level().isClientSide) return;
        ResourceLocation variantId = com.xlxyvergil.xlvlib.weapon.WeaponModNbt.readVariantId(stack);
        if (variantId == null) return;
        List<Definition> definitions = resolve(variantId).definitions();
        if (definitions.isEmpty()) return;
        int rank = com.xlxyvergil.xlvlib.fusion.FusionData.from(stack).level();
        for (Definition definition : definitions) {
            if (!definition.typeId().equals(typeId)) continue;
            applyEffect(owner, definition.effectId(), displayLevel(definition, rank) - 1, durationTicks(definition));
        }
    }

    /** Applies one effect using the caller’s current level and duration. */
    public static void applyEffect(LivingEntity owner, ResourceLocation effectId, int amplifier, int durationTicks) {
        if (owner == null || owner.level().isClientSide || effectId == null || durationTicks <= 0) return;
        if (!BuiltInRegistries.MOB_EFFECT.containsKey(effectId)) return;
        MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(effectId);
        if (effect == null) return;
        owner.addEffect(new MobEffectInstance(BuiltInRegistries.MOB_EFFECT.wrapAsHolder(effect),
                durationTicks, Math.max(0, amplifier), false, false, true));
    }

    public static int displayLevel(Definition definition, int rank) {
        return EffectLevels.displayLevel(definition.baseLevel(), definition.levelsPerRank(), rank);
    }

    public static int durationTicks(Definition definition) {
        return definition.durationSeconds() * 20;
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
        if (message.length() > 512) message = message.substring(0, 512);
        if (DIAGNOSTICS.size() < MAX_DIAGNOSTICS && DIAGNOSTICS.add(message)) LOGGER.warn("Invalid {} in {}", KEY, message);
    }
}
