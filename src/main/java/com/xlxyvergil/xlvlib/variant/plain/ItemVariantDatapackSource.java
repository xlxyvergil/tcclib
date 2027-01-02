package com.xlxyvergil.xlvlib.variant.plain;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.xlvlib.Xlvlib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 通用普通物品变体定义的数据包加载器（新通用层，与旧 {@code VariantDatapackSource} 完全隔离）。
 *
 * <p>扫描 {@code data/<任意 namespace>/<directory>/*.json}，构建变体 id → 定义的索引。
 * <b>命名空间无关</b>：文件路径即变体 id，如 {@code data/<namespace>/weapon_mods/<path>.json}
 * → {@code <namespace>:<path>}。</p>
 *
 * <p><b>1.21.1 注册方式：</b>调用方在 mod 构造阶段 {@link #register(ItemVariantDatapackSource)}；
 * {@link Xlvlib} 构造器已把 {@link #onAddReloadListener(AddReloadListenerEvent)} 挂到
 * game bus（{@code NeoForge.EVENT_BUS}），数据包重载/ {@code /reload} 时逐个
 * {@code event.addListener(source)}。</p>
 *
 * <p><b>与旧源的区别：</b>服务端空表是合法结果（清空本源），不套用旧源「空表保留已有」的保护；
 * 不刷新在线玩家（属性引擎事件驱动，无额外缓存需要重建）；不注册到客户端资源重载，
 * 客户端定义一律由 {@code ItemVariantSyncS2CPacket} 按源下发。</p>
 */
public class ItemVariantDatapackSource extends SimpleJsonResourceReloadListener {

    /** 目录解析策略；默认使用通用物品变体 JSON 格式。 */
    @FunctionalInterface
    public interface DefinitionParser {
        @Nullable
        ItemVariantDefinition parse(ResourceLocation id, JsonElement element);
    }

    /** 原始 JSON 序列化用（独立于父类私有 Gson）。 */
    private static final Gson GSON = new Gson();

    /** 所有已登记的通用源（与旧 {@code VariantDatapackSource.SOURCES} 完全隔离）。 */
    private static final List<ItemVariantDatapackSource> SOURCES = new CopyOnWriteArrayList<>();

    /** 本源的目录名（如 {@code weapon_mods}）。 */
    private final String directory;
    private final DefinitionParser parser;

    /** 本源的变体：id → 定义。 */
    private volatile Map<ResourceLocation, ItemVariantDefinition> variantsById = Collections.emptyMap();

    /** 本源的变体：系列 key → 定义列表（按 id 排序）。 */
    private volatile Map<String, List<ItemVariantDefinition>> variantsBySeries = Collections.emptyMap();

    /** 本源的原始 JSON：id → 文件内容（只保留被接受的条目）。 */
    private volatile Map<ResourceLocation, VariantData> rawById = Collections.emptyMap();

    /** Use one static decoder per immutable field schema. Never capture a stack or player. */
    @FunctionalInterface
    public interface Field<T> {
        T decode(JsonObject raw, int maxLevel);
    }

    /** Owned by exactly one accepted variant in one reload/sync snapshot. */
    private static final class VariantData {
        final JsonObject raw;
        final int maxLevel;
        final Map<Field<?>, Object> fields = new IdentityHashMap<>();

        VariantData(JsonObject raw, int maxLevel) {
            this.raw = raw.deepCopy();
            this.maxLevel = maxLevel;
        }

        @SuppressWarnings("unchecked") // The key is the exact decoder that produced the value.
        synchronized <T> T read(Field<T> decoder) {
            Object value = fields.get(decoder);
            if (value == null) {
                value = java.util.Objects.requireNonNull(decoder.decode(raw.deepCopy(), maxLevel));
                fields.put(decoder, value);
            }
            return (T) value;
        }
    }

    @Nullable
    public static <T> T field(ResourceLocation id, Field<T> decoder) {
        if (id == null) return null;
        VariantData found = null;
        for (ItemVariantDatapackSource source : SOURCES) {
            VariantData data = source.rawById.get(id);
            if (data != null) {
                if (found != null) return null;
                found = data;
            }
        }
        return found == null ? null : found.read(decoder);
    }

    @Nullable
    public <T> T fieldInSource(ResourceLocation id, Field<T> decoder) {
        VariantData data = id == null ? null : this.rawById.get(id);
        return data == null ? null : data.read(decoder);
    }

    /**
     * 用指定目录名构造加载器。
     *
     * @param directory 数据包内目录名（如 {@code weapon_mods}），非空且不含 {@code '/'}
     */
    public ItemVariantDatapackSource(String directory) {
        this(directory, ItemVariantDefinition::fromJson);
    }

    /** 使用指定定义解析器构造加载器。 */
    public ItemVariantDatapackSource(String directory, DefinitionParser parser) {
        super(new Gson(), requireValidDirectory(directory));
        this.directory = directory;
        this.parser = java.util.Objects.requireNonNull(parser, "parser");
    }

    private static String requireValidDirectory(String directory) {
        if (directory == null || directory.isBlank() || directory.indexOf('/') >= 0) {
            throw new IllegalArgumentException("通用物品变体目录名非法：" + directory);
        }
        return directory;
    }

    // ------------------------------------------------------------------ 登记

    /**
     * 登记一个通用源，使其被 {@link #onAddReloadListener(AddReloadListenerEvent)} 一起挂载、
     * 并且其数据参与静态跨源查询。
     *
     * @return 传入的实例，便于链式初始化
     * @throws IllegalStateException 同目录名已登记
     */
    public static ItemVariantDatapackSource register(ItemVariantDatapackSource source) {
        if (source == null) {
            throw new IllegalArgumentException("source 不能为 null");
        }
        synchronized (SOURCES) {
            for (ItemVariantDatapackSource existing : SOURCES) {
                if (existing.directory.equals(source.directory)) {
                    throw new IllegalStateException("通用物品变体目录名重复登记：" + source.directory);
                }
            }
            SOURCES.add(source);
        }
        return source;
    }

    /**
     * {@link AddReloadListenerEvent} 的回调：把所有已登记通用源挂到本次数据包重载。
     * 必须由 {@code NeoForge.EVENT_BUS} 触发（由 {@link Xlvlib} 构造器统一订阅）。
     */
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        for (ItemVariantDatapackSource source : SOURCES) {
            event.addListener(source);
        }
    }

    /** 已登记通用源的不可变快照。 */
    public static List<ItemVariantDatapackSource> sources() {
        return List.copyOf(SOURCES);
    }

    /** 按目录标识查找已登记源；未登记返回 {@code null}。 */
    @Nullable
    public static ItemVariantDatapackSource byDirectory(String directory) {
        if (directory == null) {
            return null;
        }
        for (ItemVariantDatapackSource source : SOURCES) {
            if (source.directory.equals(directory)) {
                return source;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ 加载

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        rebuild(objects, "数据包");
    }

    /**
     * 服务端同步快照的落表入口（{@code ItemVariantSyncS2CPacket} 专用）。
     *
     * <p><b>空表合法</b>：空 Map 表示服务端本源已清空，照实清空本源。坏条目单条 warn 跳过。</p>
     *
     * @param raw    id → 原始 JSON 对象
     * @param origin 数据来源描述，只用于日志
     */
    public void applySnapshot(Map<ResourceLocation, JsonObject> raw, String origin) {
        Map<ResourceLocation, JsonElement> objects = new TreeMap<>();
        if (raw != null) {
            for (Map.Entry<ResourceLocation, JsonObject> entry : raw.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    Xlvlib.LOGGER.warn("通用物品变体[{}]同步快照含空条目，已跳过", this.directory);
                    continue;
                }
                objects.put(entry.getKey(), entry.getValue());
            }
        }
        rebuild(objects, origin);
    }

    /**
     * 清空本源的变体表（客户端断开连接/切换远程服时调用）。
     * 只清内存表，不触发模型重烘焙。
     */
    public void clear() {
        this.variantsById = Collections.emptyMap();
        this.variantsBySeries = Collections.emptyMap();
        this.rawById = Collections.emptyMap();
        Xlvlib.LOGGER.debug("xlvlib: 通用物品变体[{}]定义表已清空", this.directory);
    }

    /**
     * 唯一的解析 / 校验 / 落表路径：数据包重载与网络快照都从这里进。
     * 全部算完后三个 volatile 字段一次性原子替换（不加锁）。
     */
    private void rebuild(Map<ResourceLocation, ? extends JsonElement> objects, String origin) {
        String source = origin == null || origin.isBlank() ? "未知来源" : origin;
        Map<ResourceLocation, JsonElement> sorted = new TreeMap<>(objects);
        Map<ResourceLocation, ItemVariantDefinition> byId = new LinkedHashMap<>();
        Map<ResourceLocation, VariantData> raw = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : sorted.entrySet()) {
            ResourceLocation id = entry.getKey();
            if (id == null) {
                continue;
            }
            try {
                JsonElement element = entry.getValue();
                if (element == null || !element.isJsonObject()) {
                    Xlvlib.LOGGER.warn("通用物品变体[{}]定义 {} 不是 JSON 对象，已跳过", this.directory, id);
                    continue;
                }
                ItemVariantDefinition definition = this.parser.parse(id, element);
                if (definition == null) {
                    // fromJson 内部已记 warn
                    continue;
                }
                raw.put(id, new VariantData(element.getAsJsonObject(), definition.maxLevel()));
                ItemVariantDefinition previous = byId.put(id, definition);
                if (previous != null) {
                    Xlvlib.LOGGER.warn("通用物品变体[{}] id {} 重复定义，后读取的覆盖先读取的", this.directory, id);
                }
            } catch (RuntimeException exception) {
                Xlvlib.LOGGER.warn("通用物品变体[{}]定义 {} 解析时发生异常，已跳过：{}",
                        this.directory, id, exception.toString());
            }
        }

        Map<String, List<ItemVariantDefinition>> bySeries = new TreeMap<>();
        for (ItemVariantDefinition definition : byId.values()) {
            bySeries.computeIfAbsent(definition.series(), key -> new ArrayList<>()).add(definition);
        }
        Map<String, List<ItemVariantDefinition>> frozenBySeries = new LinkedHashMap<>();
        for (Map.Entry<String, List<ItemVariantDefinition>> entry : bySeries.entrySet()) {
            frozenBySeries.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        this.variantsById = Collections.unmodifiableMap(byId);
        this.variantsBySeries = Collections.unmodifiableMap(frozenBySeries);
        this.rawById = Collections.unmodifiableMap(raw);

        int rejected = objects.size() - byId.size();
        Xlvlib.LOGGER.info("通用物品变体[{}]已装载：{} 条，{} 个系列，{} 条被拒绝（数据源：{}）",
                this.directory, byId.size(), frozenBySeries.size(), Math.max(0, rejected), source);
    }

    // ------------------------------------------------------------------ 实例查询

    /** 本源目录名。 */
    public String directory() {
        return this.directory;
    }

    /** 本源内的单条查询（不做跨源合并）。 */
    @Nullable
    public ItemVariantDefinition find(ResourceLocation id) {
        return id == null ? null : this.variantsById.get(id);
    }

    /** 本源内全部变体（不可变、按 id 排序）。 */
    public Map<ResourceLocation, ItemVariantDefinition> variants() {
        return this.variantsById;
    }

    /** 本源内某系列的变体（不可变、按 id 排序；无此系列返回空列表）。 */
    public List<ItemVariantDefinition> series(String series) {
        if (series == null) {
            return List.of();
        }
        return this.variantsBySeries.getOrDefault(series, List.of());
    }

    /** 某个变体文件的原始 JSON（本源内，仅被接受的条目）；不存在返回 {@code null}。只读。 */
    @Nullable
    public JsonObject rawJson(ResourceLocation id) {
        VariantData data = id == null ? null : this.rawById.get(id);
        return data == null ? null : data.raw.deepCopy();
    }

    /** 全部变体的原始 JSON 文本（id → Gson 重新序列化的原文）；空表返回空 Map。 */
    public Map<ResourceLocation, String> allRawJson() {
        Map<ResourceLocation, String> snapshot = new LinkedHashMap<>(this.rawById.size());
        for (Map.Entry<ResourceLocation, VariantData> entry : this.rawById.entrySet()) {
            snapshot.put(entry.getKey(), GSON.toJson(entry.getValue().raw));
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /** 本源当前是否为空表。 */
    public boolean isEmpty() {
        return this.variantsById.isEmpty();
    }

    // ------------------------------------------------------------------ 静态跨源查询

    /** 按变体 id 查询（精确匹配，跨所有已登记通用源）。 */
    @Nullable
    public static ItemVariantDefinition get(@Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        ItemVariantDefinition found = null;
        for (ItemVariantDatapackSource source : SOURCES) {
            ItemVariantDefinition definition = source.variantsById.get(id);
            if (definition != null) {
                if (found != null) return null;
                found = definition;
            }
        }
        return found;
    }

    /** 某系列的全部变体（跨源合并，TreeMap 去重按 id 排序；无此系列返回空列表）。 */
    public static List<ItemVariantDefinition> bySeries(String series) {
        if (series == null || series.isEmpty()) {
            return List.of();
        }
        Map<ResourceLocation, ItemVariantDefinition> merged = new TreeMap<>();
        for (ItemVariantDatapackSource source : SOURCES) {
            for (ItemVariantDefinition definition : source.variantsBySeries.getOrDefault(series, List.of())) {
                if (get(definition.id()) != null) merged.put(definition.id(), definition);
            }
        }
        return List.copyOf(merged.values());
    }

    /**
     * 某个变体的原始 JSON（跨源查询）；不存在返回 {@code null}。只读。
     *
     * <p>注意：Java 不允许静态方法与实例方法同签名（实例侧已有 {@link #rawJson(ResourceLocation)}），
     * 故跨源静态查询命名为 {@code findRawJson}。</p>
     */
    @Nullable
    public static JsonObject findRawJson(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        VariantData found = null;
        for (ItemVariantDatapackSource source : SOURCES) {
            VariantData data = source.rawById.get(id);
            if (data != null) {
                if (found != null) return null;
                found = data;
            }
        }
        return found == null ? null : found.raw;
    }

    /** 清空所有新通用源（客户端切换远程服时调用）。 */
    public static void clearAll() {
        for (ItemVariantDatapackSource source : SOURCES) {
            source.clear();
        }
    }
}
