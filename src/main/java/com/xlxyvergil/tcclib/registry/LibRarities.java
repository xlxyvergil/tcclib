package com.xlxyvergil.tcclib.registry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;

/**
 * 本库提供的自定义稀有度，以及稀有度「整行渲染」能力。
 *
 * <p>两个要点：</p>
 * <ol>
 *   <li>{@link Rarity#create(String, ChatFormatting)} 的参数是 ASM 扩展枚举的常量名，
 *       Rarity 本体没有 id；同一个名字<b>只允许 create 一次</b>，重复 create 会产生两个
 *       互不相等的对象。全工程只在 {@link LibRarities} 里 create，下游比较只用常量或常量名，
 *       禁止 {@code ==} 与另一个 create 出来的实例比较。</li>
 *   <li>稀有度显示<b>不走</b> {@code Rarity#getDescriptionId()}（ASM 扩展项的 key 是
 *       {@code minecraft:tcclib_rift}，渲染出来的不是人话）。本库的做法是把<b>一整行文本</b>
 *       放进语言文件，例如 {@code tcclib.tooltip.rarity.rift = "§7Rarity: §dRiven"}，
 *       显示时整行取出。这样每种语言都能自由排版（中英顺序、冒号全半角都不同），
 *       也不会因为拼接产生两段不同颜色的文字。</li>
 * </ol>
 *
 * <p>语言键规则：默认 {@code tooltip.<namespace>.rarity.<path>}（例如 {@code tooltip.tcclib.rarity.rift}）。
 * 内容模组已经有自己的键时，用 {@link #bindLine(ResourceLocation, String)} 直接复用，不必搬家。
 * <b>缺键时 {@link #line(ResourceLocation)} 返回空组件，绝不把原始键名印到 tooltip 上。</b></p>
 */
public final class LibRarities {

    /** 本库 modid，用于拼默认语言键。 */
    public static final String MODID = "tcclib";

    /** 语言键统一前缀。 */
    public static final String LANG_PREFIX = "tooltip.";

    /** 语言键中稀有度段。 */
    public static final String LANG_RARITY = ".rarity.";

    /** 原版四档稀有度的 id（namespace 用 minecraft）。 */
    public static final ResourceLocation COMMON_ID = new ResourceLocation("minecraft", "common");
    public static final ResourceLocation UNCOMMON_ID = new ResourceLocation("minecraft", "uncommon");
    public static final ResourceLocation RARE_ID = new ResourceLocation("minecraft", "rare");
    public static final ResourceLocation EPIC_ID = new ResourceLocation("minecraft", "epic");

    private static final Map<ResourceLocation, Entry> REGISTRY = new LinkedHashMap<>();

    private static boolean vanillaDefaultsDeclared;

    /** 裂隙（紫色）稀有度 id。 */
    public static final ResourceLocation RIFT_ID = new ResourceLocation(MODID, "rift");

    /** 裂隙·传承（青色，旧版词条沿用）稀有度 id。 */
    public static final ResourceLocation RIFT_LEGACY_ID = new ResourceLocation(MODID, "rift_legacy");

    /** 裂隙（紫色）。 */
    public static final Rarity RIFT = Rarity.create("tcclib_rift", ChatFormatting.LIGHT_PURPLE);

    /**
     * 裂隙·传承（<b>青色</b>，旧版词条沿用）。
     *
     * <p>颜色必须是 {@code AQUA}：旧工程 {@code tcc_rift_legacy} 用的就是 AQUA，而星辉档
     * （{@code kikaku_ichijin}）是唯一使用它的物品，改成 LIGHT_PURPLE 会让它和裂罅同色，
     * 玩家分不出「星辉」与「裂罅」两档。</p>
     */
    public static final Rarity RIFT_LEGACY = Rarity.create("tcclib_rift_legacy", ChatFormatting.AQUA);

    static {
        // 常量创建后立刻登记，保证 line() 在 declare() 之前也能工作。
        declare(RIFT_ID, RIFT);
        declare(RIFT_LEGACY_ID, RIFT_LEGACY);
        // 原版四档必须在类初始化时就登记好：数据包里写的是 minecraft:common/uncommon/rare/epic，
        // 缺了它们 {@link #get} 恒返回 null，{@code CurioVariantItem#getRarity} 会静默回落成
        // {@code Properties} 的默认值（COMMON）——表现就是同一宿主的两个变体稀有度同色。
        // 曾经只在 xlvb 主类里调 declare()，tcc 漏了这一步，tcc 的 57 个宿主全部退化成同样颜色。
        // 放在这里之后，下游不必记得调用（{@link #declare()} 保留为幂等入口，调用无副作用）。
        registerVanillaDefaults();
    }

    private LibRarities() {}

    // ------------------------------------------------------------------ 登记

    /**
     * 幂等入口：让下游显式「声明」本库稀有度，保证类初始化在客户端工具链里已经跑过。
     * 同时补登记原版四档默认行。调用任意次都安全。
     */
    public static synchronized void declare() {
        registerVanillaDefaults();
    }

    /**
     * 登记一个「已存在」的稀有度（幂等：同 id 重复登记只保留首次结果，返回已登记的那个）。
     *
     * @param id     稀有度 id，用于取行文本与下游引用
     * @param rarity 由 {@link Rarity#create} 创建且全工程唯一的实例
     * @return 实际生效的稀有度
     */
    public static synchronized Rarity declare(ResourceLocation id, Rarity rarity) {
        Entry existing = REGISTRY.get(id);
        if (existing != null) {
            return existing.rarity();
        }
        REGISTRY.put(id, new Entry(rarity, null));
        return rarity;
    }

