package com.xlxyvergil.xlvlib.registry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ItemStack;
import com.xlxyvergil.xlvlib.variant.plain.ItemVariantDefinition;
import com.xlxyvergil.xlvlib.modding.ModCardItem;
import com.xlxyvergil.xlvlib.weapon.api.WeaponModItem;

/**
 * 本库提供的自定义稀有度，以及稀有度「整行渲染」能力（1.21.1 / NeoForge 版）。
 *
 * <p>与 1.20.1 版的三处机制差异（接口形状保持一致，实现按 NeoForge 枚举扩展重写）：</p>
 * <ol>
 *   <li>1.21.1 的 {@link Rarity} 是<b>枚举</b>，没有 {@code Rarity.create(String, ChatFormatting)}
 *       （那是 1.20.1 时代 NeoForge 提供的扩展 API）。新增档位只能走
 *       {@code META-INF/enumextensions.json} 声明的枚举扩展：FML 在 {@code Rarity} 类初始化时
 *       用 {@link net.neoforged.fml.common.asm.enumextension.EnumProxy} 里登记的构造参数造出常量，
 *       再回填到 proxy 上。</li>
 *   <li>因此本类不再提供「创建并登记」的 {@code declare(id, asmName, color)} 重载——
 *       1.21.1 的扩展项必须在启动前由 JSON 声明，运行期无法新增。需要新档位时：在
 *       {@link LibRarityProxies} 里加一个 {@code *_PROXY} 字段，并在 {@code enumextensions.json}
 *       里加一条同名声明，两边的<b>构造参数必须逐位对应</b>，否则启动即崩（{@code Enum not extended}）。</li>
 *   <li>代理字段放在 {@link LibRarityProxies}（被 Rarity 的 {@code <clinit>} 读取），
 *       取值放在本类（它的 {@code <clinit>} 会先强制触发 Rarity 初始化）。
 *       这样 {@link #RIFT} / {@link #RIFT_LEGACY} 才可能是真正的 {@code final} 常量，
 *       而不是被永久缓存的 {@code null}。</li>
 * </ol>
 *
 * <p>稀有度显示<b>不走</b> {@code Rarity#getDescriptionId()}（枚举扩展项的 key 是
 * {@code xlvlib:rift} 之类，渲染出来不是人话）。本库的做法是把<b>一整行文本</b>
 * 放进语言文件，例如 {@code tooltip.xlvlib.rarity.rift = "§7Rarity: §dRiven"}，显示时整行取出。
 * 这样每种语言都能自由排版（中英顺序、冒号全半角都不同），也不会因为拼接产生两段不同颜色的文字。</p>
 *
 * <p>语言键规则：默认 {@code tooltip.<namespace>.rarity.<path>}（例如 {@code tooltip.xlvlib.rarity.rift}）。
 * 内容模组已经有自己的键时，用 {@link #bindLine(ResourceLocation, String)} 直接复用，不必搬家。
 * <b>缺键时 {@link #line(ResourceLocation)} 返回空组件，绝不把原始键名印到 tooltip 上。</b></p>
 */
public final class LibRarities {

    /** 本库 modid，用于拼默认语言键。 */
    public static final String MODID = "xlvlib";

    /** 语言键统一前缀。 */
    public static final String LANG_PREFIX = "tooltip.";

    /** 语言键中稀有度段。 */
    public static final String LANG_RARITY = ".rarity.";

    /** 原版四档稀有度的 id（namespace 用 minecraft）。 */
    public static final ResourceLocation COMMON_ID = ResourceLocation.withDefaultNamespace("common");
    public static final ResourceLocation UNCOMMON_ID = ResourceLocation.withDefaultNamespace("uncommon");
    public static final ResourceLocation RARE_ID = ResourceLocation.withDefaultNamespace("rare");
    public static final ResourceLocation EPIC_ID = ResourceLocation.withDefaultNamespace("epic");

    /** 裂隙（紫色）稀有度 id。 */
    public static final ResourceLocation RIFT_ID = ResourceLocation.fromNamespaceAndPath(MODID, "rift");

