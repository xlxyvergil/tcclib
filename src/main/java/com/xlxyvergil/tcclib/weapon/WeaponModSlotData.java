package com.xlxyvergil.tcclib.weapon;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 武器改装槽组数据包：{@code data/<ns>/weapon_mod_slots/<path>.json}，文件路径（去掉 .json）即槽组 id。
 *
 * <p>服务端数据包重载时整层替换 {@link WeaponModSlots} 的数据包定义层，并随登录 / {@code /reload}
 * 由网络包同步到客户端。字段：</p>
 * <ul>
 *   <li>{@code count}：必填，1..64，槽位格数；</li>
 *   <li>{@code columns}：可选，默认 1，网格列数（1..64）；</li>
 *   <li>{@code offsetX}/{@code offsetY}：可选，默认 0，相对普通网格原点的像素偏移；</li>
 *   <li>{@code order}：可选，默认 1000，排序权小的在前，同权按 id 字典序；</li>
 *   <li>{@code borderColor}/{@code fillColor}/{@code hoverBorderColor}/{@code hoverFillColor}：
 *       可选，{@code #RRGGBB} 或 {@code #AARRGGBB}，缺省沿用内置配色；</li>
 *   <li>{@code texture}/{@code nameKey}/{@code descriptionKey}：可选，槽框底图与空槽提示文案；</li>
 *   未知字段忽略。任意已提供字段非法则整条槽组拒绝，不影响其它槽组。</li>
 * </ul>
 */
public final class WeaponModSlotData extends SimpleJsonResourceReloadListener {

    public static final String DIRECTORY = "weapon_mod_slots";
    private static final Gson GSON = new Gson();
    private static final int MAX_COUNT = 64;
    public static final WeaponModSlotData INSTANCE = new WeaponModSlotData();

    private WeaponModSlotData() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<ResourceLocation, WeaponModSlotGroup> loaded = parseAll(objects);
        WeaponModSlots.replaceDatapack(loaded);
        Tcclib.LOGGER.info("tcclib: 武器改装槽组已装载 {} 条，共 {} 格（数据包）",
                loaded.size(), loaded.values().stream().mapToInt(WeaponModSlotGroup::count).sum());
    }

    /** 解析服务端资源包对象；坏条目单独跳过。 */
    public static Map<ResourceLocation, WeaponModSlotGroup> parseAll(Map<ResourceLocation, ? extends JsonElement> objects) {
        Map<ResourceLocation, WeaponModSlotGroup> loaded = new LinkedHashMap<>();
        if (objects == null) {
            return loaded;
        }
        for (Map.Entry<ResourceLocation, ? extends JsonElement> entry : objects.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            try {
                WeaponModSlotGroup group = parse(entry.getKey(), entry.getValue());
                if (group != null) {
                    loaded.put(entry.getKey(), group);
                }
            } catch (RuntimeException exception) {
                Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 解析异常，已跳过：{}", entry.getKey(), exception.toString());
            }
        }
        return loaded;
    }

    @Nullable
    public static WeaponModSlotGroup parse(ResourceLocation id, @Nullable JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 不是 JSON 对象，已跳过", id);
            return null;
        }
        JsonObject json = element.getAsJsonObject();
        Integer count = readInt(json, "count", null, id);
        if (count == null || count < 1 || count > MAX_COUNT) {
            Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 的 count 必须是 1..{}，已跳过", id, MAX_COUNT);
            return null;
        }
        Integer columns = readInt(json, "columns", 1, id);
        if (columns == null || columns < 1 || columns > MAX_COUNT) {
            Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 的 columns 必须是 1..{}，已跳过", id, MAX_COUNT);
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
                Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 的 texture 不是合法资源 id，已跳过", id);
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

    /** 服务端同步快照：仅数据包层，id → 规范化 JSON 文本。空层返回空 Map。 */
    public static Map<ResourceLocation, String> snapshotRawForSync() {
        Map<ResourceLocation, String> raw = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, WeaponModSlotGroup> entry : WeaponModSlots.datapackGroups().entrySet()) {
            raw.put(entry.getKey(), GSON.toJson(entry.getValue().toJson()));
        }
        return raw;
    }

    /** 客户端/通用同步落点：解析服务端下发的整层快照并替换数据包层；空表合法。 */
    public static void applySynced(Map<ResourceLocation, String> rawById) {
        Map<ResourceLocation, JsonElement> parsed = new LinkedHashMap<>();
        if (rawById != null) {
            for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
                try {
                    JsonElement element = GSON.fromJson(entry.getValue(), JsonElement.class);
                    if (element != null && element.isJsonObject()) {
                        parsed.put(entry.getKey(), element);
                    } else {
                        Tcclib.LOGGER.warn("tcclib: 武器改装槽组同步条目 {} 不是 JSON 对象，已跳过", entry.getKey());
                    }
                } catch (RuntimeException exception) {
                    Tcclib.LOGGER.warn("tcclib: 武器改装槽组同步条目 {} 解析失败，已跳过：{}",
                            entry.getKey(), exception.toString());
                }
            }
        }
        Map<ResourceLocation, WeaponModSlotGroup> loaded = parseAll(parsed);
        WeaponModSlots.replaceDatapack(loaded);
        Tcclib.LOGGER.info("tcclib: 武器改装槽组已同步 {} 条（服务端）", loaded.size());
    }

    @Nullable
    private static Integer readInt(JsonObject json, String key, @Nullable Integer defaultValue, ResourceLocation id) {
        if (!json.has(key)) {
            return defaultValue;
        }
        JsonElement element = json.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 的 {} 不是数字，已跳过", id, key);
            return null;
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value) || value != Math.rint(value)
                || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 的 {} 不是合法整数，已跳过", id, key);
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
        Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 的 {} 必须是 #RRGGBB 或 #AARRGGBB，已跳过", id, key);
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
            Tcclib.LOGGER.warn("tcclib: 武器改装槽组 {} 的 {} 不是字符串，已跳过", id, key);
            return null;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        return primitive.getAsString().trim();
    }
}
