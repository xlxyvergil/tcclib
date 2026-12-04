package com.xlxyvergil.tcclib.variant;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 一个「变体」的不可变数据描述，对应数据包文件 {@code data/<ns>/curio_variants/<path>.json}
 * （契约见 SPLIT-PLAN §13.5）。
 *
 * <p><b>变体 id 就是文件路径</b>：{@code data/tcc/curio_variants/zhuhuo_3.json} 的 id 是
 * {@code tcc:zhuhuo_3}。{@code namespace} 不写在 JSON 里，一律由 id 反推
 * （{@link #namespace()}），这样文件搬目录即完成归属，不需要额外判断。</p>
 *
 * <p><b>解析失败语义（与 {@code RivenData.from()} 一致）：</b>
 * {@link #fromJson(ResourceLocation, JsonElement)} <b>永不抛异常</b>，非法数据返回 {@code null}，
 * 由调用方（{@link VariantDatapackSource}）跳过该条并记日志。判定细则：</p>
 * <ul>
 *   <li><b>结构化字段</b>（{@code series} 缺失/为空、{@code attributes} 不是对象）→ 整条 {@code null}。</li>
 *   <li><b>决定行为的数值/枚举字段</b>（{@code tier}、{@code modelPredicateValue}）非法 → 整条 {@code null}；
 *       写错的档位或谓词值会直接导致错误的模型/属性，宁可整条不生效。</li>
 *   <li><b>纯元数据 id</b>（{@code rarity}、{@code icon}、{@code slot}、{@code evolutionTarget}）写坏
 *       → 只丢弃该字段并 warn，变体本身仍生效。</li>
 *   <li>{@code attributes} 里的单条写坏 → 只丢弃该条并 warn（与 {@code RivenPoolManager} 逐条跳过一致）。</li>
 *   <li>未知字段一律忽略，为后续扩展留余地。</li>
 * </ul>
 */
public final class VariantDefinition {

    /** 未写 {@code translationKey} 时的默认语言键前缀，拼成 {@code item.<namespace>.<path>}。 */
    public static final String DEFAULT_TRANSLATION_KEY_PREFIX = "item.";

    private final ResourceLocation id;
    private final String series;
    private final Tier tier;
    private final String translationKey;
    @Nullable
    private final ResourceLocation rarityId;
    @Nullable
    private final ResourceLocation icon;
    @Nullable
    private final String slot;
    @Nullable
    private final String evolutionTarget;
    private final float modelPredicateValue;
    private final Map<ResourceLocation, Double> attributes;

    private VariantDefinition(ResourceLocation id, String series, Tier tier, String translationKey,
                              @Nullable ResourceLocation rarityId, @Nullable ResourceLocation icon,
                              @Nullable String slot, @Nullable String evolutionTarget,
                              float modelPredicateValue, Map<ResourceLocation, Double> attributes) {
        this.id = id;
        this.series = series;
        this.tier = tier;
        this.translationKey = translationKey;
        this.rarityId = rarityId;
        this.icon = icon;
        this.slot = slot;
        this.evolutionTarget = evolutionTarget;
        this.modelPredicateValue = modelPredicateValue;
        this.attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    // ------------------------------------------------------------------ 解析

    /**
     * 从一件变体定义文件解析。
     *
     * @param id      变体 id（= 数据包文件路径，不带 {@code .json}）
     * @param element 文件内容；{@code null} 或不是 JSON 对象时返回 {@code null}
     * @return 解析结果；任何非法数据都返回 {@code null}，不抛异常
     */
    @Nullable
    public static VariantDefinition fromJson(ResourceLocation id, @Nullable JsonElement element) {
        Objects.requireNonNull(id, "id");
        if (element == null || !element.isJsonObject()) {
            Tcclib.LOGGER.warn("变体定义 {} 不是 JSON 对象，已跳过", id);
            return null;
        }
        JsonObject json = element.getAsJsonObject();

        // series：系列归属，唯一的结构化必填字段
        JsonElement seriesElement = json.get("series");
        if (seriesElement == null || seriesElement.isJsonNull() || !isString(seriesElement)) {
            Tcclib.LOGGER.warn("变体定义 {} 缺少合法的 series 字段，已跳过", id);
            return null;
        }
        String series = seriesElement.getAsString().trim();
        if (series.isEmpty()) {
            Tcclib.LOGGER.warn("变体定义 {} 的 series 为空，已跳过", id);
            return null;
        }

        // tier：缺省/0 = NONE（终章两件本来就只有一档）；越界或非数字 = 非法
        Tier tier = Tier.NONE;
        JsonElement tierElement = json.get("tier");
        if (tierElement != null && !tierElement.isJsonNull()) {
            if (!isNumber(tierElement)) {
                Tcclib.LOGGER.warn("变体定义 {} 的 tier 不是数字（{}），已跳过", id, tierElement);
                return null;
            }
            Tier parsedTier = Tier.byNbtValue(tierElement.getAsInt());
            if (parsedTier == null) {
                Tcclib.LOGGER.warn("变体定义 {} 的 tier 超出 0~3（{}），已跳过", id, tierElement);
                return null;
            }
            tier = parsedTier;
        }

        // modelPredicateValue：缺省 0；非数字或 NaN/Infinity = 非法
        float modelPredicateValue = 0.0F;
        JsonElement predicateElement = json.get("modelPredicateValue");
        if (predicateElement != null && !predicateElement.isJsonNull()) {
            if (!isNumber(predicateElement)) {
                Tcclib.LOGGER.warn("变体定义 {} 的 modelPredicateValue 不是数字，已跳过", id);
                return null;
            }
            double rawValue = predicateElement.getAsDouble();
            if (!Double.isFinite(rawValue)) {
                Tcclib.LOGGER.warn("变体定义 {} 的 modelPredicateValue 不是有限数，已跳过", id);
                return null;
            }
            modelPredicateValue = (float) rawValue;
        }

        // translationKey：缺省按 item.<namespace>.<path> 兜底（只兜底，不覆写内容模组给的键）
        String translationKey = optString(json, "translationKey", id, "translationKey");
        if (translationKey == null) {
            translationKey = DEFAULT_TRANSLATION_KEY_PREFIX + id.getNamespace() + "." + id.getPath();
        }

        // 纯元数据 id：写坏只丢字段
        ResourceLocation rarityId = optId(json, "rarity", id, "rarity");
        ResourceLocation icon = optId(json, "icon", id, "icon");
        String slot = optString(json, "slot", id, "slot");
        String evolutionTarget = optString(json, "evolutionTarget", id, "evolutionTarget");

        // attributes：结构性对象；单条非法逐条跳过
        Map<ResourceLocation, Double> attributes = new LinkedHashMap<>();
        JsonElement attributesElement = json.get("attributes");
        if (attributesElement != null && !attributesElement.isJsonNull()) {
            if (!attributesElement.isJsonObject()) {
                Tcclib.LOGGER.warn("变体定义 {} 的 attributes 不是对象，已跳过", id);
                return null;
            }
            for (Map.Entry<String, JsonElement> entry : attributesElement.getAsJsonObject().entrySet()) {
                ResourceLocation attributeId = ResourceLocation.tryParse(entry.getKey());
                if (attributeId == null) {
                    Tcclib.LOGGER.warn("变体定义 {} 的属性 id '{}' 非法，已忽略该条", id, entry.getKey());
                    continue;
                }
                JsonElement valueElement = entry.getValue();
                if (valueElement == null || !isNumber(valueElement)) {
                    Tcclib.LOGGER.warn("变体定义 {} 的属性 {} 数值非法，已忽略该条", id, attributeId);
                    continue;
                }
                double amount = valueElement.getAsDouble();
                if (!Double.isFinite(amount)) {
                    Tcclib.LOGGER.warn("变体定义 {} 的属性 {} 不是有限数，已忽略该条", id, attributeId);
                    continue;
                }
                attributes.put(attributeId, amount);
            }
        }

        return new VariantDefinition(id, series, tier, translationKey, rarityId, icon, slot,
                evolutionTarget, modelPredicateValue, attributes);
    }

    // ------------------------------------------------------------------ 访问

    /** 变体 id（= 数据包文件路径）。 */
    public ResourceLocation id() {
        return this.id;
    }

    /** 来源 namespace，由 {@link #id()} 反推，不写在 JSON 里。 */
    public String namespace() {
        return this.id.getNamespace();
    }

    /** 系列 key（原始字符串，未命名空间化）。 */
    public String series() {
        return this.series;
    }

    /** 档位；JSON 未写 tier 时为 {@link Tier#NONE}。 */
    public Tier tier() {
        return this.tier;
    }

    /** 显示名语言键，JSON 未写时兜底为 {@code item.<namespace>.<path>}。 */
    public String translationKey() {
        return this.translationKey;
    }

    /** 可选稀有度 id；未声明返回 {@code null}（解引用交给 {@code LibRarities#get}）。 */
    @Nullable
    public ResourceLocation rarityId() {
        return this.rarityId;
    }

    /** 可选图标覆盖（贴图 id）；未声明返回 {@code null}。 */
    @Nullable
    public ResourceLocation icon() {
        return this.icon;
    }

    /** 可选槽位标签；未声明返回 {@code null}。 */
    @Nullable
    public String slot() {
        return this.slot;
    }

    /** 进化目标原始字符串（可能不带命名空间）；未声明返回 {@code null}。 */
    @Nullable
    public String evolutionTarget() {
        return this.evolutionTarget;
    }

    /**
     * 进化目标解析成 id：带命名空间的原样解析，裸路径按<b>本定义的 namespace</b> 补齐。
     *
     * @return 未声明或解析失败时返回 {@code null}
     */
    @Nullable
    public ResourceLocation evolutionTargetId() {
        return parseId(this.evolutionTarget, this.id.getNamespace());
    }

    /** 模型谓词取值（模型 {@code overrides} 里比对的那个数）；默认 0。 */
    public float modelPredicateValue() {
        return this.modelPredicateValue;
    }

    /** 属性 id → 数值（不可变、按文件顺序）。 */
    public Map<ResourceLocation, Double> attributes() {
        return this.attributes;
    }

    /** 单条属性数值；未声明返回 {@code null}。 */
    @Nullable
    public Double attribute(ResourceLocation attributeId) {
        return this.attributes.get(attributeId);
    }

    /** 该变体是否声明了档位（非 {@link Tier#NONE}）。 */
    public boolean isTiered() {
        return this.tier != Tier.NONE;
    }

    @Override
    public String toString() {
        return "VariantDefinition[" + this.id + ", series=" + this.series + ", tier=" + this.tier.id() + "]";
    }

    // ------------------------------------------------------------------ 小工具

    private static boolean isString(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    private static boolean isNumber(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber();
    }

    /** 读可选字符串：缺失/空串返回 null；不是字符串时 warn 并返回 null。 */
    @Nullable
    private static String optString(JsonObject json, String key, ResourceLocation id, String what) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (!isString(element)) {
            Tcclib.LOGGER.warn("变体定义 {} 的 {} 不是字符串，已忽略该字段", id, what);
            return null;
        }
        String value = element.getAsString().trim();
        return value.isEmpty() ? null : value;
    }

    /** 读可选 id：缺失/空串返回 null；解析失败时 warn 并返回 null。 */
    @Nullable
    private static ResourceLocation optId(JsonObject json, String key, ResourceLocation id, String what) {
        String raw = optString(json, key, id, what);
        if (raw == null) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(raw);
        if (parsed == null) {
            Tcclib.LOGGER.warn("变体定义 {} 的 {} 不是合法 id（'{}'），已忽略该字段", id, what, raw);
        }
        return parsed;
    }

    /** 带默认命名空间的 id 解析（不使用 {@code tryBuild}，避免参数顺序歧义）。 */
    @Nullable
    private static ResourceLocation parseId(@Nullable String raw, String defaultNamespace) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        return ResourceLocation.tryParse(raw.indexOf(':') >= 0 ? raw : defaultNamespace + ":" + raw);
    }

    /**
     * 档位：{@code T1}/{@code T2}/{@code T3} 对应 NBT 的 1/2/3，{@link #NONE} 对应「没有档位」
     * （终章两件、以及 riven 这类不走档位的变体）。
     */
    public enum Tier {

        NONE(0, "none"),
        T1(1, "t1"),
        T2(2, "t2"),
        T3(3, "t3");

        private final int nbtValue;
        private final String id;

        Tier(int nbtValue, String id) {
            this.nbtValue = nbtValue;
            this.id = id;
        }

        /** NBT/JSON 里的整数值：1~3，{@link #NONE} 为 0。 */
        public int nbtValue() {
            return this.nbtValue;
        }

        /** 小写短名（{@code t1} / {@code none}），用于语言键与日志。 */
        public String id() {
            return this.id;
        }

        /** 整数值转档位；0 是 {@link #NONE}，超出 0~3 返回 {@code null}（由调用方判非法）。 */
        @Nullable
        public static Tier byNbtValue(int value) {
            for (Tier tier : values()) {
                if (tier.nbtValue == value) {
                    return tier;
                }
            }
            return null;
        }

        /** 短名转档位；未知返回 {@code null}。 */
        @Nullable
        public static Tier byId(@Nullable String id) {
            if (id == null) {
                return null;
            }
            for (Tier tier : values()) {
                if (tier.id.equalsIgnoreCase(id)) {
                    return tier;
                }
            }
            return null;
        }
    }
}
