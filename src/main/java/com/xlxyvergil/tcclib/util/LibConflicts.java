package com.xlxyvergil.tcclib.util;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 饰品互斥引擎：把「哪些饰品不能同时装」这件事收敛成本库的唯一真值源。
 *
 * <p><b>为什么需要这个类：</b>旧实现把互斥表放在内容模组的 {@code BaseCurioItem} 里，静态缓存 +
 * {@code reloadConflicts()}，一份配置只能服务一个模组。拆分后有两个内容模组各自维护一份
 * {@code curio_conflicts}（一边 23 组、一边 1 组），任何一方都不能覆盖另一方，
 * 所以这里改成「按 provider 分行保存、{@link #rebuild()} 时合并」：{@code tcclib} 自己的组走
 * {@link #setOwnGroups(List)}，内容模组走 {@link #setOtherGroups(String, List)}，
 * 想撤销就 {@link #clearProvider(String)}。</p>
 *
 * <p><b>归一化（本类最容易被漏掉的一步）：</b>配置里写的是全限定名，例如 {@code tcc:argon_scope}，
 * 但物品拆分后命名空间会变（{@code tcc} / {@code xlvergilbaubles}），同一个 {@code argon_scope}
 * 可能出现在两个命名空间下。因此比较前<b>一律去掉命名空间，只留 path</b>（并转小写）。</p>
 *
 * <p>这一步不是洁癖：不归一化时，一旦物品换了命名空间，互斥表就<b>永远匹配不上，而且不报任何错</b>
 * ——玩家能把两件本该互斥的饰品同时装上去，日志里一条线索都没有（纯静默失效）。
 * 归一化把「命名空间迁移」从「静默功能丢失」降级成「什么都不用做」。</p>
 *
 * <p><b>组内语义（沿用旧实现）是「同组成员互相冲突，含自身」。</b>旧代码是
 * {@code map.computeIfAbsent(name).addAll(groupSet)}，自己也在 {@code groupSet} 里，
 * 所以 {@code isConflicting(a, a)} 为 {@code true} 是<b>有意为之</b>：它表达的语义是
 * 「这个物品只允许装一件」，而不是「物品和自己冲突」这种无意义判定。
 * 后人若把它当 bug 改掉，会直接打开「同一个槽位装两件同名饰品」的口子，别改。</p>
 *
 * <p><b>线程模型：</b>所有写方法 {@code synchronized}，读走一个 volatile 的不可变表快照，
 * 因此判定路径无锁；重建期间读到的要么是旧表要么是新表，不会看到半建完的中间态。</p>
 */
public final class LibConflicts {

    /** 本库自己那份 {@code curio_conflicts} 的 provider 键（与内容模组的 modid 区分开）。 */
    private static final String OWN_PROVIDER = "tcclib";

    /** provider modid → 该 provider 推来的原始组表（每项是一串逗号分隔的物品注册名）。 */
    private static final Map<String, List<String>> PROVIDER_GROUPS = new LinkedHashMap<>();

    /** 合并并归一化之后的互斥表：path → 同组（含自身）的 path 集合。空表是合法状态。 */
    private static volatile Map<String, Set<String>> table = Map.of();

    private LibConflicts() {
    }

    /**
     * 注入本库自己那份 {@code curio_conflicts}（即 {@code LibConfig.contribute} 推上来的值）。
     *
     * <p>可重复调用：每次都覆盖上一次的原始组表并立即重建。</p>
     *
     * @param rawGroups 每项是一串用逗号分隔的物品注册名；{@code null} 等价于「清空本库这一份」
     */
    public static synchronized void setOwnGroups(@Nullable List<String> rawGroups) {
        PROVIDER_GROUPS.put(OWN_PROVIDER, copy(rawGroups));
        rebuild();
    }

    /**
     * 注入某个内容模组的组表，按 provider 分行保存后合并。
     *
     * @param providerModId 内容模组的 modid（例如 {@code tcc}、{@code xlvergilbaubles}）；
     *                      空白或 {@code null} 时忽略本次调用，避免把不同模组的组混进同一个桶
     * @param rawGroups     该模组配置里的 {@code curio_conflicts}；{@code null} 等价于「清空该 provider」
     */
    public static synchronized void setOtherGroups(@Nullable String providerModId, @Nullable List<String> rawGroups) {
        String provider = normalizeProvider(providerModId);
        if (provider == null) {
            return;
        }
        // 内容模组把自己的 modid 填成 tcclib 属于配置错误；按「本库自己的那份」处理，不额外开一行
        if (OWN_PROVIDER.equals(provider)) {
            setOwnGroups(rawGroups);
            return;
        }
        PROVIDER_GROUPS.put(provider, copy(rawGroups));
        rebuild();
    }

    /**
     * 撤销某个 provider 贡献的组表（内容模组卸载配置项、或换成本库接管时用）。
     *
     * @param providerModId 目标 modid；{@code null}/空白时什么也不做
     */
    public static synchronized void clearProvider(@Nullable String providerModId) {
        String provider = normalizeProvider(providerModId);
        if (provider == null) {
            return;
        }
        if (PROVIDER_GROUPS.remove(provider) != null) {
            rebuild();
        }
    }

    /**
     * 合并所有 provider 的组表，生成归一化之后的互斥表。
     *
     * <p>配置重载（{@code LibConfig.rebuildDerivedData()}）后调用一次即可；
     * 本方法本身幂等。</p>
     */
    public static synchronized void rebuild() {
        Map<String, Set<String>> merged = new HashMap<>();
        for (List<String> groups : PROVIDER_GROUPS.values()) {
            for (String group : groups) {
                if (group == null || group.isBlank()) {
                    continue;
                }
                Set<String> groupSet = new HashSet<>();
                for (String item : group.split(",")) {
                    String name = normalizeName(item);
                    if (name != null) {
                        groupSet.add(name);
                    }
                }
                if (groupSet.isEmpty()) {
                    continue;
                }
                // 同组成员互相冲突，且**包含自身**（见类注释「组内语义」）
                for (String name : groupSet) {
                    merged.computeIfAbsent(name, k -> new HashSet<>()).addAll(groupSet);
                }
            }
        }
        Map<String, Set<String>> frozen = new HashMap<>(Math.max(16, merged.size()));
        for (Map.Entry<String, Set<String>> entry : merged.entrySet()) {
            frozen.put(entry.getKey(), Collections.unmodifiableSet(entry.getValue()));
        }
        table = Collections.unmodifiableMap(frozen);
    }

    /**
     * 两个物品栈是否互斥（按注册名归一化后是否同组）。
     *
     * <p>空栈、未注册物品一律返回 {@code false}，不抛异常——互斥判定发生在 Curios 的
     * {@code canEquip} 里，那里不能因为一个诡异 NBT 就把整个装备流程打断。</p>
     *
     * @return {@code true} 表示两件不能同时装（同一件物品传两次也返回 {@code true}，见类注释）
     */
    public static boolean isConflicting(@Nullable ItemStack a, @Nullable ItemStack b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return false;
        }
        ResourceLocation keyA = ForgeRegistries.ITEMS.getKey(a.getItem());
        ResourceLocation keyB = ForgeRegistries.ITEMS.getKey(b.getItem());
        if (keyA == null || keyB == null) {
            return false;
        }
        return isConflicting(keyA.getPath(), keyB.getPath());
    }

    /**
     * 两个注册名字符串是否互斥；{@code null}/空白返回 {@code false}。
     *
     * <p>全限定名（{@code tcc:argon_scope}）与裸 path（{@code argon_scope}）都可以传，
     * 内部统一归一化后比较。</p>
     */
    public static boolean isConflicting(@Nullable String idA, @Nullable String idB) {
        String a = normalizeName(idA);
        String b = normalizeName(idB);
        if (a == null || b == null) {
            return false;
        }
        Set<String> group = table.get(a);
        return group != null && group.contains(b);
    }

    /**
     * 把「物品注册名」归一化成 path：去掉 {@code namespace:} 前缀、去空白、转小写。
     *
     * <p>公开出来是为了让内容模组在写日志/写提示时能用<b>同一套规则</b>复现判定结果，
     * 避免调试时两边归一化口径不一致。</p>
     *
     * @return 归一化后的 path；{@code null}/空白/只剩命名空间时返回 {@code null}
     */
    @Nullable
    public static String normalizeName(@Nullable String id) {
        if (id == null) {
            return null;
        }
        String trimmed = id.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int colon = trimmed.indexOf(':');
        String path = colon >= 0 ? trimmed.substring(colon + 1).trim() : trimmed;
        if (path.isEmpty()) {
            return null;
        }
        // ResourceLocation 的 path 规范上就是小写，这里顺手抹平手写配置里的意外大写
        return path.toLowerCase(Locale.ROOT);
    }

    /** provider modid 归一化：trim 后转小写；空白返回 {@code null}（表示「这次不记」）。 */
    @Nullable
    private static String normalizeProvider(@Nullable String providerModId) {
        if (providerModId == null) {
            return null;
        }
        String trimmed = providerModId.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    /** 防御性拷贝：调用方的 List 可能在别的线程里被改，存下来就必须是不可变的快照。 */
    private static List<String> copy(@Nullable List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        return List.copyOf(raw);
    }
}
