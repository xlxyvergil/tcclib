package com.xlxyvergil.tcclib.weapon.api;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 改装页按可用高度装填模块后的只读分页结果（由 {@link WeaponModPanelModules#resolvePages(WeaponModPanelFrame)} 生成）。
 *
 * <p>页序与 {@link WeaponModPanelModules#registered()} 的唯一序号升序一致；同页按高度可同时放多个模块，
 * 只有当前页剩余空间不足时才开新页。每一页是一个独立的 {@link WeaponModPanelResolution}：
 * 只包含该页模块的盒子、布局与槽位；其它页模块在该页里既不生效也不占坐标，
 * 因此库的绘制与输入派发天然只命中当前页模块。单模块超出固定视口时解析直接抛
 * {@link IllegalStateException}，不会偷偷缩小或暴露滚动。</p>
 *
 * <p>本类只做顺序与夹紧/循环换算，不持有任何可变状态。旧的整体滚动 API
 * （{@link WeaponModPanelModules#resolve(WeaponModPanelFrame)} 与 {@link WeaponModPanelResolution#atScroll(int)}）
 * 保留不动，仅用于兼容，不再被界面使用。</p>
 */
public final class WeaponModPanelPages {

    private final WeaponModPanelFrame frame;
    private final List<ResourceLocation> moduleIds;
    private final Map<ResourceLocation, WeaponModPanelResolution> pages;

    WeaponModPanelPages(WeaponModPanelFrame frame, List<ResourceLocation> moduleIds,
                        Map<ResourceLocation, WeaponModPanelResolution> pages) {
        this.frame = frame;
        this.moduleIds = List.copyOf(moduleIds);
        this.pages = Collections.unmodifiableMap(new LinkedHashMap<>(pages));
    }

    /** 解析所用的页面框架。 */
    public WeaponModPanelFrame frame() {
        return this.frame;
    }

    /** 页数（至少 1；全部模块能放进一页时为 1，此时界面不显示分页按钮）。 */
    public int pageCount() {
        return this.moduleIds.size();
    }

    /** 是否没有任何页面（正常不会发生，解析失败会先抛出）。 */
    public boolean isEmpty() {
        return this.moduleIds.isEmpty();
    }

    /** 每页首个生效模块 id（按页序；不可变），用于稳定标识一页。 */
    public List<ResourceLocation> moduleIds() {
        return this.moduleIds;
    }

    /** 第 {@code page} 页的模块 id；越界抛 {@link IndexOutOfBoundsException}。 */
    public ResourceLocation moduleId(int page) {
        return this.moduleIds.get(page);
    }

    /** 指定页同时生效的全部模块 id（按唯一序号升序、不可变）。 */
    public List<ResourceLocation> modulesOnPage(int page) {
        return List.copyOf(this.page(page).moduleBoxes().keySet());
    }

    /** 把任意页码夹进 {@code [0, pageCount - 1]}。 */
    public int clampPage(int requested) {
        return Math.max(0, Math.min(requested, this.pageCount() - 1));
    }

    /** 下一页页码，边界循环（最后一页 → 第 0 页）；单页恒为 0。 */
    public int nextPage(int current) {
        int c = this.clampPage(current);
        return this.pageCount() <= 1 ? 0 : (c + 1) % this.pageCount();
    }

    /** 上一页页码，边界循环（第 0 页 → 最后一页）；单页恒为 0。 */
    public int previousPage(int current) {
        int c = this.clampPage(current);
        return this.pageCount() <= 1 ? 0 : (c - 1 + this.pageCount()) % this.pageCount();
    }

    /** 第 {@code page} 页的解析结果；先夹紧页码，永不越界。 */
    public WeaponModPanelResolution page(int page) {
        return this.pages.get(this.moduleId(this.clampPage(page)));
    }

    /** 指定模块独占的页面解析结果；未生效返回 {@code null}。 */
    @Nullable
    public WeaponModPanelResolution pageOf(@Nullable ResourceLocation moduleId) {
        if (moduleId == null) {
            return null;
        }
        for (WeaponModPanelResolution resolution : this.pages.values()) {
            if (resolution.isModuleActive(moduleId)) {
                return resolution;
            }
        }
        return null;
    }

    /** 所有页面的解析结果（按页序，不可变）。 */
    public List<WeaponModPanelResolution> pages() {
        List<WeaponModPanelResolution> out = new ArrayList<>(this.moduleIds.size());
        for (ResourceLocation id : this.moduleIds) {
            out.add(this.pages.get(id));
        }
        return Collections.unmodifiableList(out);
    }

    /** 各页模块盒子左缘的最小值；用于让左侧属性列在所有模块盒子之前结束，不与其重叠。 */
    public int leftmostModuleX() {
        int left = Integer.MAX_VALUE;
        for (WeaponModPanelResolution page : this.pages.values()) {
            for (WeaponModPanelModuleBox box : page.moduleBoxes().values()) {
                left = Math.min(left, box.x());
            }
        }
        return left == Integer.MAX_VALUE ? 0 : left;
    }

    /** 全部页面里是否有任一模块需要纵向滚动（分页解析恒为 {@code false}，仅作诊断/回归断言）。 */
    public boolean anyScrollable() {
        for (WeaponModPanelResolution page : this.pages.values()) {
            if (page.isScrollable()) {
                return true;
            }
        }
        return false;
    }
}
