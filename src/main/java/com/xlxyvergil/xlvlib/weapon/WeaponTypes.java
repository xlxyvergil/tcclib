package com.xlxyvergil.xlvlib.weapon;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvlib.Xlvlib;
import com.xlxyvergil.xlvlib.weapon.api.WeaponKind;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/** Weapon classification predicates and data-driven union graph. */
public final class WeaponTypes extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "weapon_types";
    public static final WeaponTypes INSTANCE = new WeaponTypes();
    private static final Set<String> BUILTINS = Set.of("any", "gun", "pistol", "rifle", "shotgun", "sniper", "smg", "mg", "rpg", "melee", "bow");
    private static final Map<ResourceLocation, Predicate<ItemStack>> PREDICATES = new LinkedHashMap<>();
    private static boolean frozen;
    private record Rule(List<ResourceLocation> anyOf, List<ResourceLocation> items, List<ResourceLocation> tags) { }
    private record Snapshot(Map<ResourceLocation, Rule> rules, Map<ResourceLocation, String> raw) { }
    private static volatile Snapshot snapshot = new Snapshot(Map.of(), Map.of());

    private WeaponTypes() { super(new Gson(), DIRECTORY); }

    public static synchronized void register(ResourceLocation id, Predicate<ItemStack> predicate) {
        if (frozen) throw new IllegalStateException("Weapon type registry is frozen");
        if (id == null || predicate == null || builtin(id) || PREDICATES.putIfAbsent(id, predicate) != null)
            throw new IllegalArgumentException("Duplicate or invalid weapon type: " + id);
    }
    public static synchronized void freeze() { frozen = true; }
    private static boolean builtin(ResourceLocation id) {
        return id != null && id.getNamespace().equals("xlvlib") && BUILTINS.contains(id.getPath());
    }
    private static boolean codeType(ResourceLocation id) { return builtin(id) || PREDICATES.containsKey(id); }
    public static boolean knownCodeType(ResourceLocation id) { return codeType(id); }
    public static boolean known(ResourceLocation id) { return codeType(id) || snapshot.rules().containsKey(id); }
    public static Map<ResourceLocation, String> rawSnapshot() { return snapshot.raw(); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, String> raw = new TreeMap<>();
        objects.forEach((id, value) -> raw.put(id, value.toString()));
        applySnapshot(raw);
    }

    /** Replaces the whole table, including when the incoming table is empty. */
    public static void applySnapshot(Map<ResourceLocation, String> incoming) {
        snapshot = prepare(incoming);
    }
    public static boolean validateSnapshot(Map<ResourceLocation, String> incoming) {
        return incoming != null && prepare(incoming).raw().size() == incoming.size();
    }
    public static boolean knownInSnapshot(ResourceLocation id, Map<ResourceLocation, String> incoming) {
        return codeType(id) || prepare(incoming).rules().containsKey(id);
    }
    private static Snapshot prepare(Map<ResourceLocation, String> incoming) {
        Map<ResourceLocation, Rule> candidates = new TreeMap<>();
        Map<ResourceLocation, String> raw = new TreeMap<>();
        for (var entry : incoming.entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                if (id == null || codeType(id)) throw new IllegalArgumentException("code type cannot be overridden");
                JsonElement element = JsonParser.parseString(entry.getValue());
                if (!element.isJsonObject()) throw new IllegalArgumentException("expected object");
                JsonObject object = element.getAsJsonObject();
                Rule rule = new Rule(ids(object, "any_of"), ids(object, "items"), ids(object, "tags"));
                if (rule.anyOf().isEmpty() && rule.items().isEmpty() && rule.tags().isEmpty())
                    throw new IllegalArgumentException("empty rule");
                candidates.put(id, rule);
                raw.put(id, entry.getValue());
            } catch (RuntimeException ex) {
                Xlvlib.LOGGER.warn("Invalid weapon type {}: {}", id, ex.toString());
            }
        }
        Map<ResourceLocation, Rule> valid = new TreeMap<>();
        for (ResourceLocation id : candidates.keySet()) {
            if (valid(id, candidates, new LinkedHashSet<>())) valid.put(id, candidates.get(id));
        }
        raw.keySet().retainAll(valid.keySet());
        return new Snapshot(Map.copyOf(valid), Map.copyOf(raw));
    }
    private static List<ResourceLocation> ids(JsonObject object, String field) {
        if (!object.has(field)) return List.of();
        JsonElement element = object.get(field);
        if (!element.isJsonArray()) throw new IllegalArgumentException(field + " must be an array");
        List<ResourceLocation> ids = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) throw new IllegalArgumentException(field + " must contain IDs");
            String text = item.getAsString();
            ResourceLocation id = text.contains(":") && !text.startsWith("#") ? ResourceLocation.tryParse(text) : null;
            if (id == null) throw new IllegalArgumentException("invalid ID: " + text);
            ids.add(id);
        }
        return List.copyOf(ids);
    }
    private static boolean valid(ResourceLocation id, Map<ResourceLocation, Rule> rules, LinkedHashSet<ResourceLocation> chain) {
        if (codeType(id)) return true;
        Rule rule = rules.get(id);
        if (rule == null || !chain.add(id)) {
            Xlvlib.LOGGER.warn("Invalid weapon type reference/cycle: {} -> {}", chain, id);
            return false;
        }
        for (ResourceLocation ref : rule.anyOf()) {
            if (!valid(ref, rules, chain)) { chain.remove(id); return false; }
        }
        chain.remove(id);
        return true;
    }
    /** Caller must supply a classified, qualified weapon, never an arbitrary item. */
    public static boolean matches(ResourceLocation id, ItemStack stack, WeaponKind kind) {
        if (stack == null || stack.isEmpty() || kind == null || id == null) return false;
        Snapshot current = snapshot;
        return matches(id, stack, kind, current.rules());
    }
    private static boolean matches(ResourceLocation id, ItemStack stack, WeaponKind kind, Map<ResourceLocation, Rule> rules) {
        if (builtin(id)) {
            String path = id.getPath();
            return path.equals("any") || path.equals("gun") && kind.isGun()
                    || path.equals("melee") && kind.isMelee() || path.equals("bow") && kind.isBow()
                    || kind.isGun() && path.equals(kind.gunType());
        }
        Predicate<ItemStack> predicate = PREDICATES.get(id);
        if (predicate != null) {
            try { return predicate.test(stack); } catch (RuntimeException ex) { return false; }
        }
        Rule rule = rules.get(id);
        if (rule == null) return false;
        ResourceLocation item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (rule.items().contains(item)) return true;
        for (ResourceLocation tag : rule.tags()) if (stack.is(TagKey.create(Registries.ITEM, tag))) return true;
        for (ResourceLocation ref : rule.anyOf()) if (matches(ref, stack, kind, rules)) return true;
        return false;
    }
}
