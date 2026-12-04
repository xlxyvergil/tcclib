package com.xlxyvergil.tcclib.variant;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 变体定义的数据包加载器（契约见 SPLIT-PLAN §13.5）。
 *
 * <p>扫描 {@code data/<任意 namespace>/curio_variants/*.json}，构建变体 id → 定义的索引。
 * <b>命名空间无关</b>：任何 namespace 下的 {@code curio_variants} 目录都收，内容模组把定义放在
 * 自己的 namespace 里（文件路径即变体 id，如 {@code data/tcc/curio_variants/zhuhuo_3.json}
 * → {@code tcc:zhuhuo_3}）。</p>
 *
 * <p><b>注册方式：</b>本监听器必须挂在 <b>game bus</b> 上——{@link AddReloadListenerEvent}
 * 没有实现 {@code IModBusEvent}，在 mod 总线上永远收不到。按约束由 {@link Tcclib} 构造器统一订阅：</p>
 * <pre>
 * MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -&gt; VariantDatapackSource.onAddReloadListener(e));
 * </pre>
 *
 * <p><b>容错：</b>单个文件解析失败只 log warn 并跳过，不影响其余变体，也绝不把异常抛出加载链路
 * （{@link SimpleJsonResourceReloadListener} 在主线程 apply，抛异常会让数据包重载整体失败）。</p>
 *
 * <p><b>多源登记：</b>{@link #INSTANCE} 用默认目录 {@link #DEFAULT_DIRECTORY}；内容模组若需不同目录，
 * 自行 {@link #VariantDatapackSource(String)} 构造并 {@link #register(VariantDatapackSource)}，
 * 静态查询会合并所有已登记源。</p>
 */
public class VariantDatapackSource extends SimpleJsonResourceReloadListener {

    /** 变体定义的默认目录名。
     * <p>注：§13.4 提到「两个 mod 的差异只有数据文件目录名」，但 §13.5 与本次任务明确固定为
     * {@code curio_variants}；自定义目录走公开构造器。</p>
     */
    public static final String DEFAULT_DIRECTORY = "curio_variants";

    /** 默认实例；已登记在 {@link #SOURCES} 中。 */
    public static final VariantDatapackSource INSTANCE;

    /** 所有已登记的加载源（通常只有 {@link #INSTANCE}）。 */
    private static final List<VariantDatapackSource> SOURCES = new CopyOnWriteArrayList<>();

    /**
     * 变体定义的构造方式，默认 {@link VariantDefinition#fromJson}。
     *
     * <p><b>这是给内容模组的扩展点</b>：内容模组若需要在变体 JSON 里放私有字段
     * （例如 xlvb 的「档位」{@code tier}），应当<b>继承 {@link VariantDefinition}</b>，
     * 自己解析私有字段，然后在 {@code @Mod} 构造器里把工厂换掉：</p>
     * <pre>
     * VariantDatapackSource.setDefinitionFactory(XlBoundVariantDefinition::parse);
     * </pre>
     * <p>共用库不认识这些私有字段，也不为它们保留通用容器。</p>
     */
    @FunctionalInterface
    public interface DefinitionFactory {
        /**
         * @param id   变体 id（文件路径）
         * @param json 文件内容（保证是 JSON 对象）
         * @return 解析结果；非法返回 {@code null}（调用方跳过该条）
         */
        @Nullable
        VariantDefinition create(ResourceLocation id, JsonObject json);
    }

    private static volatile DefinitionFactory definitionFactory = VariantDefinition::fromJson;

    /** 是否已被内容模组替换过（只用于在重复替换时提示，不影响行为）。 */
    private static volatile boolean factoryReplaced;

    /**
     * 替换变体定义的构造方式（见 {@link DefinitionFactory}）。
     *
     * <p>必须在数据包重载<b>之前</b>调用，即内容模组的 {@code @Mod} 构造器里。多次调用以最后一次为准。</p>
     */
    public static void setDefinitionFactory(DefinitionFactory factory) {
        if (factory == null) {
            return;
        }
        if (factoryReplaced) {
            Tcclib.LOGGER.warn("变体定义工厂被重复替换，以最后一次为准");
        }
        definitionFactory = factory;
        factoryReplaced = true;
    }

    // 静态初始化顺序：SOURCES 必须先于 INSTANCE 完成初始化，register(INSTANCE) 才不是在写 null
    static {
        INSTANCE = register(new VariantDatapackSource(DEFAULT_DIRECTORY));
    }

    /** 本源的变体：id → 定义。 */
    private volatile Map<ResourceLocation, VariantDefinition> variantsById = Collections.emptyMap();

    /** 本源的变体：系列 key → 定义列表（按 id 排序）。 */
    private volatile Map<String, List<VariantDefinition>> variantsBySeries = Collections.emptyMap();

    /**
     * 用指定目录名构造加载器。
     *
     * @param directory 数据包内目录名（如 {@code curio_variants}），不带命名空间与 {@code .json}
     */
    public VariantDatapackSource(String directory) {
        super(new Gson(), directory);
    }

    // ------------------------------------------------------------------ 登记

    /**
     * 登记一个加载源，使其被 {@link #onAddReloadListener(AddReloadListenerEvent)} 一起挂载、
     * 并且其数据参与静态查询合并。
     *
     * @return 传入的实例，便于链式初始化
     */
    public static VariantDatapackSource register(VariantDatapackSource source) {
        if (!SOURCES.contains(source)) {
            SOURCES.add(source);
        }
        return source;
    }

    /**
     * {@link AddReloadListenerEvent} 的回调：把所有已登记源挂到本次数据包重载。
     * <b>必须由 {@code MinecraftForge.EVENT_BUS} 触发</b>（见类注释）。
     */
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        for (VariantDatapackSource source : SOURCES) {
            event.addListener(source);
        }
    }

    // ------------------------------------------------------------------ 加载

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        // TreeMap 保证按 id 排序，日志与 bySeries 的顺序在多次重载间稳定
        Map<ResourceLocation, VariantDefinition> byId = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : new TreeMap<>(objects).entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                JsonElement element = entry.getValue();
                if (element == null || !element.isJsonObject()) {
                    Tcclib.LOGGER.warn("变体定义 {} 不是 JSON 对象，已跳过", id);
                    continue;
                }
                VariantDefinition definition = definitionFactory.create(id, element.getAsJsonObject());
                if (definition == null) {
                    // fromJson 内部已记 warn，这里不重复刷日志
                    continue;
                }
                VariantDefinition previous = byId.put(id, definition);
                if (previous != null) {
                    Tcclib.LOGGER.warn("变体 id {} 重复定义，后读取的覆盖先读取的", id);
                }
            } catch (RuntimeException exception) {
                // 兜底：Gson 解析异常、栈溢出之类都别让重载崩掉
                Tcclib.LOGGER.warn("变体定义 {} 解析时发生异常，已跳过：{}", id, exception.toString());
            }
        }

        Map<String, List<VariantDefinition>> bySeries = new TreeMap<>();
        for (VariantDefinition definition : byId.values()) {
            bySeries.computeIfAbsent(definition.series(), key -> new ArrayList<>()).add(definition);
        }
        Map<String, List<VariantDefinition>> frozenBySeries = new LinkedHashMap<>();
        for (Map.Entry<String, List<VariantDefinition>> entry : bySeries.entrySet()) {
            frozenBySeries.put(entry.getKey(), List.copyOf(entry.getValue()));
        }

        this.variantsById = Collections.unmodifiableMap(byId);
        this.variantsBySeries = Collections.unmodifiableMap(frozenBySeries);
        // 必填字段改为强制后，rejected 必须能被一眼看到：有拒绝就升级为 warn，避免"变体莫名消失"却查不到原因
        int rejected = objects.size() - byId.size();
        if (rejected > 0) {
            Tcclib.LOGGER.warn("变体定义已装载：{} 条，{} 个系列；<{} 条被拒绝>（原因见上方 warn；"
                    + "数据包是我们自己的，出现拒绝说明该文件缺必填字段）",
                    byId.size(), frozenBySeries.size(), rejected);
        } else {
            Tcclib.LOGGER.info("变体定义已装载：{} 条，{} 个系列，0 条被拒绝",
                    byId.size(), frozenBySeries.size());
        }
    }

    // ------------------------------------------------------------------ 实例查询

    /** 本源内的单条查询（不做跨源合并）。 */
    @Nullable
    public VariantDefinition find(ResourceLocation id) {
        return this.variantsById.get(id);
    }

    /** 本源内的单条查询，变体 id 为字符串形态（带冒号或不带都行，裸路径按 {@code minecraft:} 解析——本方法不做跨源匹配）。 */
    @Nullable
    public VariantDefinition find(String variantId) {
        ResourceLocation id = ResourceLocation.tryParse(variantId);
        return id == null ? null : this.variantsById.get(id);
    }

    /** 本源内全部变体（不可变、按 id 排序）。 */
    public Map<ResourceLocation, VariantDefinition> variants() {
        return this.variantsById;
    }

    /** 本源内某系列的变体（不可变、按 id 排序；无此系列返回空列表）。 */
    public List<VariantDefinition> series(String series) {
        return this.variantsBySeries.getOrDefault(series, List.of());
    }

    // ------------------------------------------------------------------ 静态查询（跨源合并）

    /**
     * 按变体 id 查询。
     *
     * <p>带命名空间（{@code "tcc:zhuhuo_3"}）时精确查找；不带命名空间（{@code "zhuhuo_3"}）时
     * 在所有源里按 path 匹配——命中唯一才返回，多义时 warn 并返回 {@code null}
     * （因为 {@code ResourceLocation.tryParse("zhuhuo_3")} 会把它当成 {@code minecraft:zhuhuo_3}，
     * 静默错配比返回 null 更糟）。</p>
     */
    @Nullable
    public static VariantDefinition get(@Nullable String variantId) {
        if (variantId == null) {
            return null;
        }
        String trimmed = variantId.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.indexOf(':') >= 0) {
            ResourceLocation id = ResourceLocation.tryParse(trimmed);
            return id == null ? null : get(id);
        }
        VariantDefinition match = null;
        for (VariantDatapackSource source : SOURCES) {
            for (VariantDefinition definition : source.variantsById.values()) {
                if (!definition.id().getPath().equals(trimmed)) {
                    continue;
                }
                if (match != null && !match.id().equals(definition.id())) {
                    Tcclib.LOGGER.warn("变体 id '{}' 有多个命名空间下的同名定义（{} 与 {}），请写全 id",
                            trimmed, match.id(), definition.id());
                    return null;
                }
                match = definition;
            }
        }
        return match;
    }

    /** 按变体 id 查询（精确匹配）。 */
    @Nullable
    public static VariantDefinition get(@Nullable ResourceLocation variantId) {
        if (variantId == null) {
            return null;
        }
        for (VariantDatapackSource source : SOURCES) {
            VariantDefinition definition = source.variantsById.get(variantId);
            if (definition != null) {
                return definition;
            }
        }
        return null;
    }

    /** 全部变体（跨源合并，不可变，按 id 排序）。 */
    public static Map<ResourceLocation, VariantDefinition> all() {
        Map<ResourceLocation, VariantDefinition> merged = new TreeMap<>();
        for (VariantDatapackSource source : SOURCES) {
            merged.putAll(source.variantsById);
        }
        return Collections.unmodifiableMap(merged);
    }

    /** 某系列的全部变体（跨源合并，不可变，按 id 排序；无此系列返回空列表）。 */
    public static List<VariantDefinition> bySeries(@Nullable String series) {
        if (series == null || series.isEmpty()) {
            return List.of();
        }
        Map<ResourceLocation, VariantDefinition> merged = new TreeMap<>();
        for (VariantDatapackSource source : SOURCES) {
            for (VariantDefinition definition : source.variantsBySeries.getOrDefault(series, List.of())) {
                merged.put(definition.id(), definition);
            }
        }
        return List.copyOf(merged.values());
    }
}