    /** 裂隙·传承（青色，旧版词条沿用）稀有度 id。 */
    public static final ResourceLocation RIFT_LEGACY_ID = ResourceLocation.fromNamespaceAndPath(MODID, "rift_legacy");

    private static final Map<ResourceLocation, Entry> REGISTRY = new LinkedHashMap<>();

    private static boolean vanillaDefaultsDeclared;

    /** 裂隙（紫色）。由 {@link LibRarityProxies#RIFT_PROXY} 在枚举扩展阶段注入，注入后取到真值。 */
    public static final Rarity RIFT;

    /** 裂隙·传承（青色，旧版词条沿用）。由 {@link LibRarityProxies#RIFT_LEGACY_PROXY} 注入。 */
    public static final Rarity RIFT_LEGACY;

    static {
        // Rarity 的枚举扩展注入发生在它自己的 <clinit> 里。这里先强制它初始化，
        // 保证随后的 getValue() 拿到的是真值而不是 null。
        // 注意触发方式必须真正读取类内的静态成员，仅写 Rarity.class 不会触发初始化。
        Rarity[] vanilla = Rarity.values();
        RIFT = LibRarityProxies.RIFT_PROXY.getValue();
        RIFT_LEGACY = LibRarityProxies.RIFT_LEGACY_PROXY.getValue();
        if (RIFT == null || RIFT_LEGACY == null) {
            throw new IllegalStateException("xlvlib: Rarity 枚举扩展未生效，检查 META-INF/enumextensions.json "
                    + "与 neoforge.mods.toml 中的 enumExtensions 声明（已读到 " + vanilla.length + " 个原版档位）");
        }
        // 常量可用后立刻登记，保证 line() / get() 在显式 declare() 之前也能工作。
        declare(RIFT_ID, RIFT);
        declare(RIFT_LEGACY_ID, RIFT_LEGACY);
        registerVanillaDefaults();
    }

    private LibRarities() {}

    // ------------------------------------------------------------------ 登记

    /**
     * 幂等入口：下游可以显式调用，确保本类初始化（枚举扩展取值 + 默认行登记）已经跑过。
     * 本类初始化本身由 {@code Xlvlib} 构造器保证，这里只是给下游一个不会踩空的口子。
     * 调用任意次都安全。
     */
    public static synchronized void init() {
        registerVanillaDefaults();
    }

    /**
     * 登记一个「已存在」的稀有度（幂等：同 id 重复登记只保留首次结果，返回已登记的那个）。
     *
     * @param id     稀有度 id，用于取行文本与下游引用
     * @param rarity 全工程唯一的稀有度实例，允许为 null（只登记行文本、没有对应档位时）
     * @return 实际生效的稀有度
     */
    @Nullable
    public static synchronized Rarity declare(ResourceLocation id, @Nullable Rarity rarity) {
        Entry existing = REGISTRY.get(id);
        if (existing != null) {
            return existing.rarity();
        }
        REGISTRY.put(id, new Entry(rarity, null));
        return rarity;
    }

    /** 该 id 是否已登记。 */
    public static synchronized boolean isDeclared(ResourceLocation id) {
        return REGISTRY.containsKey(id);
    }