    /**
     * 创建并登记一个自定义稀有度。
     *
     * <p><b>同一个 {@code asmName} 只允许调用一次</b>（重复 create 会得到不相等的对象）。
     * 本方法按 id 幂等：id 已登记时直接返回旧值，不会重复 create。</p>
     *
     * @param id      稀有度 id
     * @param asmName 扩展枚举常量名，建议 {@code <modid>_<path>}
     * @param color   渲染颜色
     */
    public static synchronized Rarity declare(ResourceLocation id, String asmName, ChatFormatting color) {
        Entry existing = REGISTRY.get(id);
        if (existing != null) {
            return existing.rarity();
        }
        Rarity created = Rarity.create(asmName, color);
        REGISTRY.put(id, new Entry(created, null));
        return created;
    }

    /** 该 id 是否已登记。 */
    public static synchronized boolean isDeclared(ResourceLocation id) {
        return REGISTRY.containsKey(id);
    }

    /** 取已登记的稀有度；未登记返回 {@code null}。 */
    @Nullable
    public static synchronized Rarity get(ResourceLocation id) {
        Entry entry = REGISTRY.get(id);
        return entry == null ? null : entry.rarity();
    }

    /** 全部已登记 id（不可变视图，按登记顺序）。 */
    public static synchronized List<ResourceLocation> declaredIds() {
        return Collections.unmodifiableList(new ArrayList<>(REGISTRY.keySet()));
    }

    // ------------------------------------------------------------- 原版默认行

    /**
     * 登记原版四档（common / uncommon / rare / epic）的默认整行文本。
     *
     * <p>语言键为 {@code tooltip.minecraft.rarity.<path>}，本库随包自带中英两份。
     * 内容模组若已有自己的一套键（例如历史遗留的 {@code tcc.tooltip.rarity.common}），
     * 用 {@link #bindLine(ResourceLocation, String)} 覆盖即可。幂等。</p>
     */
    public static synchronized void registerVanillaDefaults() {
        if (vanillaDefaultsDeclared) {
            return;
        }
        vanillaDefaultsDeclared = true;
        declare(COMMON_ID, Rarity.COMMON);
        declare(UNCOMMON_ID, Rarity.UNCOMMON);
        declare(RARE_ID, Rarity.RARE);
        declare(EPIC_ID, Rarity.EPIC);
    }

    // ----------------------------------------------------------------- 行文本

    /**
     * 该稀有度的默认语言键：{@code tooltip.<namespace>.rarity.<path>}。
     * 注意这只算「默认值」，实际以 {@link #getLineKey(ResourceLocation)} 为准（可能被 bindLine 覆盖）。
     */
    public static String defaultLineKey(ResourceLocation id) {
        return LANG_PREFIX + id.getNamespace() + LANG_RARITY + id.getPath();
    }

    /** 语言键：优先返回 {@link #bindLine} 绑定的，否则返回默认键。 */
    public static synchronized String lineKey(ResourceLocation id) {
        Entry entry = REGISTRY.get(id);
        if (entry != null && entry.lineKey() != null) {
            return entry.lineKey();
        }
        return defaultLineKey(id);
    }

    /** 已登记且能取到行文本时返回其语言键；未登记返回 {@code null}（不抛异常）。 */
    @Nullable
    public static synchronized String getLineKey(ResourceLocation id) {
        if (!REGISTRY.containsKey(id)) {
            return null;
        }
        return lineKey(id);
    }

    /**
     * 取整行文本。
     *
     * <p>未登记、或语言文件里没有该键时返回 {@link Component#empty()}，
     * 这样调用方可以无脑 append，不需要自己判空。</p>
     */
    public static Component line(ResourceLocation id) {
        String key = getLineKey(id);
        if (key == null || !net.minecraft.locale.Language.getInstance().has(key)) {
            return Component.empty();
        }
        return Component.translatable(key);
    }

    /**
     * 取整行文本，供 tooltip 列表直接 {@code addAll}。
     * 取不到时返回<b>空列表</b>（不是含空组件的列表），避免 tooltip 里多出空行。
     */
    public static List<Component> lines(ResourceLocation id) {
        Component line = line(id);
        if (line.getString().isEmpty()) {
            return List.of();
        }
        return List.of(line);
    }

    /**
     * 让内容模组把自己的语言键绑到这个稀有度上（例如复用已有的 {@code tcc.tooltip.rarity.rift}）。
     * 键不存在时 {@link #line(ResourceLocation)} 依旧安全回落成空组件。
     *
     * @param id            稀有度 id（未登记会先补一张只有键、没有 Rarity 的登记项，{@link #get} 仍返回 null）
     * @param existingLangKey 内容模组现成的语言键
     */
    public static synchronized void bindLine(ResourceLocation id, String existingLangKey) {
        Entry entry = REGISTRY.get(id);
        if (entry == null) {
            REGISTRY.put(id, new Entry(null, existingLangKey));
            return;
        }
        REGISTRY.put(id, new Entry(entry.rarity(), existingLangKey));
    }

    /** 登记项。runtime 为 null 表示「只登记了行文本、没有 Rarity 实例」。 */
    private record Entry(Rarity rarity, @Nullable String lineKey) {}
}
