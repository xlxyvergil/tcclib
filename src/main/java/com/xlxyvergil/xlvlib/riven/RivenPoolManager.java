package com.xlxyvergil.xlvlib.riven;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 词条池数据包加载器：data/&lt;namespace&gt;/riven_pools/*.json。 */
public final class RivenPoolManager extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger("xlvlib-riven-pools");
    private static final Gson GSON = new Gson();
    private static final String DIRECTORY = "riven_pools";

    public static final RivenPoolManager INSTANCE = new RivenPoolManager();

    private static volatile Map<ResourceLocation, RivenPool> pools = Map.of();

    private RivenPoolManager() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<ResourceLocation, RivenPool> loaded = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
            try {
                RivenPool pool = parse(entry.getKey(), entry.getValue().getAsJsonObject());
                loaded.put(entry.getKey(), pool);
            } catch (Exception exception) {
                LOGGER.warn("Skipping invalid riven pool {}", entry.getKey(), exception);
            }
        }
        pools = Map.copyOf(loaded);
    }

    static RivenPool parse(ResourceLocation fileId, JsonObject json) {
        return parse(fileId, json, attr -> RivenAttributes.resolve(attr) != null);
    }

    static RivenPool parse(ResourceLocation fileId, JsonObject json, java.util.function.Predicate<String> knownAttribute) {
        ResourceLocation id = fileId;
        if (!id.getNamespace().equals("xlvlib") || json.has("result")) throw new IllegalArgumentException("invalid pool namespace or legacy result");
        JsonObject weightJson = GsonHelper.getAsJsonObject(json, "type_weights");
        Map<ResourceLocation, Double> weights = new LinkedHashMap<>();
        for (var entry : weightJson.entrySet()) {
            String text = entry.getKey();
            ResourceLocation type = text.indexOf(':') > 0 ? ResourceLocation.tryParse(text) : null;
            JsonElement value = entry.getValue();
            if (type == null || !type.getNamespace().equals("xlvlib") || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new IllegalArgumentException("invalid type weight " + text);
            double weight = value.getAsDouble();
            if (!Double.isFinite(weight) || weight <= 0) throw new IllegalArgumentException("invalid type weight " + text);
            weights.put(type, weight);
        }
        if (weights.isEmpty()) throw new IllegalArgumentException("empty type_weights");
        java.util.Set<String> seenIds = new java.util.HashSet<>();
        List<RivenAffixDef> affixes = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "affixes")) {
            JsonObject affix = element.getAsJsonObject();
            String affixId = GsonHelper.getAsString(affix, "id");
            if (affixId.isBlank() || !seenIds.add(affixId)) throw new IllegalArgumentException("empty or duplicate affix ID " + affixId);
            String attr = affix.has("attr") ? GsonHelper.getAsString(affix, "attr").trim() : "";
            if (attr.isEmpty() || !knownAttribute.test(attr)) {
                LOGGER.warn("Affix '{}' in pool {} has no attr, skipping", affixId, id);
                continue;
            }
            String compute = GsonHelper.getAsString(affix, "compute", RivenAffixDef.DEFAULT_COMPUTE)
                    .trim().toLowerCase(java.util.Locale.ROOT);
            if (!RivenAffixDef.isValidCompute(compute)) {
                LOGGER.warn("Affix '{}' in pool {} has an unknown compute, skipping", affixId, id);
                continue;
            }
            // sign 只决定数值方向
            String sign = GsonHelper.getAsString(affix, "sign", RivenAffixDef.DEFAULT_SIGN)
                    .trim().toLowerCase(java.util.Locale.ROOT);
            if (!RivenAffixDef.isValidSign(sign)) {
                LOGGER.warn("Affix '{}' in pool {} has an unknown sign, skipping", affixId, id);
                continue;
            }
            // buff 必填，写绿条最终的数值区间
            double[] buff = readBand(affix, "buff");
            if (buff == null) {
                LOGGER.warn("Affix '{}' in pool {} has no valid buff band, skipping", affixId, id);
                continue;
            }
            buff = RivenAffixDef.orderBuff(buff[0], buff[1], sign);
            if (buff == null) {
                LOGGER.warn("Affix '{}' in pool {} has a zero end or the wrong side for its sign in buff, skipping",
                        affixId, id);
                continue;
            }
            // debuff 必填，写红条最终的数值区间
            double[] debuff = readBand(affix, "debuff");
            if (debuff == null) {
                LOGGER.warn("Affix '{}' in pool {} has no valid debuff band, skipping", affixId, id);
                continue;
            }
            debuff = RivenAffixDef.orderDebuff(debuff[0], debuff[1], sign);
            if (debuff == null) {
                LOGGER.warn("Affix '{}' in pool {} has a zero end or the wrong side for its sign in debuff, skipping",
                        affixId, id);
                continue;
            }
            // chance 必填且为正，缺失或非正数都视为无效数据
            double chance = GsonHelper.getAsDouble(affix, "chance", 0.0D);
            if (!Double.isFinite(chance) || !(chance > 0.0D)) {
                LOGGER.warn("Affix '{}' in pool {} has a missing or non-positive chance, skipping", affixId, id);
                continue;
            }
            RivenAffixDef def = new RivenAffixDef(affixId, attr,
                    buff[0], buff[1], debuff[0], debuff[1], chance, compute, sign);
            affixes.add(def);
        }
        if (affixes.isEmpty()) {
            throw new IllegalArgumentException("pool " + id + " has no affixes");
        }
        return new RivenPool(fileId, weights, affixes);
    }

    /** 读取 [min, max] 数组，非法返回 null。 */
    @Nullable
    private static double[] readBand(JsonObject json, String key) {
        if (!json.has(key)) {
            return null;
        }
        JsonElement element = json.get(key);
        if (!element.isJsonArray()) {
            return null;
        }
        JsonArray array = element.getAsJsonArray();
        if (array.size() < 2) {
            return null;
        }
        try {
            double min = array.get(0).getAsDouble();
            double max = array.get(1).getAsDouble();
            if (!Double.isFinite(min) || !Double.isFinite(max)) {
                return null;
            }
            return new double[]{min, max};
        } catch (RuntimeException exception) {
            return null;
        }
    }

    public static List<RivenPool> all() {
        return new ArrayList<>(pools.values());
    }

    @Nullable
    public static RivenPool byId(ResourceLocation id) {
        return pools.get(id);
    }

    public record Candidate(RivenPool pool, ResourceLocation type, double weight) { }

    /** Stable globally weighted pool/type pairs. Missing types disable only their own pair. */
    public static List<Candidate> candidates() {
        List<Candidate> result = new ArrayList<>();
        List<RivenPool> ordered = new ArrayList<>(pools.values());
        ordered.sort(java.util.Comparator.comparing(pool -> pool.id().toString()));
        for (RivenPool pool : ordered) {
            for (ResourceLocation type : pool.supportedTypes()) {
                if (pool.supports(type)) result.add(new Candidate(pool, type, pool.weightFor(type)));
            }
        }
        return List.copyOf(result);
    }

    /** Server-side reveal summary for synchronization; never includes affix pools. */
    public static Map<ResourceLocation, Double> revealWeights() {
        Map<ResourceLocation, Double> weights = new java.util.TreeMap<>();
        double total = 0;
        for (Candidate candidate : candidates()) {
            total += candidate.weight();
            if (!Double.isFinite(total)) return Map.of();
            weights.merge(candidate.type(), candidate.weight(), Double::sum);
        }
        return java.util.Collections.unmodifiableMap(weights);
    }

    @Nullable
    public static Candidate rollCandidate(RandomSource random) {
        List<Candidate> candidates = candidates();
        double total = 0.0D;
        for (Candidate candidate : candidates) {
            total += candidate.weight();
            if (!Double.isFinite(total)) return null;
        }
        if (candidates.isEmpty() || total <= 0) return null;
        double roll = random.nextDouble() * total;
        for (Candidate candidate : candidates) {
            if (roll < candidate.weight()) return candidate;
            roll -= candidate.weight();
        }
        return candidates.get(candidates.size() - 1);
    }

    /** 仅供数据包/测试注入。 */
    public static void setPools(Map<ResourceLocation, RivenPool> newPools) {
        pools = Map.copyOf(newPools);
    }
}
