package com.xlxyvergil.xlvlib.riven;

import net.minecraft.resources.ResourceLocation;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** A pool contains affixes and independently weighted full riven type IDs. */
public final class RivenPool {
    private final ResourceLocation id;
    private final Map<ResourceLocation, Double> typeWeights;
    private final List<RivenAffixDef> affixes;

    public RivenPool(ResourceLocation id, Map<ResourceLocation, Double> typeWeights, List<RivenAffixDef> affixes) {
        this.id = Objects.requireNonNull(id);
        this.typeWeights = Map.copyOf(typeWeights);
        this.affixes = List.copyOf(affixes);
    }
    public ResourceLocation id() { return id; }
    public List<RivenAffixDef> affixes() { return affixes; }
    public Map<ResourceLocation, Double> typeWeights() { return typeWeights; }
    public double weightFor(ResourceLocation type) { return typeWeights.getOrDefault(type, 0.0D); }
    public List<ResourceLocation> supportedTypes() { return typeWeights.keySet().stream().sorted().toList(); }
    public List<RivenAffixDef> affixesFor(ResourceLocation type) { return affixes; }
    public boolean supports(ResourceLocation type) {
        return RivenTypeManager.byId(type) != null && weightFor(type) > 0.0D && affixes.size() >= 3;
    }
}
