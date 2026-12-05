package com.xlxyvergil.tcclib.variant;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.util.CurioEffectRefresher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.fml.loading.FMLEnvironment;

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
 * NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -&gt; VariantDatapackSource.onAddReloadListener(e));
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

    // 静态初始化顺序：SOURCES 必须先于 INSTANCE 完成初始化，register(INSTANCE) 才不是在写 null
    static {
        INSTANCE = register(new VariantDatapackSource(DEFAULT_DIRECTORY));
    }

    /** 本源的变体：id → 定义。 */
    private volatile Map<ResourceLocation, VariantDefinition> variantsById = Collections.emptyMap();

    /** 本源的变体：系列 key → 定义列表（按 id 排序）。 */
    private volatile Map<String, List<VariantDefinition>> variantsBySeries = Collections.emptyMap();

    /**
     * 本源的原始 JSON：id → 文件内容。
     *
     * <p>库只保留原文，<b>不解析内容模组的私有字段</b>。需要读私有字段的模组自己从
     * {@link #rawJson(ResourceLocation)} 取值并自行校验、自行记日志（xlvb 的 {@code tier} 就是这样读的）。
     * 这样公共类型上永远不会出现某一家独有的概念，也不存在"谁先登记谁说了算"的全局钩子。</p>
     */
    private volatile Map<ResourceLocation, JsonObject> rawById = Collections.emptyMap();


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
     * <b>必须由 {@code NeoForge.EVENT_BUS} 触发</b>（见类注释）。
     */
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        for (VariantDatapackSource source : SOURCES) {
            event.addListener(source);
        }
    }

    /**
     * 已登记源的只读快照。
     *
     * <p><b>1.21.1 起客户端不再用本方法注册 {@code RegisterClientReloadListenersEvent}</b>：
     * 客户端读不到服务端数据包里的 {@code curio_variants}，注册只会在客户端凭空覆盖成空表
     * （PLAN §4 P0-1）。客户端的数据改由服务端经 {@link SyncVariantDefinitionsS2CPacket}
     * 下发、{@link #applySnapshot(Map, String)} 落表；本方法保留给需要自行挂载的调用方。</p>
     *
     * @return 不可变快照；调用方只读
     */
    public static List<VariantDatapackSource> sources() {
        return List.copyOf(SOURCES);
    }

    // ------------------------------------------------------------------ 加载

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        // 数据包路径：服务端线程，重建后要刷新在线玩家的饰品修饰符
        rebuild(objects, "datapack", true);
    }

    /**
     * 用一份"id → 原始 JSON 文本"的快照重建定义表（网络同步路径，PLAN §5）。
     *
     * <p>逐条 {@code JsonParser.parseString}，单条失败只 warn 跳过，绝不抛出——
     * 这里的调用发生在客户端主线程的网络处理里，抛异常会把整条连接打挂。</p>
     *
     * @param rawById 服务端下发的原始文本
     * @return 落表后本源的变体条数
     */
    public int applySnapshot(Map<ResourceLocation, String> rawById) {
        return applySnapshot(rawById, "network");
    }

    /**
     * 带来源标记的 {@link #applySnapshot(Map)}（日志里区分 {@code datapack} / {@code network}）。
     *
     * @param rawById 服务端下发的原始文本
     * @param source  数据来源标记，仅用于日志
     * @return 落表后本源的变体条数
     */
    public int applySnapshot(Map<ResourceLocation, String> rawById, String source) {
        if (rawById == null || rawById.isEmpty()) {
            Tcclib.LOGGER.warn("变体定义同步快照为空，已忽略（数据源：{}）", source);
            return this.variantsById.size();
        }
        Map<ResourceLocation, JsonElement> objects = new LinkedHashMap<>(Math.max(4, rawById.size()));
        for (Map.Entry<ResourceLocation, String> entry : rawById.entrySet()) {
            ResourceLocation id = entry.getKey();
            String text = entry.getValue();
            if (id == null || text == null) {
                continue;
            }
            try {
                JsonElement element = JsonParser.parseString(text);
                if (element == null || !element.isJsonObject()) {
                    Tcclib.LOGGER.warn("同步的变体定义 {} 不是 JSON 对象，已跳过", id);
                    continue;
                }
                objects.put(id, element);
            } catch (RuntimeException exception) {
                Tcclib.LOGGER.warn("同步的变体定义 {} 解析失败，已跳过：{}", id, exception.toString());
            }
        }
        rebuild(objects, source, false);
        return this.variantsById.size();
    }

    /**
     * 清空本源已装载的数据。
     *
     * <p>客户端在 {@code ClientPlayerNetworkEvent.LoggingOut} 时调用（PLAN §4 N2）：断开后
     * 上一台服务器的定义不能残留到下一次进入别的服务器。</p>
     */
    public void clear() {
        this.variantsById = Collections.emptyMap();
        this.variantsBySeries = Collections.emptyMap();
        this.rawById = Collections.emptyMap();
        Tcclib.LOGGER.debug("变体定义表已清空");
    }

    /**
     * 全部已登记源的原始 JSON 快照（跨源合并，id → 原文），供服务端经
     * {@code SyncVariantDefinitionsS2CPacket} 下发。
     *
     * @return 不可变快照（按 id 排序）；未装载任何定义时返回空表（调用方<b>不得</b>把空表发出去）
     */
    public static Map<ResourceLocation, String> allRawJson() {
        Map<ResourceLocation, String> rawJsonById = new TreeMap<>();
        for (VariantDatapackSource source : SOURCES) {
            for (Map.Entry<ResourceLocation, JsonObject> entry : source.rawById.entrySet()) {
                rawJsonById.put(entry.getKey(), entry.getValue().toString());
            }
        }
        return Collections.unmodifiableMap(rawJsonById);
    }

    /**
     * 用已解析的定义表重建索引（数据包重载与网络同步共用）。
     *
     * @param objects        id → 已解析的 JSON
     * @param source         数据来源标记，仅用于日志
     * @param refreshPlayers 重建后是否刷新在线玩家的饰品修饰符；只有<b>服务端数据包重载</b>该为
     *                       {@code true}。网络同步路径在客户端主线程执行，绝不能跨线程去动服务端
     *                       玩家（单人时客户端与服务端同 JVM，getCurrentServer() 非 null）。
     */
    private void rebuild(@Nullable Map<ResourceLocation, JsonElement> objects, String source, boolean refreshPlayers) {
        if (objects == null) {
            Tcclib.LOGGER.warn("变体定义重建收到空表，已忽略（数据源：{}）", source);
            return;
        }
        // TreeMap 保证按 id 排序，日志与 bySeries 的顺序在多次重载间稳定
        Map<ResourceLocation, VariantDefinition> byId = new LinkedHashMap<>();
        Map<ResourceLocation, JsonObject> raw = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : new TreeMap<>(objects).entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                JsonElement element = entry.getValue();
                if (element == null || !element.isJsonObject()) {
                    Tcclib.LOGGER.warn("变体定义 {} 不是 JSON 对象，已跳过", id);
                    continue;
                }
                VariantDefinition definition = VariantDefinition.fromJson(id, element);
                if (definition == null) {
                    // fromJson 内部已记 warn，这里不重复刷日志
                    continue;
                }
                // 原文一起留着：内容模组的私有字段由它自己从这里取，库不参与解读
                raw.put(id, element.getAsJsonObject());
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

        // 空表保护（PLAN §4 P0-3）：客户端一侧永远读不到服务端数据包，若不加保护，一次无关的
        // 资源重载就会把网络同步来的非空表覆盖成空。
        // 1.21.1 差异（需复核）：1.20.1 版只用 ServerLifecycleHooks.getCurrentServer() == null 判定
        // "这是客户端"，但在单人（集成服务器）里客户端与服务端同 JVM，getCurrentServer() 非 null，
        // 该判定失效——所以这里显式加上 Dist.CLIENT。服务端自己的真实重载允许把表刷空。
        if (byId.isEmpty() && !this.variantsById.isEmpty()
                && (FMLEnvironment.dist.isClient() || ServerLifecycleHooks.getCurrentServer() == null)) {
            Tcclib.LOGGER.warn("变体定义本次解析为 0 条，保留已有 {} 条（数据源：{}）",
                    this.variantsById.size(), source);
            return;
        }

        this.variantsById = Collections.unmodifiableMap(byId);
        this.variantsBySeries = Collections.unmodifiableMap(frozenBySeries);
        this.rawById = Collections.unmodifiableMap(raw);
        // 必填字段改为强制后，rejected 必须能被一眼看到：有拒绝就升级为 warn，避免"变体莫名消失"却查不到原因
        int rejected = objects.size() - byId.size();
        if (rejected > 0) {
            Tcclib.LOGGER.warn("变体定义已装载：{} 条，{} 个系列；<{} 条被拒绝>（数据源：{}；原因见上方 warn；"
                    + "数据包是我们自己的，出现拒绝说明该文件缺必填字段）",
                    byId.size(), frozenBySeries.size(), rejected, source);
        } else if (!byId.isEmpty()) {
            Tcclib.LOGGER.info("变体定义已装载：{} 条，{} 个系列，0 条被拒绝（数据源：{}）",
                    byId.size(), frozenBySeries.size(), source);
        } else {
            // 0 条且 0 拒绝属于常态（客户端本地没有 curio_variants，服务端也可能没装内容模组），
            // 降为 debug，免得每次进服都刷一行 info（PLAN §6.2 只要求记录"已装载 N 条"）
            Tcclib.LOGGER.debug("变体定义表为空（数据源：{}）", source);
        }

        // ---- 重载后刷新在线实体 ----
        // 重载会整体替换变体定义，其中的 attributes 可能变化；已经写在实体上的修饰符是"上一次定义"的产物，
        // 不主动刷新就会留下与当前定义不符的旧修饰符，一直拖到下次装备变化或切枪才收敛。
        // 因此这里在定义表替换完成之后，对所有在线玩家做一次全量重建。
        // 只在服务端数据包重载时做：网络同步路径（refreshPlayers=false）在客户端主线程执行，
        // 单人时 getCurrentServer() 非 null，跨线程刷服务端玩家会破坏线程约束。
        if (!refreshPlayers) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        try {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                CurioEffectRefresher.refreshAll(player);
            }
        } catch (Throwable throwable) {
            // 单个饰品出问题绝不能让整次数据包重载失败：记 warn 后放弃本轮剩余玩家，
            // 重载本身已经成功（定义表已替换），下次装备变化/切枪仍会各自刷新。
            Tcclib.LOGGER.warn("数据包重载后刷新在线玩家饰品效果失败，已跳过剩余玩家：{}", throwable.toString());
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

    // ------------------------------------------------------------------ 原始 JSON

    /**
     * 某个变体文件的原始 JSON，供内容模组读自己的私有字段。
     *
     * <p>跨源查询（与 {@link #get(String)} 同一套多源合并规则）。返回的对象是重载时留下的原文，
     * 调用方<b>只读</b>，不要修改。</p>
     *
     * <p>私有字段的校验、拒绝、告警都由读它的模组负责：库只管公共字段，
     * 不认得 {@code tier} 之类的概念，也不替任何一个命名空间挂解析钩子。</p>
     *
     * @return 定义不存在、或那次解析已被公共字段校验拒绝时返回 {@code null}
     */
    @Nullable
    public static JsonObject rawJson(@Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        for (VariantDatapackSource source : SOURCES) {
            JsonObject json = source.rawById.get(id);
            if (json != null) {
                return json;
            }
        }
        return null;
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
        List<VariantDefinition> matches = collectByPath(trimmed);
        if (matches.isEmpty()) {
            return null;
        }
        VariantDefinition first = matches.get(0);
        for (int index = 1; index < matches.size(); index++) {
            VariantDefinition other = matches.get(index);
            if (!first.id().equals(other.id())) {
                Tcclib.LOGGER.warn("变体 id '{}' 有多个命名空间下的同名定义（{} 与 {}），请写全 id",
                        trimmed, first.id(), other.id());
                return null;
            }
        }
        return first;
    }

    /** 无命名空间 id 的候选收集：遍历所有已登记数据源。 */
    private static List<VariantDefinition> collectByPath(String path) {
        List<VariantDefinition> matches = new ArrayList<>(2);
        for (VariantDatapackSource source : SOURCES) {
            for (VariantDefinition definition : source.variantsById.values()) {
                if (definition.id().getPath().equals(path)) {
                    matches.add(definition);
                }
            }
        }
        return matches;
    }

    /** 按变体 id 查询（精确匹配，跨所有已登记数据源）。 */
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
