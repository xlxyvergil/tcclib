package com.xlxyvergil.tcclib.weapon;

import com.xlxyvergil.tcclib.Tcclib;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 武器改装槽组注册表。
 *
 * <p>TCCLib 只自带普通槽组 {@code tcclib:normal}（8 格，2 行 × 4 列）。扩展模组在自身入口调用
 * {@link #register(WeaponModSlotGroup)} 追加自己的槽组（例如 TCC 的 {@code tcc:special} /
 * {@code tcc:arcane}）。槽组的全局序号（菜单槽位、容器下标）按「order 升序 + id 字典序」稳定排序后展开，
 * 与模组构造顺序无关。</p>
 */
public final class WeaponModSlots {

    /** 普通槽组 id（TCCLib 自带，8 格）。 */
    public static final ResourceLocation NORMAL_ID = ResourceLocation.fromNamespaceAndPath(Tcclib.MODID, "normal");

    private static final Map<ResourceLocation, WeaponModSlotGroup> BY_ID = new LinkedHashMap<>();
    private static volatile List<WeaponModSlotGroup> ordered = List.of();
    private static volatile int[] groupStart = new int[0];
    private static volatile int totalSlots;

    static {
        register(WeaponModSlotGroup.builder(NORMAL_ID, 8)
                .columns(4)
                .offset(0, 0)
                .order(0)
                .tooltip("tcclib.shop.mod.slot.normal", "tcclib.shop.mod.slot.normal.desc")
                .colors(0xFFB08D45, 0xFFF1E9D6, 0xFFB8860B, 0xFFEAE0C4)
                .build());
    }

    private WeaponModSlots() {
    }

    /** 注册一个槽组（幂等：同 id 同定义重复注册被忽略，同 id 不同定义抛异常）。 */
    public static synchronized void register(WeaponModSlotGroup group) {
        WeaponModSlotGroup existing = BY_ID.get(group.id());
        if (existing != null) {
            if (existing.count() == group.count() && existing.order() == group.order()) {
                return;
            }
            throw new IllegalStateException("Duplicate weapon mod slot group " + group.id());
        }
        BY_ID.put(group.id(), group);
        rebuild();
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

    /** 全部已注册槽组（按稳定顺序）。 */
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
