package com.xlxyvergil.tcclib.weapon.api;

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
    private final Map<ResourceLocation, WeaponModPanelModuleBox> moduleBoxes;

    WeaponModPanelResolution(WeaponModPanelFrame frame, int weaponX, int weaponY,
                             int statsX, int statsY, int statsW, int statsH,
                             int[] slotX, int[] slotY, boolean customLayoutActive,
                             boolean[] moduleOwned, WeaponModPanelModule[] ordinalOwners,
                             Set<ResourceLocation> moduleOwnedGroups,
                             Map<ResourceLocation, WeaponModPanelLayout> moduleLayouts,
                             Map<ResourceLocation, WeaponModPanelModuleBox> moduleBoxes) {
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
        this.moduleBoxes = Collections.unmodifiableMap(new LinkedHashMap<>(moduleBoxes));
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
        return ordinal >= 0 && ordinal < this.slotY.length ? this.slotY[ordinal] : HIDDEN_COORD;
    }

    /** 全部改装位 X 的副本（ordinal 索引，长度 = {@code WeaponMods.slotCount()}）。 */
    public int[] slotX() {
        return this.slotX.clone();
    }

    /** 全部改装位 Y 的副本（ordinal 索引）。 */
    public int[] slotY() {
        return this.slotY.clone();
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
