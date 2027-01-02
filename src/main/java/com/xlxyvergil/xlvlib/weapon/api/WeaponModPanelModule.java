package com.xlxyvergil.xlvlib.weapon.api;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Set;

/**
 * 泰辛商店「改装页」的槽位面板模块（common 侧公共契约；不 import 任何客户端类）。
 *
 * <p>一个模块按 {@link ResourceLocation} 槽组 id 认领槽位，并对认领的槽位全权负责：位置布局
 * （{@link #layout(WeaponModPanelFrame)}）、槽框/图标/按钮/提示等绘制与输入（由客户端子接口
 * {@code com.xlxyvergil.xlvlib.client.workbench.ClientWeaponModPanelModule} 提供）。
 * 库只负责：页签、面板底、属性列、背包/快捷栏与未认领槽位的默认绘制；认领槽位的真实 {@code Slot}
 * 仍由库按模块坐标创建，因此原生物品拖拽、Shift、数字键、容器同步全部复用原版路径。</p>
 *
 * <p><b>唯一序号与尺寸</b>：每个模块必须声明全页唯一的 {@link #order()}（例如内置通用模块为 1、后续扩展为 2）
 * 与自身的 {@link #size(WeaponModPanelFrame)}。库按序号升序把生效模块从上到下排成一列，
 * 每块区域的大小就是模块声明的宽高；模块的布局坐标均相对自己的区域左上角，库统一加上区域原点，
 * 因此不同模块不靠各自猜坐标来避让，也不会重叠。注册重复序号直接失败。</p>
 *
 * <p><b>认领冲突</b>：多个模块声明认领同一槽组时序号较小者生效；未认领槽组由库内置默认模块
 * （{@code xlvlib:default}）兜底。</p>
 *
 * <p><b>严格声明</b>：不存在旧布局回退。模块的尺寸、布局、槽位边界或托盘任一不合法，解析直接抛出
 * {@link IllegalStateException} 并指出模块 id；模块不再靠固定面板坐标避让，而是声明自身宽高，由库统一堆叠。</p>
 *
 * <p><b>安装校验</b>：{@link #canInstall(WeaponModInstallContext)} 只在候选卡目标槽组由本模块认领时被调用，
 * 位于 XLVLib 原有准入检查之后、通用 {@link WeaponModInstallRules} 校验器链之前；抛异常视为拒绝。
 * 服务端权威校验若需在专用服务端生效，请把模块注册在双方都会执行的公共初始化阶段，或使用
 * {@link WeaponModInstallRules} 注册通用校验器。</p>
 *
 * <p>本接口常见实现方式是客户端子接口 {@code ClientWeaponModPanelModule}（在客户端 setup 注册）。</p>
 */
public interface WeaponModPanelModule {

    /** 稳定唯一 id（建议使用自己的命名空间，如 {@code xlvlib:modding_panel}）。 */
    ResourceLocation id();

    /**
     * 模块序号：全页唯一、必须为正整数；数值越小越靠上，也越先派发输入。
     * 序号同时决定认领冲突、模块盒从上到下的堆叠顺序、绘制/输入派发与默认托盘的使用次序。
     */
    int order();

    /** 模块声明自己占用的宽高；库据此按序号从上到下分配互不重叠的区域。 */
    WeaponModPanelSize size(WeaponModPanelFrame frame);

    /** 本模块认领的槽组 id 集合（只应包含自己完全负责的组；返回不可变集合）。 */
    Set<ResourceLocation> claimedGroups();

    /** 是否认领某个槽组；默认按 {@link #claimedGroups()} 判断，通常不需要覆写。 */
    default boolean claims(@Nullable ResourceLocation groupId) {
        return groupId != null && this.claimedGroups().contains(groupId);
    }

    /**
     * 为当前页面计算本模块认领槽位的布局。返回坐标相对库分配给本模块区域的左上角。
     *
     * @param frame 页面框架尺寸与派生量（面板相对坐标基准）
     * @return 布局；{@code null}、缺组、多写未认领组或越出自身区域都会使解析失败并抛异常
     */
    @Nullable
    default WeaponModPanelLayout layout(WeaponModPanelFrame frame) {
        return null;
    }

    /**
     * 候选改装件放入本模块认领的目标槽组时的追加准入检查（服务端与客户端预测都会走到）。
     * 默认放行；实现必须只读 {@code context}，不得修改物品或视图。
     */
    default boolean canInstall(WeaponModInstallContext context) {
        return true;
    }
}
