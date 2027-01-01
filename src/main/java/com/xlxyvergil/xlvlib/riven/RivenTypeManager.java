package com.xlxyvergil.xlvlib.riven;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.xlxyvergil.xlvlib.weapon.WeaponTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.TreeMap;

/** Reloadable definitions; references are resolved against the current weapon graph at lookup. */
public final class RivenTypeManager extends SimpleJsonResourceReloadListener {
    public static final RivenTypeManager INSTANCE = new RivenTypeManager();
    private static final Logger LOGGER = LoggerFactory.getLogger("xlvlib-riven-types");
    private static volatile Map<ResourceLocation, RivenTypeDefinition> definitions = Map.of();

    private RivenTypeManager() { super(new Gson(), RivenTypeDefinition.DIRECTORY); }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, String> raw = new TreeMap<>();
        objects.forEach((id, json) -> raw.put(id, json.toString()));
        applySnapshot(raw);
    }

    /** Replace the entire table, including on an empty reload. Invalid files are isolated. */
    public static void applySnapshot(Map<ResourceLocation, String> raw) {
        Map<ResourceLocation, RivenTypeDefinition> loaded = new TreeMap<>();
        raw.forEach((id, text) -> {
            try {
                JsonElement json = JsonParser.parseString(text);
                if (!json.isJsonObject()) throw new IllegalArgumentException("expected object");
                loaded.put(id, RivenTypeDefinition.parse(id, json.getAsJsonObject()));
            } catch (RuntimeException ex) {
                LOGGER.warn("Invalid riven type {}: {}", id, ex.toString());
            }
        });
        definitions = Map.copyOf(loaded);
    }

    /** Unknown or invalid weapon type references fail closed and can recover after reload. */
    @Nullable
    public static RivenTypeDefinition byId(@Nullable ResourceLocation id) {
        if (id == null) return null;
        RivenTypeDefinition definition = definitions.get(id);
        if (definition == null) return null;
        for (ResourceLocation kind : definition.weaponKinds()) {
            if (!WeaponTypes.known(kind)) return null;
        }
        return definition;
    }

    public static Map<ResourceLocation, RivenTypeDefinition> snapshot() {
        Map<ResourceLocation, RivenTypeDefinition> valid = new TreeMap<>();
        definitions.forEach((id, definition) -> {
            if (byId(id) != null) valid.put(id, definition);
        });
        return Map.copyOf(valid);
    }
}
