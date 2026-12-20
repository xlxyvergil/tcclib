package com.xlxyvergil.tcclib.riven;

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
import java.util.Locale;
import java.util.Map;

/** 词条池数据包加载器：data/tcc/riven_pools/*.json。 */
public final class RivenPoolManager extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger("tcclib-riven-pools");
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
        pools = loaded;
    }

    private static RivenPool parse(ResourceLocation fileId, JsonObject json) {
        ResourceLocation id = fileId;
        // 文件名即类型
        RivenType fileType = typeFromFileName(fileId.getPath());
        if (fileType == null) {
            throw new IllegalArgumentException("pool " + fileId + " file name does not match any riven type");
        }
        // 类型权重，越大越常见
        Map<RivenType, Double> weights = new EnumMap<>(RivenType.class);
        weights.put(fileType, GsonHelper.getAsDouble(json, "type_weights", 1.0D));
        List<RivenAffixDef> affixes = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "affixes")) {
            JsonObject affix = element.getAsJsonObject();
            String affixId = GsonHelper.getAsString(affix, "id");
            String attr = affix.has("attr") ? GsonHelper.getAsString(affix, "attr").trim() : "";
            if (attr.isEmpty()) {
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
            if (!(chance > 0.0D)) {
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

    /** 文件名转裂罅类型。 */
    @Nullable
    private static RivenType typeFromFileName(String fileName) {
        return RivenType.byId(fileName.toLowerCase(Locale.ROOT));
    }

    @Nullable
    public static RivenPool poolFor(RivenType type) {
        for (RivenPool pool : pools.values()) {
            if (pool.supports(type)) {
                return pool;
            }
        }
        return null;
    }

    public static List<RivenPool> all() {
        return new ArrayList<>(pools.values());
    }

    @Nullable
    public static RivenPool byId(ResourceLocation id) {
        return pools.get(id);
    }

    /** 按池权重抽一个类型。 */
    @Nullable
    public static RivenType rollType(RandomSource random) {
        List<RivenType> types = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double total = 0.0D;
        for (RivenType type : RivenType.values()) {
            RivenPool pool = poolFor(type);
            if (pool == null) {
                continue;
            }
            double weight = pool.weightFor(type);
            if (weight <= 0.0D) {
                continue;
            }
            types.add(type);
            weights.add(weight);
            total += weight;
        }
        if (types.isEmpty()) {
            return null;
        }
        double roll = random.nextDouble() * total;
        for (int i = 0; i < types.size(); i++) {
            roll -= weights.get(i);
            if (roll <= 0.0D) {
                return types.get(i);
            }
        }
        return types.get(types.size() - 1);
    }

    /** 仅供数据包/测试注入。 */
    public static void setPools(Map<ResourceLocation, RivenPool> newPools) {
        pools = Map.copyOf(newPools);
    }
}
