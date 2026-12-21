package com.xlxyvergil.tcclib.weapon.api;

/**
 * 库按模块序号从上到下分配给某个生效模块的矩形区域（面板相对坐标）。
 *
 * <p>模块本地布局坐标加上 {@code (x,y)} 即得到最终面板坐标；客户端渲染时再加上
 * {@code WeaponModPanelView.leftPos/topPos} 即屏幕坐标。</p>
 */
public record WeaponModPanelModuleBox(int x, int y, int width, int height) {
}
