package com.xlxyvergil.xlvlib.weapon.api;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/** Registration is by complete definition ID; behavior objects must not hold stack or player state. */
public final class VariantBehaviors {
    private static final Map<ResourceLocation, VariantBehavior> BEHAVIORS = new LinkedHashMap<>();
    private static final Map<String, VariantBehavior> PREFIX_DEFAULTS = new LinkedHashMap<>();
    private VariantBehaviors() { }

    public static synchronized void register(ResourceLocation definitionId, VariantBehavior behavior) {
        Objects.requireNonNull(definitionId, "definitionId");
        Objects.requireNonNull(behavior, "behavior");
        if (BEHAVIORS.putIfAbsent(definitionId, behavior) != null) {
            throw new IllegalArgumentException("Duplicate variant behavior: " + definitionId);
        }
    }

    /** Path-prefix fallback for data-driven providers (e.g. {@code mycards/}); exact IDs take priority. */
    public static synchronized void registerDefaultPrefix(String pathPrefix, VariantBehavior behavior) {
        Objects.requireNonNull(pathPrefix, "pathPrefix");
        Objects.requireNonNull(behavior, "behavior");
        if (pathPrefix.isEmpty() || pathPrefix.startsWith("/")) {
            throw new IllegalArgumentException("Invalid behavior path prefix: " + pathPrefix);
        }
        if (PREFIX_DEFAULTS.putIfAbsent(pathPrefix, behavior) != null) {
            throw new IllegalArgumentException("Duplicate default variant behavior prefix: " + pathPrefix);
        }
    }

    @Nullable
    public static synchronized VariantBehavior get(ResourceLocation definitionId) {
        if (definitionId == null) return null;
        VariantBehavior exact = BEHAVIORS.get(definitionId);
        if (exact != null) return exact;
        String path = definitionId.getPath();
        String best = null;
        for (String prefix : PREFIX_DEFAULTS.keySet()) {
            if (path.startsWith(prefix) && (best == null || prefix.length() > best.length())) best = prefix;
        }
        return best == null ? null : PREFIX_DEFAULTS.get(best);
    }
}