    /** 取已登记的稀有度；未登记或没有对应档位时返回 {@code null}。 */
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
     * 内容模组若已有自己的一套键（例如历史遗留的 {@code yourmod.tooltip.rarity.common}），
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
     * 注意这只算「默认值」，实际以 {@link #lineKey(ResourceLocation)} 为准（可能被 bindLine 覆盖）。
     */
    public static String defaultLineKey(ResourceLocation id) {
        return LANG_PREFIX + id.getNamespace() + LANG_RARITY + id.getPath();
    }

    /** 语言键：优先返回 {@link #bindLine(ResourceLocation, String)} 绑定的，否则返回默认键。 */
    public static synchronized String lineKey(ResourceLocation id) {
        Entry entry = REGISTRY.get(id);
        if (entry != null && entry.lineKey() != null) {
            return entry.lineKey();
        }
        return defaultLineKey(id);
    }

    /**
     * 已登记时返回其语言键；未登记返回 {@code null}（不抛异常）。
     * 与 {@link #lineKey(ResourceLocation)} 的区别是「未登记」和「登记了但用默认键」两种情况分得开。
     */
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
     * <p>语言文件里没有该键时返回 {@link Component#empty()}，
     * 这样调用方可以无脑 append，不需要自己判空。未登记的 id 也会按默认键试一次，
     * 因为行文本与档位是否存在本来就是两件事（例如只有旧档位文本、没有对应枚举项）。</p>
     */
    public static Component line(ResourceLocation id) {
        String key = lineKey(id);
        if (!net.minecraft.locale.Language.getInstance().has(key)) {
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
     * 让内容模组把自己的语言键绑到这个稀有度上（例如复用已有的 {@code yourmod.tooltip.rarity.rift}）。
     * 键不存在时 {@link #line(ResourceLocation)} 依旧安全回落成空组件。
     *
     * @param id              稀有度 id（未登记会先补一张只有键、没有 Rarity 的登记项，{@link #get(ResourceLocation)} 仍返回 null）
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

    // ------------------------------------------------------------ 固定排序与字体颜色

    /** 固定稀有度排序：common 0 → uncommon 1 → rare 2 → epic 3 → rift_legacy 4 → rift 5；未知排最后。 */
    public static int order(@Nullable ResourceLocation id) {
        if (COMMON_ID.equals(id)) return 0;
        if (UNCOMMON_ID.equals(id)) return 1;
        if (RARE_ID.equals(id)) return 2;
        if (EPIC_ID.equals(id)) return 3;
        if (RIFT_LEGACY_ID.equals(id)) return 4;
        if (RIFT_ID.equals(id)) return 5;
        return Integer.MAX_VALUE;
    }

    /** 稀有度对应的字体颜色（与 tooltip 稀有度整行一致）：常见蓝、罕见青、稀有金、传说白、裂罅紫、星辉青。 */
    public static ChatFormatting color(@Nullable ResourceLocation id) {
        if (COMMON_ID.equals(id)) return ChatFormatting.BLUE;
        if (UNCOMMON_ID.equals(id)) return ChatFormatting.AQUA;
        if (RARE_ID.equals(id)) return ChatFormatting.GOLD;
        if (EPIC_ID.equals(id)) return ChatFormatting.WHITE;
        if (RIFT_ID.equals(id)) return ChatFormatting.LIGHT_PURPLE;
        if (RIFT_LEGACY_ID.equals(id)) return ChatFormatting.AQUA;
        return ChatFormatting.WHITE;
    }

    /** 给组件应用稀有度颜色（返回副本，不修改入参）。 */
    public static Component colorize(Component text, @Nullable ResourceLocation id) {
        return text.copy().withStyle(color(id));
    }

    /** 取物品栈的稀有度 id：变体物品优先读定义上的 rarity；否则按物品当前 Rarity 反查已登记表。 */
    @Nullable
    public static ResourceLocation rarityIdOf(ItemStack stack) {
        ItemVariantDefinition definition = ModCardItem.definitionOf(stack);
        if (definition != null && definition.rarityId() != null && isDeclared(definition.rarityId())) {
            return definition.rarityId();
        }
        Rarity rarity = stack.getRarity();
        if (rarity == null) {
            return null;
        }
        for (ResourceLocation id : declaredIds()) {
            if (get(id) == rarity) {
                return id;
            }
        }
        return null;
    }

    public static int orderOf(ItemStack stack) {
        return order(rarityIdOf(stack));
    }

    public static ChatFormatting colorOf(ItemStack stack) {
        return color(rarityIdOf(stack));
    }

    /** 登记项。rarity 为 null 表示「只登记了行文本」。 */
    private record Entry(@Nullable Rarity rarity, @Nullable String lineKey) {}
}
