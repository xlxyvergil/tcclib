package com.xlxyvergil.tcclib.client.workbench;

import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelFrame;
import com.xlxyvergil.tcclib.weapon.api.WeaponModPanelResolution;
import com.xlxyvergil.tcclib.workbench.menu.TeshinShopMenu;
import net.minecraft.client.gui.Font;

/**
 * {@link ClientWeaponModPanelModule} 的客户端只读视图（纯呈现；仅物理客户端加载）。
 *
 * <p>库在每个钩子调用时构造一份快照。扩展只应读取它来绘制/命中判定/发意图包；不得通过它修改武器 NBT、
 * 预测扣料或改动菜单状态（服务端事务才是权威）。</p>
 *
 * <p>坐标约定：{@code leftPos/topPos} 是面板左上角的 GUI 绝对坐标；{@code panelW/panelH/modInventoryX}
 * 与 {@code resolution} 内全部是面板相对坐标（屏幕坐标 = leftPos/topPos + 面板相对坐标）。
 * 在 {@code init()} 的 {@code super.init()} 之前完成布局时 {@code leftPos/topPos} 可能尚未居中，
 * 因此 {@code layout(WeaponModPanelFrame)} 不使用它们。</p>
 *
 * @param menu          当前界面绑定的菜单
 * @param font          当前界面字体
 * @param leftPos       面板左上角 GUI 绝对 X
 * @param topPos        面板左上角 GUI 绝对 Y
 * @param panelW        面板宽
 * @param panelH        面板高
 * @param modInventoryX 改装页实际下发的背包网格左缘（面板相对，已右移并夹紧）
 * @param tab           当前页签（{@link TeshinShopMenu#TAB_BUY} 等）
 * @param resolution    本页布局解析结果（含各模块布局、槽位/武器坐标、认领信息）
 */
public record WeaponModPanelView(TeshinShopMenu menu, Font font, int leftPos, int topPos,
                                 int panelW, int panelH, int modInventoryX, int tab,
                                 WeaponModPanelResolution resolution) {

    /** 解析所用的页面框架（含居中背包坐标与派生量）。 */
    public WeaponModPanelFrame frame() {
        return this.resolution.frame();
    }
}
