package com.xlxyvergil.tcclib.weapon.api;

/**
 * 槽位面板模块声明的自身占位尺寸（单位：GUI 像素）。
 *
 * <p>TCCLib 按模块的 {@link WeaponModPanelModule#order()} 从上到下分配互不重叠的矩形区域；
 * 模块的 {@link WeaponModPanelModule#layout(WeaponModPanelFrame)} 返回的槽位坐标与
 * {@code defaultTrays()} 坐标均相对这块区域的左上角。宽高必须为正数。</p>
 *
 * @param width  模块宽度
 * @param height 模块高度
 */
public record WeaponModPanelSize(int width, int height) {

    public WeaponModPanelSize {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("panel module size must be positive: " + width + "x" + height);
        }
    }
}
