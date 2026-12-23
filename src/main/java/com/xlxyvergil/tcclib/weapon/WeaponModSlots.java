package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 武器改装槽组注册表：<b>唯一来源是代码注册</b>（各模组 common 构造期调用 {@link #register}）。
 *
 * <p>不再从数据包 {@code weapon_mod_slots/*.json} 读取槽组；旧数据包文件即使仍存在也不会被加载，
 * {@code /reload} 不会改变已注册的槽组与布局。内置普通/特殊/赋能三组（固定 8/1/1）由
 * {@link WeaponModSlotDefaults#registerBuiltins()} 在 TCCLib 构造期注册，第三方模组（如 XLVB）
 * 在自己的 common 构造期注册自有槽组。两端同整合包时注册集合与排序（order 升序 + id 字典序）一致，
 * 因而菜单/容器的全局 ordinal 一致。</p>
 *
 * <p><b>注册规则：</b></p>
 * <ul>
 *   <li>同一 id 注册<b>完全相同</b>的定义视为幂等（重复调用无副作用）；同 id 但任一字段不同 → 记录错误并抛
 *       {@link IllegalArgumentException}，已注册定义保持不变。</li>
 *   <li>不同 id 可以声明相同 {@code order}：排序仍是「{@code order} 升序 + id 字典序」，稳定确定，不禁止。</li>
 *   <li>{@link #freeze()}（common setup 时自动调用）之后注册表只读，任何 {@link #register} 调用都会被明确拒绝并抛
 *       {@link IllegalStateException}。</li>
 *   <li>服务端登录/重载快照只用于 {@link WeaponModSlotSync} 的严格一致性校验：与本注册表逐 id 全字段一致时
 *       视为确认（无任何改动），不一致则整包拒绝并记录诊断，永远不改写本注册表。</li>
 * </ul>
 */
public final class WeaponModSlots {

    /** 普通槽组 id（TCCLib 内置默认普通槽，8 格，4 列 × 2 行）。 */
    public static final ResourceLocation NORMAL_ID = ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "normal");

    private static final Map<ResourceLocation, WeaponModSlotGroup> BY_ID = new LinkedHashMap<>();
    private static volatile List<WeaponModSlotGroup> ordered = List.of();
    private static volatile int[] groupStart = new int[0];
    private static volatile int totalSlots;
    private static boolean frozen;

    private WeaponModSlots() {
    }

    /**
     * 代码注册一个槽组（仅 common 初始化期、注册表冻结前允许）。
     *
     * @throws IllegalArgumentException 定义冲突（同 id 但定义不同）或参数非法
     * @throws IllegalStateException    注册表已冻结
     */
    public static synchronized void register(@Nullable WeaponModSlotGroup group) {
        if (group == null) {
            throw new IllegalArgumentException("武器改装槽组不能为 null");
        }
        ResourceLocation id = group.id();
        if (frozen) {
            String message = "武器改装槽组注册表已冻结（已注册 " + BY_ID.size() + " 条，共 " + totalSlots
                    + " 格），拒绝再注册 " + id + "；槽组只能在模组 common 构造期注册";
            Tcclib.LOGGER.error("tcclib: {}", message);
            throw new IllegalStateException(message);
        }
        WeaponModSlotGroup existing = BY_ID.get(id);
        if (existing != null) {
            if (existing.equals(group)) {
                return; // 同 id 同定义：幂等
            }
            String diff = WeaponModSlotGroup.describeDifferences(existing, group);
            String message = "武器改装槽组 id 冲突：" + id + " 已注册定义与本次注册不同（" + diff + "），已拒绝本次注册并保留已注册定义";
            Tcclib.LOGGER.error("tcclib: {}", message);
            throw new IllegalArgumentException(message);
        }
        BY_ID.put(id, group);
        rebuild();
        Tcclib.LOGGER.info("tcclib: 已代码注册武器改装槽组 {}（count={}, columns={}, offset={},{} order={}）",
                id, group.count(), group.columns(), group.offsetX(), group.offsetY(), group.order());
    }

    /** 冻结注册表：之后不再接受任何注册（测试重置除外）。幂等。 */
    public static synchronized void freeze() {
        if (!frozen) {
            frozen = true;
            Tcclib.LOGGER.info("tcclib: 武器改装槽组注册表已冻结：{} 条，共 {} 格", BY_ID.size(), totalSlots);
        }
    }

    /** 注册表是否已冻结。 */
    public static synchronized boolean isFrozen() {
        return frozen;
    }

    /**
     * 仅供隔离自测/单元测试清理注册表状态使用：清空全部槽组并解除冻结。
     * 生产代码绝不可调用。
     */
    public static synchronized void resetForTesting() {
        BY_ID.clear();
        frozen = false;
        rebuild();
        Tcclib.LOGGER.warn("tcclib: 武器改装槽组注册表已被测试钩子重置（仅限自测环境）");
    }

    /**
     * 仅供隔离测试模拟「模块注册集变化」：整表替换为给定槽组并冻结（空表合法）。
     * 生产代码没有注册表热替换路径（/reload 不改变槽组）；严禁在正式运行中调用。
     */
    public static synchronized void replaceForTesting(@Nullable Map<ResourceLocation, WeaponModSlotGroup> groups) {
        BY_ID.clear();
        if (groups != null) {
            for (Map.Entry<ResourceLocation, WeaponModSlotGroup> entry : groups.entrySet()) {
                ResourceLocation id = entry.getKey();
                WeaponModSlotGroup group = entry.getValue();
                if (id == null || group == null || !id.equals(group.id())) {
                    throw new IllegalArgumentException("replaceForTesting 条目非法：key=" + id
                            + "，group=" + (group == null ? "null" : group.id()));
                }
                BY_ID.put(id, group);
            }
        }
        frozen = true;
        rebuild();
        Tcclib.LOGGER.warn("tcclib: 武器改装槽组注册表已被测试钩子整表替换为 {} 条（仅限自测环境）", BY_ID.size());
    }

    /** 当前全部已注册槽组的只读快照（保序副本）。 */
    public static synchronized Map<ResourceLocation, WeaponModSlotGroup> snapshotGroups() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(BY_ID));
    }

    private static void rebuild() {
        List<WeaponModSlotGroup> sorted = new ArrayList<>(BY_ID.values());
        sorted.sort(Comparator.comparingInt(WeaponModSlotGroup::order)
                .thenComparing(g -> g.id().toString()));
        int[] starts = new int[sorted.size()];
        int total = 0;
        for (int i = 0; i < sorted.size(); i++) {
            starts[i] = total;
            total += sorted.get(i).count();
        }
        ordered = List.copyOf(sorted);
        groupStart = starts;
        totalSlots = total;
    }

    /** 全部已加载槽组（按 order 升序 + id 字典序的稳定顺序）。 */
    public static List<WeaponModSlotGroup> groups() {
        return ordered;
    }

    @Nullable
    public static WeaponModSlotGroup get(@Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        synchronized (WeaponModSlots.class) {
            return BY_ID.get(id);
        }
    }

    @Nullable
    public static WeaponModSlotGroup get(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : get(rl);
    }

    /** 全部槽组格数之和（菜单/容器中的改装位总数）。 */
    public static int totalSlots() {
        return totalSlots;
    }

    /** 某组第 {@code index} 格对应的全局序号；组未注册或下标越界返回 -1。 */
    public static int ordinalOf(@Nullable ResourceLocation groupId, int index) {
        if (groupId == null) {
            return -1;
        }
        List<WeaponModSlotGroup> groups = ordered;
        for (int i = 0; i < groups.size(); i++) {
            WeaponModSlotGroup g = groups.get(i);
            if (g.id().equals(groupId)) {
                return index >= 0 && index < g.count() ? groupStart[i] + index : -1;
            }
        }
        return -1;
    }

    /** 全局序号所属槽组；越界返回 {@code null}。 */
    @Nullable
    public static WeaponModSlotGroup groupOfOrdinal(int ordinal) {
        if (ordinal < 0 || ordinal >= totalSlots) {
            return null;
        }
        List<WeaponModSlotGroup> groups = ordered;
        int[] starts = groupStart;
        for (int i = groups.size() - 1; i >= 0; i--) {
            if (ordinal >= starts[i]) {
                return groups.get(i);
            }
        }
        return null;
    }

    /** 全局序号在该组内的下标；越界返回 -1。 */
    public static int indexInGroup(int ordinal) {
        WeaponModSlotGroup g = groupOfOrdinal(ordinal);
        return g == null ? -1 : ordinal - startOf(g);
    }

    private static int startOf(WeaponModSlotGroup group) {
        List<WeaponModSlotGroup> groups = ordered;
        int[] starts = groupStart;
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i) == group) {
                return starts[i];
            }
        }
        return -1;
    }

    /** 某组第一格在全局序号里的起点；未注册返回 -1。 */
    public static int startOf(ResourceLocation groupId) {
        List<WeaponModSlotGroup> groups = ordered;
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).id().equals(groupId)) {
                return groupStart[i];
            }
        }
        return -1;
    }
}
