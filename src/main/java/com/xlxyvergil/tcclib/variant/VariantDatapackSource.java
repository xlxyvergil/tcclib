package com.xlxyvergil.tcclib.variant;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.xlxyvergil.tcclib.Tcclib;
import com.xlxyvergil.tcclib.util.CurioEffectRefresher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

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
     * 本源的原始 JSON：id → 文件内容（只收解析成功的条目）。
     *
     * <p>同步包发的是<b>文件原文</b>而不是解析后的字段：变体定义可以是内容模组的子类
     * （例如 xlvb 带 {@code tier} 的 {@code XlBoundVariantDefinition}），库内解析再序列化会丢掉私有字段。
     * 客户端拿到原文后用同一个 {@link #definitionFactory} 重建，一条都不丢。</p>
     */
    private volatile Map<ResourceLocation, JsonObject> rawById = Collections.emptyMap();

    /**
     * 客户端覆盖层：服务端下发的变体（id → 定义）。
     *
     * <p>只存在于物理客户端；专用服务器上恒为空。多人联机时客户端<b>不会</b>触发
     * {@link AddReloadListenerEvent}，所以本类自己的 {@code variantsById} 在客户端是空的——
     * 这张覆盖层是变体能否被 {@link #get(ResourceLocation)} / {@link #all()} / {@link #bySeries(String)}
     * 命中的唯一来源。</p>
     *
     * <p><b>线程模型：</b>写端（客户端主线程，见 {@code VariantSyncClient}）在
     * {@link #SYNCED_LOCK} 内整体替换引用；读端（渲染线程上的模型谓词、tooltip）直接读 volatile 引用，
     * 不加锁，也不会读到「换了一半」的表。</p>
     */
    private static volatile Map<ResourceLocation, VariantDefinition> syncedById = Collections.emptyMap();

    /** 覆盖层的写锁；只保护写入，不参与读取。 */
    private static final Object SYNCED_LOCK = new Object();

    /**
     * 覆盖层的总条数上限（防御畸形包：逐包合并时不能让客户端无限分配）。
     *
     * <p>74 条变体留了约 900 倍余量；正常内容模组永远碰不到。</p>
     */
    private static final int MAX_SYNCED_ENTRIES = 65536;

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
        // 原始 JSON 与 byId 同步收集：只保留解析成功的条目，同步包绝不下发服务端自己都拒收的定义
        Map<ResourceLocation, JsonObject> byRawJson = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> entry : new TreeMap<>(objects).entrySet()) {
            ResourceLocation id = entry.getKey();
            try {
                JsonElement element = entry.getValue();
                if (element == null || !element.isJsonObject()) {
                    Tcclib.LOGGER.warn("变体定义 {} 不是 JSON 对象，已跳过", id);
                    continue;
                }
                VariantDefinition definition = parseDefinition(id, element.getAsJsonObject());
                if (definition == null) {
                    // fromJson 内部已记 warn，这里不重复刷日志
                    continue;
                }
                byRawJson.put(id, element.getAsJsonObject());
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
        this.rawById = Collections.unmodifiableMap(byRawJson);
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

        // ---- 重载后刷新在线实体 ----
        // 重载会整体替换变体定义，其中的 attributes 可能变化；已经写在实体上的修饰符是"上一次定义"的产物，
        // 不主动刷新就会留下与当前定义不符的旧修饰符，一直拖到下次装备变化或切枪才收敛。
        // 因此这里在定义表替换完成之后，对所有在线玩家做一次全量重建。
        // 只在服务端执行：客户端没有这个生命周期服务端（getCurrentServer() 为 null），且客户端本类不挂数据源。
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

    // ------------------------------------------------------------------ 服务端快照 / 客户端覆盖层

    /**
     * 某命名空间下全部变体的<b>原始 JSON</b>（按 id 排序，不可变）。
     *
     * <p>同步包要发的是文件原文而不是解析后的字段，所以这里回的是 {@link #rawById}。
     * 只收 {@code id.getNamespace()} 与参数相同的条目——命名空间是「这数据归谁」的声明，
     * 内容模组只该发自己的那份，库不替任何模组扩大范围。</p>
     *
     * @param namespace 命名空间（如 {@code xlvergilbaubles}）；{@code null} / 空返回空表
     */
    public static Map<ResourceLocation, JsonObject> rawSnapshot(@Nullable String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<ResourceLocation, JsonObject> snapshot = new TreeMap<>();
        for (VariantDatapackSource source : SOURCES) {
            for (Map.Entry<ResourceLocation, JsonObject> entry : source.rawById.entrySet()) {
                if (namespace.equals(entry.getKey().getNamespace())) {
                    snapshot.put(entry.getKey(), entry.getValue());
                }
            }
        }
        return Collections.unmodifiableMap(snapshot);
    }

    /**
     * 用装载工厂解析一份变体 JSON。
     *
     * <p>服务端沿用 {@code apply} 的路径，客户端重建同步包时也走这里——两端同一个
     * {@link #definitionFactory}，子类（如 xlvb 带 {@code tier} 的定义）在客户端才不会退化成基类。</p>
     *
     * @return 解析结果；失败或工厂抛异常时返回 {@code null}，绝不抛出
     */
    @Nullable
    public static VariantDefinition parseDefinition(@Nullable ResourceLocation id, @Nullable JsonObject json) {
        if (id == null || json == null) {
            return null;
        }
        try {
            return definitionFactory.create(id, json);
        } catch (RuntimeException exception) {
            Tcclib.LOGGER.warn("变体定义 {} 解析时发生异常，已跳过：{}", id, exception.toString());
            return null;
        }
    }

    /**
     * 把某个命名空间的一批定义并入客户端覆盖层：
     * <b>同 id 覆盖、同命名空间的旧条目先清掉、其它命名空间原样保留</b>。
     *
     * <p>为什么不是整表替换：多个内容模组各发各的，整表替换会让后发的把先发的抹掉。
     * 为什么同命名空间要「先清后并」：重新下发时已经删除的变体不能残留成幽灵定义。</p>
     *
     * @return 合并后该命名空间在覆盖层里的条数（日志用，0 也是合法结果）
     */
    public static int mergeSynced(@Nullable String namespace, @Nullable Map<ResourceLocation, VariantDefinition> definitions) {
        if (namespace == null || namespace.isEmpty() || definitions == null) {
            return syncedCount(namespace);
        }
        synchronized (SYNCED_LOCK) {
            Map<ResourceLocation, VariantDefinition> merged = new TreeMap<>();
            for (Map.Entry<ResourceLocation, VariantDefinition> entry : syncedById.entrySet()) {
                if (!namespace.equals(entry.getKey().getNamespace())) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
            for (Map.Entry<ResourceLocation, VariantDefinition> entry : definitions.entrySet()) {
                // 只收本命名空间的条目：单个包被伪造也不能往里塞别人的变体
                if (namespace.equals(entry.getKey().getNamespace())) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
            if (merged.size() > MAX_SYNCED_ENTRIES) {
                Tcclib.LOGGER.warn("客户端变体覆盖层将超过 {} 条上限，拒绝本次合并（namespace={}）",
                        MAX_SYNCED_ENTRIES, namespace);
                return syncedCount(namespace);
            }
            syncedById = Collections.unmodifiableMap(merged);
        }
        return syncedCount(namespace);
    }

    /** 某个命名空间当前在覆盖层里的条数；{@code null} / 空返回 0。 */
    public static int syncedCount(@Nullable String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (ResourceLocation id : syncedById.keySet()) {
            if (namespace.equals(id.getNamespace())) {
                count++;
            }
        }
        return count;
    }

    /** 清掉某个命名空间的覆盖层（重新下发前复位）；其它命名空间不受影响。 */
    public static void clearSyncedNamespace(@Nullable String namespace) {
        if (namespace == null || namespace.isEmpty()) {
            return;
        }
        synchronized (SYNCED_LOCK) {
            Map<ResourceLocation, VariantDefinition> kept = new TreeMap<>();
            for (Map.Entry<ResourceLocation, VariantDefinition> entry : syncedById.entrySet()) {
                if (!namespace.equals(entry.getKey().getNamespace())) {
                    kept.put(entry.getKey(), entry.getValue());
                }
            }
            syncedById = Collections.unmodifiableMap(kept);
        }
    }

    /** 清空整张覆盖层；客户端断开连接时调用（换服后旧服的定义不能带进新服）。 */
    public static void clearSynced() {
        synchronized (SYNCED_LOCK) {
            syncedById = Collections.emptyMap();
        }
    }

    /** 覆盖层当前内容的只读快照（日志与测试用；生产读取请走 {@link #get} / {@link #all}）。 */
    public static Map<ResourceLocation, VariantDefinition> synced() {
        return syncedById;
    }

    // ------------------------------------------------------------------ 静态查询（跨源合并）

    /**
     * 按变体 id 查询。
     *
     * <p>带命名空间（{@code "tcc:zhuhuo_3"}）时精确查找；不带命名空间（{@code "zhuhuo_3"}）时
     * 在所有源里按 path 匹配——命中唯一才返回，多义时 warn 并返回 {@code null}
     * （因为 {@code ResourceLocation.tryParse("zhuhuo_3")} 会把它当成 {@code minecraft:zhuhuo_3}，
     * 静默错配比返回 null 更糟）。</p>
     *
     * <p>客户端覆盖层（服务端下发的定义）与本地数据源一起参与匹配。</p>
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

    /** 无命名空间 id 的候选收集：本地数据源 + 客户端覆盖层。 */
    private static List<VariantDefinition> collectByPath(String path) {
        List<VariantDefinition> matches = new ArrayList<>(2);
        for (VariantDatapackSource source : SOURCES) {
            for (VariantDefinition definition : source.variantsById.values()) {
                if (definition.id().getPath().equals(path)) {
                    matches.add(definition);
                }
            }
        }
        for (VariantDefinition definition : syncedById.values()) {
            if (definition.id().getPath().equals(path)) {
                matches.add(definition);
            }
        }
        return matches;
    }

    /** 按变体 id 查询（精确匹配）。服务端下发的定义优先于本地资源里的同 id 定义。 */
    @Nullable
    public static VariantDefinition get(@Nullable ResourceLocation variantId) {
        if (variantId == null) {
            return null;
        }
        VariantDefinition synced = syncedById.get(variantId);
        if (synced != null) {
            return synced;
        }
        for (VariantDatapackSource source : SOURCES) {
            VariantDefinition definition = source.variantsById.get(variantId);
            if (definition != null) {
                return definition;
            }
        }
        return null;
    }

    /** 全部变体（跨源合并 + 客户端覆盖层，不可变，按 id 排序）。 */
    public static Map<ResourceLocation, VariantDefinition> all() {
        Map<ResourceLocation, VariantDefinition> merged = new TreeMap<>();
        for (VariantDatapackSource source : SOURCES) {
            merged.putAll(source.variantsById);
        }
        // 覆盖层放最后：同 id 时以服务端下发的为准
        merged.putAll(syncedById);
        return Collections.unmodifiableMap(merged);
    }

    /** 某系列的全部变体（跨源合并 + 客户端覆盖层，不可变，按 id 排序；无此系列返回空列表）。 */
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
        for (VariantDefinition definition : syncedById.values()) {
            if (definition.series().equals(series)) {
                merged.put(definition.id(), definition);
            }
        }
        return List.copyOf(merged.values());
    }
}
