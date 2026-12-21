package com.xlxyvergil.tcclib.weapon.api;

import com.xlxyvergil.tcclib.weapon.WeaponModSlotGroup;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 一页改装页的最终布局解析结果（由 {@link WeaponModPanelModules#resolve(WeaponModPanelFrame)} 生成；通用、只读）。
 *
 * <p>坐标为面板相对坐标，按全局 ordinal 排列（ordinal 由 {@code WeaponModSlots} 动态计算，不写死）。
 * 新模块 API 没有旧布局回退：解析成功即所有生效模块都已按唯一序号和声明尺寸分到互不重叠的区域。
 * {@link #moduleBox(ResourceLocation)} 给出各模块区域原点与宽高；{@link #layoutOf(ResourceLocation)}
 * 返回该模块的本地布局。认领槽位的最终坐标已经加上所属模块区域原点；未认领槽位放在模块声明的托盘内。</p>
 *
 * <h2>垂直滚动</h2>
 * <p>模块按序号自上而下堆叠，总高度可以超过右侧内容区的可视高度。{@link WeaponModPanelModules#resolve}
 * 返回的实例处于滚动偏移 0（顶部）；{@link #atScroll(int)} 返回把偏移夹进
 * {@code [0, maxScroll]} 后的派生实例：{@link #moduleBox(ResourceLocation)}、{@link #moduleBoxes()} 与
 * {@link #slotY(int)} 均已减去滚动偏移，即模块在屏幕上的实际面板相对位置；槽位 X 不受垂直滚动影响。
 * 武器格、属性列与 {@link #moduleBox} 的宽高不随滚动变化。布局解析仍严格校验宽高为正、宽度不超区、
 * 模块本地布局与盒子归属；纵向总高度超出视口不再是错误，而是通过滚动查看。</p>
 *
 * <p>{@link #isCustomLayoutActive()} 在成功解析时恒为 {@code true}；解析失败由
 * {@code WeaponModPanelModules.resolve} 抛出 {@link IllegalStateException}。</p>
 */
public final class WeaponModPanelResolution {

    /** 越界/屏外槽位的哨兵坐标（与 {@code TeshinShopMenu.ModLayout.HIDDEN} 一致）。 */
    public static final int HIDDEN_COORD = -10000;

    private final WeaponModPanelFrame frame;
    private final int weaponX;
    private final int weaponY;
    private final int statsX;
    private final int statsY;
    private final int statsW;
    private final int statsH;
    private final int[] slotX;
    private final int[] slotY;
    private final boolean customLayoutActive;
    private final boolean[] moduleOwned;
    @Nullable
    private final WeaponModPanelModule[] ordinalOwners;
    private final Set<ResourceLocation> moduleOwnedGroups;
    private final Map<ResourceLocation, WeaponModPanelLayout> moduleLayouts;
    /** 未滚动（虚拟）的模块盒，键按模块序号升序。 */
    private final Map<ResourceLocation, WeaponModPanelModuleBox> rawModuleBoxes;
    /** 应用当前滚动偏移后的模块盒（对外）。 */
    private final Map<ResourceLocation, WeaponModPanelModuleBox> moduleBoxes;
    /** 模块滚动视口上沿（面板相对，= frame.moduleTop()）。 */
    private final int viewportTop;
    /** 模块滚动视口下沿（面板相对，= frame.contentBottom()，开区间）。 */
    private final int viewportBottom;
    /** 全部生效模块堆叠后的内容总高度（像素，含模块间隔）。 */
    private final int contentHeight;
    /** 最大滚动偏移（像素）：内容总高超出视口的部分；不超出时为 0。 */
    private final int maxScroll;
    /** 当前滚动偏移（像素，0 = 顶部）。 */
    private final int scrollOffset;

    WeaponModPanelResolution(WeaponModPanelFrame frame, int weaponX, int weaponY,
                             int statsX, int statsY, int statsW, int statsH,
                             int[] slotX, int[] slotY, boolean customLayoutActive,
                             boolean[] moduleOwned, WeaponModPanelModule[] ordinalOwners,
                             Set<ResourceLocation> moduleOwnedGroups,
                             Map<ResourceLocation, WeaponModPanelLayout> moduleLayouts,
                             Map<ResourceLocation, WeaponModPanelModuleBox> moduleBoxes,
                             int contentHeight, int maxScroll, int scrollOffset) {
        this.frame = frame;
        this.weaponX = weaponX;
        this.weaponY = weaponY;
        this.statsX = statsX;
        this.statsY = statsY;
        this.statsW = statsW;
        this.statsH = statsH;
        this.slotX = slotX.clone();
        this.slotY = slotY.clone();
        this.customLayoutActive = customLayoutActive;
        this.moduleOwned = moduleOwned.clone();
        this.ordinalOwners = ordinalOwners.clone();
        this.moduleOwnedGroups = Collections.unmodifiableSet(new LinkedHashSet<>(moduleOwnedGroups));
        this.moduleLayouts = Collections.unmodifiableMap(new LinkedHashMap<>(moduleLayouts));
        this.rawModuleBoxes = Collections.unmodifiableMap(new LinkedHashMap<>(moduleBoxes));
        this.viewportTop = frame.moduleTop();
        this.viewportBottom = frame.contentBottom();
        this.contentHeight = Math.max(0, contentHeight);
        this.maxScroll = Math.max(0, maxScroll);
        this.scrollOffset = Math.max(0, Math.min(scrollOffset, this.maxScroll));
        this.moduleBoxes = shiftBoxes(this.rawModuleBoxes, this.scrollOffset);
    }

    private static Map<ResourceLocation, WeaponModPanelModuleBox> shiftBoxes(
            Map<ResourceLocation, WeaponModPanelModuleBox> boxes, int offset) {
        Map<ResourceLocation, WeaponModPanelModuleBox> shifted = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, WeaponModPanelModuleBox> entry : boxes.entrySet()) {
            WeaponModPanelModuleBox box = entry.getValue();
            shifted.put(entry.getKey(), new WeaponModPanelModuleBox(
                    box.x(), box.y() - offset, box.width(), box.height()));
        }
        return Collections.unmodifiableMap(shifted);
    }

    /** 解析所用的页面框架。 */
    public WeaponModPanelFrame frame() {
        return this.frame;
    }

    /** 武器格（菜单 ordinal 42）面板相对 X。 */
    public int weaponX() {
        return this.weaponX;
    }

    /** 武器格（菜单 ordinal 42）面板相对 Y。 */
    public int weaponY() {
        return this.weaponY;
    }

    /** 左侧属性列 X（库默认几何）。 */
    public int statsX() {
        return this.statsX;
    }

    /** 左侧属性列 Y。 */
    public int statsY() {
        return this.statsY;
    }

    /** 左侧属性列宽。 */
    public int statsW() {
        return this.statsW;
    }

    /** 左侧属性列高。 */
    public int statsH() {
        return this.statsH;
    }

    /** 成功解析的结果恒为 {@code true}；新 API 不再保留旧布局回退状态。 */
    public boolean isCustomLayoutActive() {
        return this.customLayoutActive;
    }

    /** 第 {@code ordinal} 个改装位的面板相对 X；越界返回 {@value #HIDDEN_COORD}。 */
    public int slotX(int ordinal) {
        return ordinal >= 0 && ordinal < this.slotX.length ? this.slotX[ordinal] : HIDDEN_COORD;
    }

    /** 第 {@code ordinal} 个改装位的面板相对 Y；越界返回 {@value #HIDDEN_COORD}。 */
    public int slotY(int ordinal) {
        return ordinal >= 0 && ordinal < this.slotY.length ? this.slotY[ordinal] - this.scrollOffset : HIDDEN_COORD;
    }

    /** 全部改装位 X 的副本（ordinal 索引，长度 = {@code WeaponMods.slotCount()}）。 */
    public int[] slotX() {
        return this.slotX.clone();
    }

    /** 全部改装位 Y 的副本（ordinal 索引）。 */
    public int[] slotY() {
        int[] shifted = this.slotY.clone();
        if (this.scrollOffset != 0) {
            for (int i = 0; i < shifted.length; i++) {
                shifted[i] -= this.scrollOffset;
            }
        }
        return shifted;
    }

    /**
     * 第 {@code ordinal} 个改装位当前是否完整落在滚动视口内（面板相对 Y 的 18px 槽位整个可见）。
     * 只有完整可见的槽位才会被库摆到真实 {@code Slot} 坐标上；被视口裁掉一部分的槽位仍由模块自绘裁剪后的可见部分，
     * 但不接收原版点击/悬停，避免隐藏区域与下方背包/武器格重叠命中。
     */
    public boolean isSlotInViewport(int ordinal) {
        if (ordinal < 0 || ordinal >= this.slotY.length) {
            return false;
        }
        int y = this.slotY[ordinal] - this.scrollOffset;
        return y >= this.viewportTop && y + WeaponModSlotGroup.SLOT_SIZE <= this.viewportBottom;
    }

    /** 模块滚动视口上沿（面板相对，含）。 */
    public int viewportTop() {
        return this.viewportTop;
    }

    /** 模块滚动视口下沿（面板相对，不含）。 */
    public int viewportBottom() {
        return this.viewportBottom;
    }

    /** 模块滚动视口高度（像素）。 */
    public int viewportHeight() {
        return this.viewportBottom - this.viewportTop;
    }

    /** 全部生效模块堆叠后的内容总高度（像素，含相邻模块间隔）。 */
    public int contentHeight() {
        return this.contentHeight;
    }

    /** 最大滚动偏移（像素）；内容完全放得下时为 0。 */
    public int maxScroll() {
        return this.maxScroll;
    }

    /** 当前滚动偏移（像素）；0 = 顶部，maxScroll = 底部。 */
    public int scrollOffset() {
        return this.scrollOffset;
    }

    /** 内容总高是否超出视口、需要滚动。 */
    public boolean isScrollable() {
        return this.maxScroll > 0;
    }

    /**
     * 返回把垂直滚动偏移夹进 {@code [0, maxScroll]} 后的派生结果。偏移不变时返回自身。
     * 派生结果的模块盒与槽位 Y 已减去偏移，可直接用于屏幕绘制与命中。
     */
    public WeaponModPanelResolution atScroll(int requestedOffset) {
        int clamped = Math.max(0, Math.min(requestedOffset, this.maxScroll));
        if (clamped == this.scrollOffset) {
            return this;
        }
        return new WeaponModPanelResolution(this.frame, this.weaponX, this.weaponY,
                this.statsX, this.statsY, this.statsW, this.statsH,
                this.slotX, this.slotY, this.customLayoutActive,
                this.moduleOwned, this.ordinalOwners, this.moduleOwnedGroups,
                this.moduleLayouts, this.rawModuleBoxes, this.contentHeight, this.maxScroll, clamped);
    }

    /** 第 {@code ordinal} 个改装位是否由某个生效的自定义模块认领（库应跳过其默认槽位绘制）。 */
    public boolean isModuleOwned(int ordinal) {
        return ordinal >= 0 && ordinal < this.moduleOwned.length && this.moduleOwned[ordinal];
    }

    /**
     * 第 {@code ordinal} 个改装位的认领模块；未认领或越界时返回 {@code null}。
     * 客户端可用它判断认领者是否实现了 {@code ClientWeaponModPanelModule}（决定由谁绘制槽框与物品）。
     */
    @Nullable
    public WeaponModPanelModule ownerOf(int ordinal) {
        return ordinal >= 0 && ordinal < this.ordinalOwners.length ? this.ordinalOwners[ordinal] : null;
    }

    /** 某槽组是否由某个生效的自定义模块认领。 */
    public boolean isModuleOwnedGroup(@Nullable ResourceLocation groupId) {
        return groupId != null && this.moduleOwnedGroups.contains(groupId);
    }

    /** 某模块本次是否成功接管（其布局被采纳且至少认领了一个已注册槽组）。 */
    public boolean isModuleActive(@Nullable ResourceLocation moduleId) {
        return moduleId != null && this.moduleLayouts.containsKey(moduleId);
    }

    /** 某模块本次被采纳的布局；未生效返回 {@code null}。 */
    @Nullable
    public WeaponModPanelLayout layoutOf(@Nullable ResourceLocation moduleId) {
        return moduleId == null ? null : this.moduleLayouts.get(moduleId);
    }

    /** 某模块本次分到的面板相对矩形区域；未生效返回 {@code null}。 */
    @Nullable
    public WeaponModPanelModuleBox moduleBox(@Nullable ResourceLocation moduleId) {
        return moduleId == null ? null : this.moduleBoxes.get(moduleId);
    }

    /** 所有生效模块的区域，按模块序号升序（不可变）。 */
    public Map<ResourceLocation, WeaponModPanelModuleBox> moduleBoxes() {
        return this.moduleBoxes;
    }
}
