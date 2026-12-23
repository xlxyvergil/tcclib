package com.xlxyvergil.tcclib.weapon.api;

/**
 * 泰辛商店「改装页」的页面框架尺寸（通用、中性、纯整数；不引用任何客户端类）。
 *
 * <p>由客户端界面按当前面板尺寸构造后交给 {@link WeaponModPanelModule#layout(WeaponModPanelFrame)}；
 * 模块据此计算自己认领槽位的面板相对坐标。这里同时提供与库默认布局一致的派生量
 * （改装页背包 X、内容区上下边界、属性列矩形），模块不必重复抄库常量。</p>
 *
 * @param panelW   面板宽
 * @param panelH   面板高
 * @param invGridX 居中背包网格左缘（面板相对，库在出售/强化页使用的值）
 * @param invGridY 背包网格上缘（面板相对）
 * @param hotbarX  快捷栏左缘（面板相对，居中值）
 * @param hotbarY  快捷栏上缘（面板相对）
 */
public record WeaponModPanelFrame(int panelW, int panelH, int invGridX, int invGridY,
                                  int hotbarX, int hotbarY) {

    /** 改装页内容区顶部（页签条下沿，与库默认布局一致）。 */
    public static final int CONTENT_TOP = 26;
    /** 库自有武器格边长（与原生槽位一致）。 */
    public static final int WEAPON_SLOT_SIZE = 18;
    /** 武器格底边到首个模块盒顶边的垂直间距；{@link #moduleTop()} = 26 + 18 + 10 = 54。 */
    public static final int WEAPON_MODULE_GAP = 10;
    /** 改装页背包网格相对居中位置的右移量。 */
    public static final int MOD_INVENTORY_SHIFT_X = 24;
    /** 面板左右内边距。 */
    public static final int PANEL_PAD = 8;
    /** 9 列 × 18px 背包网格宽。 */
    public static final int INVENTORY_GRID_W = 162;
    /** 槽群/属性列下沿与背包网格上缘之间的间隙。 */
    public static final int CONTENT_GAP = 6;
    /** 属性列与右缘之间的最小宽度。 */
    public static final int MIN_STATS_W = 36;
    /** 属性列最小高度。 */
    public static final int MIN_STATS_H = 12;

    /**
     * 改装页实际下发给玩家背包网格的 X：居中 {@code invGridX} 右移 {@value #MOD_INVENTORY_SHIFT_X}px
     * 后夹进面板，与 {@code TeshinShopScreen.modInventoryX()} 同一公式。
     */
    public int modInventoryX() {
        int shifted = this.invGridX + MOD_INVENTORY_SHIFT_X;
        int maxRightAligned = this.panelW - PANEL_PAD - INVENTORY_GRID_W;
        return Math.max(this.invGridX <= maxRightAligned ? this.invGridX : maxRightAligned,
                Math.min(shifted, maxRightAligned));
    }

    /**
     * 用显式的「改装页玩家背包左缘」构造框架：分页界面的固定面板把背包再向右移，让左侧属性列在所有模块盒之前结束。
     * 返回的框架其 {@link #modInventoryX()} 恰为传入值；旧的整体滚动公式/常量保持不变。
     */
    public static WeaponModPanelFrame withModInventoryX(int panelW, int panelH, int modInventoryX,
                                                       int invGridY, int hotbarY) {
        return new WeaponModPanelFrame(panelW, panelH, modInventoryX - MOD_INVENTORY_SHIFT_X,
                invGridY, modInventoryX, hotbarY);
    }

    /** 内容区顶部 Y（面板相对）。 */
    public int contentTop() {
        return CONTENT_TOP;
    }

    /** 内容区底部 Y（面板相对）= 背包网格上缘前留 {@value #CONTENT_GAP}px。 */
    public int contentBottom() {
        return this.invGridY - CONTENT_GAP;
    }

    /** 左侧属性列 X（库自己绘制属性列，模块只需要避让它）。 */
    public int statsX() {
        return PANEL_PAD;
    }

    /** 左侧属性列 Y。 */
    public int statsY() {
        return CONTENT_TOP;
    }

    /** 左侧属性列宽：从 {@value #PANEL_PAD} 到改装页背包网格左缘前 {@value #CONTENT_GAP}px。 */
    public int statsW() {
        return Math.max(MIN_STATS_W, this.modInventoryX() - CONTENT_GAP - PANEL_PAD);
    }

    /** 左侧属性列高：一直到面板底部内边距。 */
    public int statsH() {
        return Math.max(MIN_STATS_H, this.panelH - PANEL_PAD - CONTENT_TOP);
    }

    /** 改装页真实玩家背包网格的水平中轴（面板相对 X）：所有模块盒与武器格都对齐此轴。 */
    public int inventoryCenterX() {
        return this.modInventoryX() + INVENTORY_GRID_W / 2;
    }

    /** 库自有武器格左缘：以背包网格中轴居中，位于全部模块上方，不属于任何槽位面板模块。 */
    public int weaponX() {
        return this.inventoryCenterX() - WEAPON_SLOT_SIZE / 2;
    }

    /** 库自有武器格上缘：内容区顶部。 */
    public int weaponY() {
        return CONTENT_TOP;
    }

    /** 所有槽位面板模块的可用区域顶部：固定在武器格及其下方间距之后。 */
    public int moduleTop() {
        return CONTENT_TOP + WEAPON_SLOT_SIZE + WEAPON_MODULE_GAP;
    }
}
