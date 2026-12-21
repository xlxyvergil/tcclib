package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一个 {@link WeaponModPanelModule} 为自己的槽位声明的面板布局（通用、中性、纯整数）。
 *
 * <p>所有坐标都是<b>模块盒内相对坐标</b>（原点为库分配给本模块区域的左上角；最终面板坐标 = 模块区域原点 + 本地坐标，
 * 屏幕坐标 = leftPos/topPos + 面板坐标）。模块按「槽组 id + 组内 index」声明自己认领槽位的位置，库据此把这些槽位的真实 {@code Slot} 对象摆到对应位置，
 * 并让模块自己负责这些槽位的绘制与交互。</p>
 *
 * <p>布局内容：</p>
 * <ul>
 *   <li>{@link #slots(ResourceLocation, int[], int[])}：某个认领槽组的全部格坐标（数组长度必须等于该组当前
 *       {@code count}；只写自己认领的组，未认领组会被忽略）；</li>
 *   <li>武器格归 TCCLib 自身管理，不在模块布局内声明；旧 {@link #weaponSlot(int, int)} 仅为二进制兼容保留，
 *       解析时若发现模块仍声明武器格会直接拒绝并要求移除；</li>
 *   <li>{@link #defaultTray(int, int, int, int, int, int)}（可选）：为本页<b>未被任何模块认领</b>的槽组
 *       预留的默认回退托盘（行优先网格）。未认领槽位按槽组注册顺序依次填入各模块按优先级排列的托盘；
 *       托盘坐标同样是本地坐标；容量不足或越界时解析抛异常（见 {@link WeaponModPanelModules#resolve(WeaponModPanelFrame)}）。</li>
 * </ul>
 *
 * <p>本对象构造后不可变；数组在构造与访问时都做防御性复制。属性列（左侧武器属性名单）始终由库按
 * {@link WeaponModPanelFrame#statsX()} 等默认几何绘制，不需要模块声明。</p>
 */
public final class WeaponModPanelLayout {

    /**
     * 默认回退托盘：一个 {@code columns × rows} 的槽位网格，槽位边长约定 18px。
     *
     * @param x      左上第一格相对模块区域原点的 X
     * @param y      左上第一格相对模块区域原点的 Y
     * @param columns 列数（≥1）
     * @param rows    行数（≥1）
     * @param pitchX  列步进（≥1，通常 18..22）
     * @param pitchY  行步进（≥1，通常 18..25）
     */
    public record SlotTray(int x, int y, int columns, int rows, int pitchX, int pitchY) {

        public SlotTray {
            if (columns <= 0 || rows <= 0) {
                throw new IllegalArgumentException("tray columns/rows must be positive");
            }
            if (pitchX <= 0 || pitchY <= 0) {
                throw new IllegalArgumentException("tray pitch must be positive");
            }
        }

        /** 可容纳的槽位数 = columns × rows。 */
        public int capacity() {
            return this.columns * this.rows;
        }

        /** 第 {@code slot} 个托盘位（从 0 起，行优先）的 X。 */
        public int slotX(int slot) {
            this.checkSlot(slot);
            return this.x + (slot % this.columns) * this.pitchX;
        }

        /** 第 {@code slot} 个托盘位（从 0 起，行优先）的 Y。 */
        public int slotY(int slot) {
            this.checkSlot(slot);
            return this.y + (slot / this.columns) * this.pitchY;
        }

        private void checkSlot(int slot) {
            if (slot < 0 || slot >= this.capacity()) {
                throw new IndexOutOfBoundsException("tray slot " + slot + " out of 0.." + (this.capacity() - 1));
            }
        }
    }

    private final Map<ResourceLocation, int[]> slotX;
    private final Map<ResourceLocation, int[]> slotY;
    @Nullable
    private final int[] weaponSlot;
    private final List<SlotTray> defaultTrays;

    private WeaponModPanelLayout(Builder builder) {
        Map<ResourceLocation, int[]> xs = new LinkedHashMap<>();
        Map<ResourceLocation, int[]> ys = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, int[]> entry : builder.slotX.entrySet()) {
            xs.put(entry.getKey(), entry.getValue().clone());
            ys.put(entry.getKey(), builder.slotY.get(entry.getKey()).clone());
        }
        this.slotX = Collections.unmodifiableMap(xs);
        this.slotY = Collections.unmodifiableMap(ys);
        this.weaponSlot = builder.weaponSlot == null ? null : builder.weaponSlot.clone();
        this.defaultTrays = List.copyOf(builder.defaultTrays);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 模块是否为本布局声明了该槽组的位置。 */
    public boolean hasGroup(@Nullable ResourceLocation groupId) {
        return groupId != null && this.slotX.containsKey(groupId);
    }

    /** 本布局显式声明过坐标的槽组 id 集合（只读，按声明顺序）。 */
    public Set<ResourceLocation> declaredGroups() {
        return Collections.unmodifiableSet(new java.util.LinkedHashSet<>(this.slotX.keySet()));
    }

    /** 某槽组的 X 数组副本；未声明返回 {@code null}。 */
    @Nullable
    public int[] slotX(@Nullable ResourceLocation groupId) {
        int[] xs = groupId == null ? null : this.slotX.get(groupId);
        return xs == null ? null : xs.clone();
    }

    /** 某槽组的 Y 数组副本；未声明返回 {@code null}。 */
    @Nullable
    public int[] slotY(@Nullable ResourceLocation groupId) {
        int[] ys = groupId == null ? null : this.slotY.get(groupId);
        return ys == null ? null : ys.clone();
    }

    /** 某槽组第 {@code index} 格的 X；未声明或越界返回 {@code Integer.MIN_VALUE}。 */
    public int slotX(@Nullable ResourceLocation groupId, int index) {
        int[] xs = groupId == null ? null : this.slotX.get(groupId);
        return xs == null || index < 0 || index >= xs.length ? Integer.MIN_VALUE : xs[index];
    }

    /** 某槽组第 {@code index} 格的 Y；未声明或越界返回 {@code Integer.MIN_VALUE}。 */
    public int slotY(@Nullable ResourceLocation groupId, int index) {
        int[] ys = groupId == null ? null : this.slotY.get(groupId);
        return ys == null || index < 0 || index >= ys.length ? Integer.MIN_VALUE : ys[index];
    }

    /** 本布局是否覆盖某槽组的全部 {@code expectedCount} 格（且没有多写/少写）。 */
    public boolean coversGroup(@Nullable ResourceLocation groupId, int expectedCount) {
        if (groupId == null || expectedCount <= 0) {
            return false;
        }
        int[] xs = this.slotX.get(groupId);
        int[] ys = this.slotY.get(groupId);
        return xs != null && ys != null && xs.length == expectedCount && ys.length == expectedCount;
    }

    /** 是否请求了武器格位置。 */
    public boolean hasWeaponSlot() {
        return this.weaponSlot != null;
    }

    /** 武器格面板相对 X；未请求返回 {@code Integer.MIN_VALUE}。 */
    public int weaponX() {
        return this.weaponSlot == null ? Integer.MIN_VALUE : this.weaponSlot[0];
    }

    /** 武器格面板相对 Y；未请求返回 {@code Integer.MIN_VALUE}。 */
    public int weaponY() {
        return this.weaponSlot == null ? Integer.MIN_VALUE : this.weaponSlot[1];
    }

    /** 声明的默认回退托盘（不可变、按声明顺序）。 */
    public List<SlotTray> defaultTrays() {
        return this.defaultTrays;
    }

    /** {@link WeaponModPanelLayout} 的构建器（可直接链式调用）。 */
    public static final class Builder {
        private final Map<ResourceLocation, int[]> slotX = new LinkedHashMap<>();
        private final Map<ResourceLocation, int[]> slotY = new LinkedHashMap<>();
        @Nullable
        private int[] weaponSlot;
        private final List<SlotTray> defaultTrays = new ArrayList<>();

        private Builder() {
        }

        /**
         * 为某个槽组声明全部格的坐标（按组内 index 排列）。
         *
         * @param groupId 槽组 id（不可为 null）
         * @param xs      各 index 的 X（不可为 null；长度应等于该组当前 count）
         * @param ys      各 index 的 Y（长度必须与 xs 相同）
         */
        public Builder slots(ResourceLocation groupId, int[] xs, int[] ys) {
            if (groupId == null || xs == null || ys == null) {
                throw new IllegalArgumentException("slots(groupId, xs, ys) 参数不能为空");
            }
            if (xs.length != ys.length) {
                throw new IllegalArgumentException("slots 的 xs/ys 长度不一致: " + xs.length + " vs " + ys.length);
            }
            this.slotX.put(groupId, xs.clone());
            this.slotY.put(groupId, ys.clone());
            return this;
        }

        /**
         * 已废弃的武器格声明入口，仅为源码/二进制兼容保留。
         *
         * <p>武器格归 TCCLib 统一放置与绘制，固定以玩家背包网格中轴居中在全部模块上方；
         * 模块在布局里调用本方法会被 {@link WeaponModPanelModules#resolve(WeaponModPanelFrame)}
         * 直接拒绝（抛出 {@link IllegalStateException}）。新模块不应再调用。</p>
         */
        public Builder weaponSlot(int x, int y) {
            this.weaponSlot = new int[]{x, y};
            return this;
        }

        /** 可选：追加一个默认回退托盘（见 {@link SlotTray}）。 */
        public Builder defaultTray(int x, int y, int columns, int rows, int pitchX, int pitchY) {
            this.defaultTrays.add(new SlotTray(x, y, columns, rows, pitchX, pitchY));
            return this;
        }

        public WeaponModPanelLayout build() {
            return new WeaponModPanelLayout(this);
        }
    }
}
