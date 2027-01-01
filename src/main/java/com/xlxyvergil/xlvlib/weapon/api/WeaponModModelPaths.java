package com.xlxyvergil.xlvlib.weapon.api;

import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** Full-ID mapping for model discovery; these are model IDs, not resource filenames. */
public final class WeaponModModelPaths {
    public static final String ORDINARY_PREFIX = "item/weapon_mods/";
    public static final String RIVEN_PREFIX = "item/riven_types/";

    private WeaponModModelPaths() { }

    public static ResourceLocation ordinary(ResourceLocation definitionId) {
        Objects.requireNonNull(definitionId, "definitionId");
        return Objects.requireNonNull(ResourceLocation.tryParse(definitionId.getNamespace() + ":"
                + ORDINARY_PREFIX + definitionId.getPath()));
    }

    public static ResourceLocation riven(ResourceLocation typeId) {
        Objects.requireNonNull(typeId, "typeId");
        if (!typeId.getNamespace().equals("xlvlib")) throw new IllegalArgumentException("Riven type must be in xlvlib");
        return Objects.requireNonNull(ResourceLocation.tryParse("xlvlib:" + RIVEN_PREFIX + typeId.getPath()));
    }

    /** Inverse for scanned model IDs; unrelated models return null. */
    @Nullable
    public static ResourceLocation ordinaryDefinition(ResourceLocation modelId) {
        return strip(modelId, ORDINARY_PREFIX, false);
    }

    @Nullable
    public static ResourceLocation rivenType(ResourceLocation modelId) {
        return strip(modelId, RIVEN_PREFIX, true);
    }

    @Nullable
    private static ResourceLocation strip(ResourceLocation modelId, String prefix, boolean libOnly) {
        if (modelId == null || (libOnly && !modelId.getNamespace().equals("xlvlib"))
                || !modelId.getPath().startsWith(prefix)) return null;
        String suffix = modelId.getPath().substring(prefix.length());
        if (suffix.isEmpty()) return null;
        return ResourceLocation.tryParse(modelId.getNamespace() + ":" + suffix);
    }
}
