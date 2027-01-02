package com.xlxyvergil.xlvlib.modding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import javax.annotation.Nullable;

/**
 * 单张改装件的静态改装元数据（公共契约 record）。
 *
 * <p>来自 {@code data/<namespace>/weapon_mods/<id>.json} 顶层的 {@code xlvlib_modding} 对象：</p>
 * <pre>
 * "xlvlib_modding": { "polarity": "madurai", "capacityCost": 5, "capacityPerLevel": 1 }
 * </pre>
 *
 * <p>解析是严格的（fail-closed）：只接受 JSON 原始整数（字符串、浮点、指数写法、越界一律非法），
 * 极性必须是 {@link ModdingPolarity#byId(String)} 认识的七个小写 id 之一（{@code none} 在卡元数据里合法，
 * 表示该卡无极性、原价计费）。任何缺失/非法都让 {@link #fromDefinitionJson} 返回 {@code null}，
 * 由调用方区分「卡元数据缺失/非法」与「无元数据卡豁免」。</p>
 *
 * @param polarity          卡极性（可为 {@link ModdingPolarity#NONE}）
 * @param capacityCost      显示 1 级（内部 0 级）的基础容量消耗，整数 1..60
 * @param capacityPerLevel  每升 1 个显示等级增加的容量点数，整数 0..10
 */
public record ModdingMetadata(ModdingPolarity polarity, int capacityCost, int capacityPerLevel) {

    /** 定义 JSON 中的字段名。 */
    public static final String JSON_KEY = "xlvlib_modding";
    /** 基础容量消耗下界。 */
    public static final int MIN_CAPACITY_COST = 1;
    /** 基础容量消耗上界。 */
    public static final int MAX_CAPACITY_COST = 60;
    /** 每显示等级增量下界。 */
    public static final int MIN_CAPACITY_PER_LEVEL = 0;
    /** 每显示等级增量上界。 */
    public static final int MAX_CAPACITY_PER_LEVEL = 10;

    public ModdingMetadata {
        if (polarity == null) {
            throw new IllegalArgumentException("polarity 不能为空");
        }
        if (capacityCost < MIN_CAPACITY_COST || capacityCost > MAX_CAPACITY_COST) {
            throw new IllegalArgumentException("capacityCost 超出范围 1..60: " + capacityCost);
        }
        if (capacityPerLevel < MIN_CAPACITY_PER_LEVEL || capacityPerLevel > MAX_CAPACITY_PER_LEVEL) {
            throw new IllegalArgumentException("capacityPerLevel 超出范围 0..10: " + capacityPerLevel);
        }
    }

    /**
     * 从一份 {@code weapon_mods} 定义 JSON 的根对象读取并严格解析 {@link #JSON_KEY}。
     *
     * @param definitionJson 定义根对象（可为 {@code null}）
     * @return 合法元数据；缺失 {@code xlvlib_modding}、不是对象或任一字段缺失/非法时返回 {@code null}
     */
    @Nullable
    public static ModdingMetadata fromDefinitionJson(@Nullable JsonObject definitionJson) {
        if (definitionJson == null) {
            return null;
        }
        JsonElement entry = definitionJson.get(JSON_KEY);
        if (entry == null || !entry.isJsonObject()) {
            return null;
        }
        return fromEntryJson(entry.getAsJsonObject());
    }

    /**
     * 严格解析一个 {@code xlvlib_modding} 对象。
     *
     * @param entryJson {@code xlvlib_modding} 的值（可为 {@code null}）
     * @return 合法元数据；任何字段缺失/非法返回 {@code null}，不抛异常
     */
    @Nullable
    public static ModdingMetadata fromEntryJson(@Nullable JsonObject entryJson) {
        if (entryJson == null) {
            return null;
        }
        JsonElement polarityElement = entryJson.get("polarity");
        if (polarityElement == null || !polarityElement.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive polarityPrimitive = polarityElement.getAsJsonPrimitive();
        if (!polarityPrimitive.isString()) {
            return null;
        }
        ModdingPolarity polarity = ModdingPolarity.byId(polarityPrimitive.getAsString());
        if (polarity == null) {
            return null;
        }
        Integer cost = readStrictInt(entryJson.get("capacityCost"));
        if (cost == null || cost < MIN_CAPACITY_COST || cost > MAX_CAPACITY_COST) {
            return null;
        }
        Integer perLevel = readStrictInt(entryJson.get("capacityPerLevel"));
        if (perLevel == null || perLevel < MIN_CAPACITY_PER_LEVEL || perLevel > MAX_CAPACITY_PER_LEVEL) {
            return null;
        }
        return new ModdingMetadata(polarity, cost, perLevel);
    }

    /**
     * 只接受 JSON 数字原始字面量为十进制整数的值：{@code 5} 合法；{@code "5"}、{@code 5.0}、{@code 5e0}、
     * {@code true}、{@code null}、超出 int 的值全部返回 {@code null}。
     */
    @Nullable
    private static Integer readStrictInt(@Nullable JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (!primitive.isNumber()) {
            return null;
        }
        String literal = primitive.getAsString();
        if (literal == null || literal.isEmpty()) {
            return null;
        }
        int start = literal.charAt(0) == '-' ? 1 : 0;
        if (start == literal.length()) {
            return null;
        }
        for (int i = start; i < literal.length(); i++) {
            char c = literal.charAt(i);
            if (c < '0' || c > '9') {
                return null;
            }
        }
        try {
            return Integer.valueOf(literal);
        } catch (NumberFormatException overflow) {
            return null;
        }
    }
}
