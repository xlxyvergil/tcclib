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
 * 武器改装槽组注册表，唯一来源为数据包 {@code data/<ns>/weapon_mod_slots/<path>.json}。
 *
 * <p>核心库自带 {@code tcclib:normal} 的数据包定义；扩展槽组只需在自身命名空间提供 JSON，
 * 不再有代码注册 API。服务端重载时整层替换，并经网络同步到客户端。全局序号（菜单槽位、容器下标）
 * 按「order 升序 + id 字典序」稳定排序后展开，与数据包读取顺序无关。</p>
 */
public final class WeaponModSlots {

    /** 普通槽组 id（TCCLib 自带数据包定义，8 格，2 行 × 4 列）。 */
    public static final ResourceLocation NORMAL_ID = ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "normal");

    private static final Map<ResourceLocation, WeaponModSlotGroup> BY_ID = new LinkedHashMap<>();
    private static volatile List<WeaponModSlotGroup> ordered = List.of();
    private static volatile int[] groupStart = new int[0];
    private static volatile int totalSlots;

    private WeaponModSlots() {
    }

    /**
     * 整层替换全部槽组定义（服务端重载 / 客户端同步共用入口）。空表合法：表示当前没有任何可用槽组。
     */
    public static synchronized void replaceDatapack(Map<ResourceLocation, WeaponModSlotGroup> groups) {
        BY_ID.clear();
        if (groups != null) {
            for (Map.Entry<ResourceLocation, WeaponModSlotGroup> entry : groups.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    BY_ID.put(entry.getKey(), entry.getValue());
                }
            }
        }
        rebuild();
    }

    /** 当前全部槽组定义的只读快照（保序）；用于服务端下发客户端。 */
    public static synchronized Map<ResourceLocation, WeaponModSlotGroup> datapackGroups() {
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

    /** 全部已加载槽组（按稳定顺序）。 */
    public static List<WeaponModSlotGroup> groups() {
        return ordered;
    }

    @Nullable
    public static WeaponModSlotGroup get(@Nullable ResourceLocation id) {
        return id == null ? null : BY_ID.get(id);
    }

    @Nullable
    public static WeaponModSlotGroup get(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : BY_ID.get(rl);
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
        WeaponModSlotGroup g = BY_ID.get(groupId);
        return g == null ? -1 : startOf(g);
    }
}
