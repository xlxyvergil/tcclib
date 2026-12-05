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
import java.util.Set;

/**
 * 一个「变体」的不可变数据描述，对应数据包文件 {@code data/<ns>/curio_variants/<path>.json}
 * （契约见 SPLIT-PLAN §13.5）。
 *
 * <p><b>变体 id 就是文件路径</b>：{@code data/tcc/curio_variants/zhuhuo_3.json} 的 id 是
 * {@code tcc:zhuhuo_3}。{@code namespace} 不写在 JSON 里，一律由 id 反推
 * （{@link #namespace()}），这样文件搬目录即完成归属，不需要额外判断。</p>
 *
 * <p><b>解析语义：必填字段缺失即整条拒绝。</b>
 * {@link #fromJson(ResourceLocation, JsonElement)} <b>永不抛异常</b>，非法数据返回 {@code null}，
 * 由调用方（{@link VariantDatapackSource}）跳过该条并记日志。判定细则：</p>
 * <ul>
 *   <li><b>必填</b>：{@code series}、{@code slot}、{@code translationKey}、{@code rarity}、
 *       {@code icon}、{@code modelPredicateValue} —— 缺任何一个或类型不对都<b>整条 {@code null}</b>。
 *       数据包是我们自己维护的，出错要立刻暴露，不做"缺省兜底"。</li>
 *   <li><b>按档位必填</b>：{@code evolutionTarget} 由内容模组自行校验（库不认识档位，见 {@link #extras()}）。</li>
 *   <li>{@code attributes} 可选；里层单条写坏 → 只丢弃该条并 warn（与 {@code RivenPoolManager} 逐条跳过一致）。</li>
 *   <li><b>本类不认识的字段一律忽略。</b>内容模组若需要私有字段（例如 xlvb 的「档位」），
 *       用自己的类从 {@link VariantDatapackSource#rawJson(ResourceLocation)} 取原文自行解读与校验 ——
 *       私有语义不写进共用库，库也不为任何模组保留解析钩子。</li>
 * </ul>
 */
public class VariantDefinition {


    /** 未写 {@code translationKey} 时的默认语言键前缀，拼成 {@code item.<namespace>.<path>}。 */
    public static final String DEFAULT_TRANSLATION_KEY_PREFIX = "item.";

    private final ResourceLocation id;
    private final String series;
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

    /**
     * 供内容模组的子类调用（继承扩展点）。
     *
     * <p>参数校验已在 {@link #fromJson} 里完成，这里默认信任入参。</p>
     */
    protected VariantDefinition(ResourceLocation id, String series, String translationKey,
                                @Nullable ResourceLocation rarityId, @Nullable ResourceLocation icon,
                                @Nullable String slot, @Nullable String evolutionTarget,
                                float modelPredicateValue, Map<ResourceLocation, Double> attributes) {
        this.id = id;
        this.series = series;
        this.translationKey = translationKey;
        this.rarityId = rarityId;
        this.icon = icon;
        this.slot = slot;
        this.evolutionTarget = evolutionTarget;
        this.modelPredicateValue = modelPredicateValue;
        this.attributes = Collections.unmodifiableMap(new LinkedHashMap<>(attributes));
    }

    /**
     * 供子类「用基类解析结果 + 自己的私有字段」构造时使用。
     *
     * <p>用法见 xlvb 的 {@code XlBoundVariantDefinition}：先 {@code VariantDefinition.fromJson(...)}
     * 拿到基类实例，再读自己的字段（如 {@code tier}），最后一个构造器调用拷进子类。</p>
     */
    protected VariantDefinition(VariantDefinition base) {
        this(base.id, base.series, base.translationKey, base.rarityId, base.icon, base.slot,
                base.evolutionTarget, base.modelPredicateValue, base.attributes);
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

        // ---- 必填字段：缺任何一个都拒绝整条（数据包是我们自己的，出错要立刻暴露） ----

        String series = requireString(json, "series", id);
        if (series == null) {
            return null;
        }
        String slot = requireString(json, "slot", id);
        if (slot == null) {
            return null;
        }
        String translationKey = requireString(json, "translationKey", id);
        if (translationKey == null) {
            return null;
        }
        ResourceLocation rarityId = requireId(json, "rarity", id);
        if (rarityId == null) {
            return null;
        }
        ResourceLocation icon = requireId(json, "icon", id);
        if (icon == null) {
            return null;
        }
        Float modelPredicateValue = requireFloat(json, "modelPredicateValue", id);
        if (modelPredicateValue == null) {
            return null;
        }

        // ---- 选填字段：evolutionTarget 的「哪一档该有」由内容模组自己校验（库不认识档位） ----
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

        return new VariantDefinition(id, series, translationKey, rarityId, icon, slot,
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

    /**
     * 显示名语言键，JSON 未写时兜底为 {@code item.<namespace>.<path>}。
     */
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

    /**
     * 内容模组私有字段的读法：不经过本类，直接读
     * {@link VariantDatapackSource#rawJson(ResourceLocation)} 的原文。
     */

    @Override
    public String toString() {
        return "VariantDefinition[" + this.id + ", series=" + this.series + "]";
    }

    // ------------------------------------------------------------------ 小工具

    /** 读必填字符串；缺失/非字符串/空串 → warn 并返回 null（调用方据此拒绝整条）。 */
    @Nullable
    private static String requireString(JsonObject json, String key, ResourceLocation id) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !isString(element)) {
            Tcclib.LOGGER.warn("变体定义 {} 缺少必填字段 {}（字符串），已整条拒绝", id, key);
            return null;
        }
        String value = element.getAsString().trim();
        if (value.isEmpty()) {
            Tcclib.LOGGER.warn("变体定义 {} 的必填字段 {} 为空，已整条拒绝", id, key);
            return null;
        }
        return value;
    }

    /** 读必填 id；解析失败 → warn 并返回 null。 */
    @Nullable
    private static ResourceLocation requireId(JsonObject json, String key, ResourceLocation id) {
        String raw = requireString(json, key, id);
        if (raw == null) {
            return null;
        }
        ResourceLocation parsed = ResourceLocation.tryParse(raw);
        if (parsed == null) {
            Tcclib.LOGGER.warn("变体定义 {} 的必填字段 {} 不是合法 id（'{}'），已整条拒绝", id, key, raw);
        }
        return parsed;
    }

    /** 读必填浮点；缺失/非数字/NaN/Infinity → warn 并返回 null。 */
    @Nullable
    private static Float requireFloat(JsonObject json, String key, ResourceLocation id) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !isNumber(element)) {
            Tcclib.LOGGER.warn("变体定义 {} 缺少必填字段 {}（数字），已整条拒绝", id, key);
            return null;
        }
        double raw = element.getAsDouble();
        if (!Double.isFinite(raw)) {
            Tcclib.LOGGER.warn("变体定义 {} 的必填字段 {} 不是有限数，已整条拒绝", id, key);
            return null;
        }
        return (float) raw;
    }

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
}
