package com.xlxyvergil.xlvlib.variant.plain;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 通用普通物品变体的不可变数据描述，对应数据包文件
 * {@code data/<ns>/<directory>/<path>.json}（通用普通物品变体层）。
 *
 * <p><b>变体 id 就是文件路径</b>：{@code data/<namespace>/weapon_mods/<path>.json} 的 id 是
 * {@code <namespace>:<path>}，由加载器给出，不从 JSON 读取；{@code namespace} 由 id 反推。</p>
 *
 * <p><b>解析语义：必填字段缺失即整条拒绝。</b>{@link #fromJson(ResourceLocation, JsonElement)}
 * 永不抛异常，非法数据返回 {@code null}，由调用方跳过并记日志。判定细则：</p>
 * <ul>
 *   <li><b>必填</b>：{@code series}（非空字符串）、{@code translationKey}（非空字符串）、
 *       {@code rarity}（合法 {@link ResourceLocation}）、{@code icon}（合法 {@link ResourceLocation}）、
 *       {@code modelPredicateValue}（有限数字）。</li>
 *   <li><b>不读、不要求 {@code slot}</b>：本层物品不占饰品槽；旧数据残留的 {@code slot} 字段
 *       作为未知字段被忽略，不会导致拒绝。</li>
 *   <li><b>{@code slotGroups}</b>：槽位归属的字符串数组（如 {@code ["xlvlib:normal"]} / {@code ["xlvlib:special"]}）。
 *       通用普通物品可不填；<b>武器改装件必须显式填写</b>，缺省解析为空集合时该改装件不允许进入任何槽位。
 *       一旦提供就必须是非空数组且每项都是合法 {@link ResourceLocation}，否则整条定义拒绝。</li>
 *   <li><b>未知字段一律忽略。</b></li>
 *   <li><b>{@code maxLevel}</b>（可选顶层整数，&gt;=0）：融合等级上限的唯一来源。缺省或非法时为 0，
 *       表示该变体没有等级系统；非法值只记一次诊断，不拒绝整条定义、不抛异常。</li>
 * </ul>
 *
 * @param id                 变体 id（= 数据包文件路径 {@code <ns>:<path>}）
 * @param series             系列 key（原始字符串，未命名空间化）
 * @param translationKey     显示名语言键
 * @param rarityId           稀有度 id
 * @param icon               图标贴图 id
 * @param modelPredicateValue 模型谓词取值（模型 {@code overrides} 里比对的数）
 * @param slotGroups         数据包槽位归属（保序不可变）；空集合表示未配置，武器改装件据此禁止安装
 * @param maxLevel           可选融合等级上限（&gt;=0）；0 或缺省表示没有等级系统
 */
public record ItemVariantDefinition(
        ResourceLocation id,
        String series,
        String translationKey,
        ResourceLocation rarityId,
        ResourceLocation icon,
        float modelPredicateValue,
        Set<ResourceLocation> slotGroups,
        int maxLevel) {

    /** 兼容旧 7 参构造：未提供 maxLevel 时视为 0（没有等级系统）。 */
    public ItemVariantDefinition(ResourceLocation id, String series, String translationKey,
                                 ResourceLocation rarityId, ResourceLocation icon, float modelPredicateValue,
                                 Set<ResourceLocation> slotGroups) {
        this(id, series, translationKey, rarityId, icon, modelPredicateValue, slotGroups, 0);
    }

    public ItemVariantDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(series, "series");
        Objects.requireNonNull(translationKey, "translationKey");
        Objects.requireNonNull(rarityId, "rarityId");
        Objects.requireNonNull(icon, "icon");
        Objects.requireNonNull(slotGroups, "slotGroups");
        slotGroups = Collections.unmodifiableSet(new LinkedHashSet<>(slotGroups));
        maxLevel = Math.max(0, maxLevel);
    }

    /**
     * 从一件变体定义文件解析。
     *
     * @param id      变体 id（= 数据包文件路径，不带 {@code .json}）
     * @param element 文件内容；{@code null} 或不是 JSON 对象时返回 {@code null}
     * @return 解析结果；任何非法数据都返回 {@code null}，不抛异常
     */
    @Nullable
    public static ItemVariantDefinition fromJson(ResourceLocation id, @Nullable JsonElement element) {
        Objects.requireNonNull(id, "id");
        if (element == null || !element.isJsonObject()) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 不是 JSON 对象，已跳过", id);
            return null;
        }
        JsonObject json = element.getAsJsonObject();

        String series = requireString(json, "series", id);
        if (series == null) {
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
        Set<ResourceLocation> slotGroups = optionalSlotGroups(json, id);
        if (slotGroups == null) {
            return null;
        }
        int maxLevel = optionalMaxLevel(json, id);
        return new ItemVariantDefinition(id, series, translationKey, rarityId, icon, modelPredicateValue, slotGroups,
                maxLevel);
    }

    /** 来源 namespace，由 {@link #id()} 反推，不写在 JSON 里。 */
    public String namespace() {
        return this.id.getNamespace();
    }

    // ------------------------------------------------------------------ 小工具

    /**
     * 读可选顶层 {@code maxLevel}：缺省返回 0（没有等级系统）；出现但非严格 JSON 整数或为负数时
     * 记一次诊断并返回 0，不拒绝整条定义、不抛异常。
     */
    private static int optionalMaxLevel(JsonObject json, ResourceLocation id) {
        if (json == null || !json.has("maxLevel")) {
            return 0;
        }
        JsonElement element = json.get("maxLevel");
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 的 maxLevel 必须是 >=0 的整数，已按无等级 0 处理", id);
            return 0;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (!primitive.isNumber()) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 的 maxLevel 必须是 >=0 的整数，已按无等级 0 处理", id);
            return 0;
        }
        String raw = primitive.getAsString();
        try {
            int value = Integer.parseInt(raw);
            if (value >= 0) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // 浮点、指数或超出 int 范围的写法都算非法，下面统一记一次诊断。
        }
        Xlvlib.LOGGER.warn("通用物品变体定义 {} 的 maxLevel 必须是 >=0 的整数（实际为 '{}'），已按无等级 0 处理",
                id, raw);
        return 0;
    }

    /**
     * 读可选 {@code slotGroups}：缺省返回空集合；出现但非字符串数组/空数组/含非法 id 时返回 null 拒绝整条。
     */
    @Nullable
    private static Set<ResourceLocation> optionalSlotGroups(JsonObject json, ResourceLocation id) {
        if (!json.has("slotGroups")) {
            return Set.of();
        }
        JsonElement element = json.get("slotGroups");
        if (element == null || element.isJsonNull() || !element.isJsonArray() || element.getAsJsonArray().isEmpty()) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 的 slotGroups 必须是非空字符串数组，已整条拒绝", id);
            return null;
        }
        Set<ResourceLocation> result = new LinkedHashSet<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (entry == null || entry.isJsonNull() || !isString(entry)) {
                Xlvlib.LOGGER.warn("通用物品变体定义 {} 的 slotGroups 含非字符串项，已整条拒绝", id);
                return null;
            }
            String raw = entry.getAsString().trim();
            ResourceLocation groupId = raw.isEmpty() ? null : ResourceLocation.tryParse(raw);
            if (groupId == null) {
                Xlvlib.LOGGER.warn("通用物品变体定义 {} 的 slotGroups 含非法 id '{}'，已整条拒绝", id, raw);
                return null;
            }
            result.add(groupId);
        }
        return result;
    }

    /** 读必填字符串；缺失/非字符串/空串 → warn 并返回 null（调用方据此拒绝整条）。 */
    @Nullable
    private static String requireString(JsonObject json, String key, ResourceLocation id) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !isString(element)) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 缺少必填字段 {}（字符串），已整条拒绝", id, key);
            return null;
        }
        String value = element.getAsString().trim();
        if (value.isEmpty()) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 的必填字段 {} 为空，已整条拒绝", id, key);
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
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 的必填字段 {} 不是合法 id（'{}'），已整条拒绝", id, key, raw);
        }
        return parsed;
    }

    /** 读必填浮点；缺失/非数字/NaN/Infinity → warn 并返回 null。 */
    @Nullable
    private static Float requireFloat(JsonObject json, String key, ResourceLocation id) {
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !isNumber(element)) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 缺少必填字段 {}（数字），已整条拒绝", id, key);
            return null;
        }
        double raw = element.getAsDouble();
        if (!Double.isFinite(raw)) {
            Xlvlib.LOGGER.warn("通用物品变体定义 {} 的必填字段 {} 不是有限数，已整条拒绝", id, key);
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
}
