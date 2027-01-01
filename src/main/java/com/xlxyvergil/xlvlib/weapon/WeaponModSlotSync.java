package com.xlxyvergil.xlvlib.weapon;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 武器改装槽组的服务端 → 客户端一致性快照编解码（槽组<b>不再从数据包加载</b>，本类不注册任何 reload 监听器）。
 *
 * <p><b>服务端</b>：登录与 {@code /reload} 时由 {@code VariantSyncHandler} 调用 {@link #snapshotRawForSync()}，
 * 只读取已冻结的代码注册表 {@link WeaponModSlots}（内置三组 + 各模组代码注册组）并序列化为规范 JSON。
 * 数据包 / 资源包对槽组定义的任何改动都不会进入这份快照。</p>
 *
 * <p><b>客户端</b>：收到 {@code WeaponModSlotSyncS2CPacket} 后调用 {@link #applySynced(Map)}，逐条解析快照并与
 * 本机代码注册表逐 id、逐字段比对：</p>
 * <ul>
 *   <li><b>完全一致</b>（同整合包 + 同数据包/同模组集合的正常情形）：确认成功，<b>不对注册表做任何改动</b>
 *       （两端 common 构造期注册与 order+id 排序已一致，ordinal 天然相同）；</li>
 *   <li><b>不一致</b>（不同模组集合/不同版本服务端，超出支持范围）：记录清晰诊断并整包拒绝，保留本地代码注册表，
 *       绝不覆盖已冻结的注册表；</li>
 *   <li>空表、非对象、任一字段非法或解析失败：整包拒绝并记录错误，本地注册表保持不变。</li>
 * </ul>
 *
 * <p><b>支持范围与限制</b>：仅支持服务端与客户端为同一整合包（相同槽组代码注册集合）。不同注册集之间切换
 * 不做兼容；此时连接会被明确拒绝快照并记录日志，需要一致的环境才能正常交互。</p>
 */
public final class WeaponModSlotSync {

    private static final Gson GSON = new Gson();
    private static final int MAX_COUNT = 64;

    private WeaponModSlotSync() {
    }

    /** 服务端快照：先冻结注册表，再返回 id → 规范化 JSON 文本（非空；至少包含内置三组）。 */
    public static Map<ResourceLocation, String> snapshotRawForSync() {
        WeaponModSlots.freeze();
        Map<ResourceLocation, String> raw = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, WeaponModSlotGroup> entry : WeaponModSlots.snapshotGroups().entrySet()) {
            raw.put(entry.getKey(), GSON.toJson(entry.getValue().toJson()));
        }
        return raw;
    }

    /**
     * 客户端同步落点：严格校验服务端快照与本地代码注册表完全一致。
     * 一致时返回 true 且不做任何修改；不一致/空表/非法条目整包拒绝并返回 false，注册表保持不变。
     */
    public static boolean applySynced(@Nullable Map<ResourceLocation, String> rawById) {
        return validateSynced(rawById);
    }

    /** Validation only: the frozen local registry is never modified. */
    public static boolean validateSynced(@Nullable Map<ResourceLocation, String> rawById) {
        if (rawById == null || rawById.isEmpty()) {
            Xlvlib.LOGGER.error("xlvlib: 收到空的武器改装槽组同步快照，已整包拒绝并保留本地代码注册表");
            return false;
        }
        Map<ResourceLocation, WeaponModSlotGroup> parsed = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
            ResourceLocation id = entry.getKey();
            if (id == null) {
                Xlvlib.LOGGER.error("xlvlib: 武器改装槽组同步快照含 null id，已整包拒绝并保留本地代码注册表");
                return false;
            }
            WeaponModSlotGroup group = decode(id, entry.getValue());
            if (group == null || !id.equals(group.id())) {
                Xlvlib.LOGGER.error("xlvlib: 武器改装槽组同步快照条目 {} 非法，已整包拒绝并保留本地代码注册表", id);
                return false;
            }
            parsed.put(id, group);
        }
        Map<ResourceLocation, WeaponModSlotGroup> local = WeaponModSlots.snapshotGroups();
        if (local.equals(parsed)) {
            Xlvlib.LOGGER.info("xlvlib: 武器改装槽组同步快照与本机代码注册表逐定义一致（{} 条，共 {} 格），已确认且未改动注册表",
                    local.size(), WeaponModSlots.totalSlots());
            return true;
        }
        Xlvlib.LOGGER.error("xlvlib: 武器改装槽组同步快照与本机代码注册表不一致（快照 {} 条 {} 格，本地 {} 条 {} 格）；"
                        + "仅支持同整合包/同注册集，已整包拒绝且未改动本地注册表",
                parsed.size(), sumCounts(parsed), local.size(), WeaponModSlots.totalSlots());
        return false;
    }

    private static int sumCounts(Map<ResourceLocation, WeaponModSlotGroup> groups) {
        int total = 0;
        for (WeaponModSlotGroup group : groups.values()) {
            total += group.count();
        }
        return total;
    }

    @Nullable
    private static WeaponModSlotGroup decode(ResourceLocation id, @Nullable String raw) {
        if (raw == null) {
            Xlvlib.LOGGER.error("xlvlib: 武器改装槽组同步条目 {} 的 JSON 为空", id);
            return null;
        }
        try {
            JsonElement element = GSON.fromJson(raw, JsonElement.class);
            if (element == null || !element.isJsonObject()) {
                Xlvlib.LOGGER.error("xlvlib: 武器改装槽组同步条目 {} 不是 JSON 对象", id);
                return null;
            }
            return parse(id, element.getAsJsonObject());
        } catch (RuntimeException exception) {
            Xlvlib.LOGGER.error("xlvlib: 武器改装槽组同步条目 {} 解析失败：{}", id, exception.toString());
            return null;
        }
    }

    @Nullable
    private static WeaponModSlotGroup parse(ResourceLocation id, JsonObject json) {
        Integer count = readInt(json, "count", null, id);
        if (count == null || count < 1 || count > MAX_COUNT) {
            Xlvlib.LOGGER.error("xlvlib: 同步的武器改装槽组 {} 的 count 必须是 1..{}", id, MAX_COUNT);
            return null;
        }
        Integer columns = readInt(json, "columns", 1, id);
        if (columns == null || columns < 1 || columns > MAX_COUNT) {
            Xlvlib.LOGGER.error("xlvlib: 同步的武器改装槽组 {} 的 columns 必须是 1..{}", id, MAX_COUNT);
            return null;
        }
        Integer offsetX = readInt(json, "offsetX", 0, id);
        Integer offsetY = readInt(json, "offsetY", 0, id);
        Integer order = readInt(json, "order", 1000, id);
        if (offsetX == null || offsetY == null || order == null) {
            return null;
        }
        Integer border = readColor(json, "borderColor", 0xFFB08D45, id);
        Integer fill = readColor(json, "fillColor", 0xFFF1E9D6, id);
        Integer hoverBorder = readColor(json, "hoverBorderColor", 0xFFB8860B, id);
        Integer hoverFill = readColor(json, "hoverFillColor", 0xFFEAE0C4, id);
        if (border == null || fill == null || hoverBorder == null || hoverFill == null) {
            return null;
        }
        ResourceLocation texture = null;
        if (json.has("texture") && !json.get("texture").isJsonNull()) {
            String rawTexture = readString(json, "texture", null, id);
            if (rawTexture == null) {
                return null;
            }
            texture = rawTexture.isEmpty() ? null : ResourceLocation.tryParse(rawTexture);
            if (rawTexture.isEmpty() || texture == null) {
                Xlvlib.LOGGER.error("xlvlib: 同步的武器改装槽组 {} 的 texture 不是合法资源 id", id);
                return null;
            }
        }
        String nameKey = readString(json, "nameKey", "", id);
        String descriptionKey = readString(json, "descriptionKey", "", id);
        if (nameKey == null || descriptionKey == null) {
            return null;
        }
        WeaponModSlotGroup.Builder builder = WeaponModSlotGroup.builder(id, count)
                .columns(columns)
                .offset(offsetX, offsetY)
                .order(order)
                .colors(border, fill, hoverBorder, hoverFill)
                .tooltip(nameKey, descriptionKey);
        if (texture != null) {
            builder.texture(texture);
        }
        return builder.build();
    }

    @Nullable
    private static Integer readInt(JsonObject json, String key, @Nullable Integer defaultValue, ResourceLocation id) {
        if (!json.has(key)) {
            return defaultValue;
        }
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            Xlvlib.LOGGER.error("xlvlib: 同步的武器改装槽组 {} 的 {} 不是数字", id, key);
            return null;
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value) || value != Math.rint(value)
                || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            Xlvlib.LOGGER.error("xlvlib: 同步的武器改装槽组 {} 的 {} 不是合法整数", id, key);
            return null;
        }
        return (int) value;
    }

    @Nullable
    private static Integer readColor(JsonObject json, String key, int defaultValue, ResourceLocation id) {
        if (!json.has(key)) {
            return defaultValue;
        }
        String raw = readString(json, key, null, id);
        if (raw == null) {
            return null;
        }
        try {
            if (raw.matches("#[0-9A-Fa-f]{6}")) {
                return 0xFF000000 | Integer.parseUnsignedInt(raw.substring(1), 16);
            }
            if (raw.matches("#[0-9A-Fa-f]{8}")) {
                return (int) Long.parseLong(raw.substring(1), 16);
            }
        } catch (NumberFormatException ignored) {
            // 落到下面统一告警
        }
        Xlvlib.LOGGER.error("xlvlib: 同步的武器改装槽组 {} 的 {} 必须是 #RRGGBB 或 #AARRGGBB", id, key);
        return null;
    }

    @Nullable
    private static String readString(JsonObject json, String key, @Nullable String defaultValue, ResourceLocation id) {
        if (!json.has(key)) {
            return defaultValue;
        }
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()
                || !element.getAsJsonPrimitive().isString()) {
            Xlvlib.LOGGER.error("xlvlib: 同步的武器改装槽组 {} 的 {} 不是字符串", id, key);
            return null;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        return primitive.getAsString().trim();
    }
}
